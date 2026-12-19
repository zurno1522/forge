package forge.ai;

import forge.game.Game;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.CombatObservationContext;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Actual worker wrapper, primitive sink and shared original-controller enrollment. */
public class AiCombatWorkersTest extends AITest {
    private record Setup(Game game,Player p,Player other,PlayerControllerAi ai,Combat combat,
                         CombatDeclarationRequest request,List<AiChoiceEvent> choices){ }
    private Setup setup(){return setup(AiInputCaptureConfig.prefix());}
    private Setup setup(AiInputCaptureConfig config){
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1),other=game.getPlayers().get(0);
        final var ai=(PlayerControllerAi)p.getController();ai.configureInputCapture(config);ai.configureCombatCapture();ai.getAi().setFlatMonteCarloOverride(false);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,p);final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
        final var request=new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat);
        final List<AiChoiceEvent> choices=new ArrayList<>();game.observeEventEmission(e -> {if(e instanceof AiChoiceEvent c){choices.add(c);}});game.setRecordAiDecisions(true);
        return new Setup(game,p,other,ai,combat,request,choices);
    }
    private void nativeCall(Setup s,Runnable callback){AiCombatRecorder.observeDeclaration(s.ai,s.p,s.combat,s.request,s.request.origin(),() -> {callback.run();return null;});}
    private List<Map<String,Object>> receipts(Setup s){return s.choices.stream().map(AiChoiceEvent::data).filter(c -> "WORKERS".equals(c.get("tag"))).toList();}
    private Map<?,?> body(Map<?,?> receipt){return (Map<?,?>)receipt.get("body");}
    private Object field(Object o,String name)throws Exception{final var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private void close(Setup s){s.ai.retireCombatCapture();s.game.closeEventObservations();}

    @DataProvider public Object[][] outcomes(){return new Object[][]{{"RETURNED"},{"EXPIRED"},{"RUNTIME"},{"ERROR"},{"CHECKED"},{"INTERRUPTED"}};}
    @Test(dataProvider="outcomes",groups={"UnitTest","fast"})
    public void actualDeadlineWrapperDistinguishesNativeZeroExpiryAndFailureAndRestoresTheThreadLimit(String outcome)throws Exception{
        final var sink=new AiCombatWorkers();final var slot=sink.enroll();final AtomicInteger calls=new AtomicInteger();
        final Throwable original=outcome.equals("ERROR")?new AssertionError("native worker")
                :outcome.equals("CHECKED")?new IOException("native checked worker"):new IllegalStateException("native worker");
        final Callable<Integer> task=() -> {
            calls.incrementAndGet();
            if(outcome.equals("INTERRUPTED")){Thread.currentThread().interrupt();}
            if(outcome.equals("EXPIRED")||outcome.equals("INTERRUPTED")){AITimeoutTracker.check();}
            if(outcome.equals("ERROR")){throw (Error)original;}
            if(outcome.equals("RUNTIME")){throw (RuntimeException)original;}
            if(outcome.equals("CHECKED")){throw (IOException)original;}
            return 0;
        };
        final Object parent=AITimeoutTracker.arm(System.nanoTime()+TimeUnit.SECONDS.toNanos(20),false);
        final var future=new FutureTask<>(AiAttackController.withDeadline(outcome.equals("EXPIRED")?System.nanoTime()-1:System.nanoTime()+TimeUnit.SECONDS.toNanos(10),task,slot));
        try{
            future.run();Assert.assertEquals(calls.get(),1);
            final boolean threw=List.of("RUNTIME","ERROR","CHECKED").contains(outcome);
            if(threw){Assert.assertSame(Assert.expectThrows(ExecutionException.class,future::get).getCause(),original);}
            else{Assert.assertEquals(future.get(),Integer.valueOf(0));}
            Assert.assertTrue(AITimeoutTracker.remainingNanos()>TimeUnit.SECONDS.toNanos(10),"Original enclosing deadline must be restored");
            Assert.assertEquals(Thread.currentThread().isInterrupted(),outcome.equals("INTERRUPTED"));
            final var receipt=sink.freeze(1,List.of(future),false,null);final var states=(Map<?,?>)receipt.get("states");
            final String state=threw?"THREW":outcome.equals("EXPIRED")||outcome.equals("INTERRUPTED")?"EXPIRED":"RETURNED";
            Assert.assertEquals(states.get(state),1);Assert.assertEquals(receipt.get("coverage"),"COMPLETE");
            Assert.assertEquals(receipt.get("futureCancelled"),0);
        }finally{Thread.interrupted();AITimeoutTracker.disarm(parent);}
    }

    @Test(groups={"UnitTest","fast"},timeOut=10000)
    public void cancellationCanOverlapObservedThrowAndDoesNotSubtractFromTheStatePartition()throws Exception{
        final var sink=new AiCombatWorkers();final var slot=sink.enroll();final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        final var future=new FutureTask<>(AiAttackController.withDeadline(System.nanoTime()+TimeUnit.SECONDS.toNanos(10),() -> {entered.countDown();release.await();return 0;},slot));
        final Thread worker=new Thread(future);
        try{
            worker.start();Assert.assertTrue(entered.await(5,TimeUnit.SECONDS));Assert.assertTrue(future.cancel(true));worker.join(5000);Assert.assertFalse(worker.isAlive());
            final var receipt=sink.freeze(1,List.of(future),false,null);Assert.assertEquals(receipt.get("coverage"),"COMPLETE");
            Assert.assertEquals(receipt.get("futureCancelled"),1);Assert.assertEquals(((Map<?,?>)receipt.get("states")).get("THREW"),1);
        }finally{release.countDown();worker.interrupt();worker.join(5000);}
    }

    @Test(groups={"UnitTest","fast"})
    public void enrollmentChargesFiveExistingUnitsPerSlotAndKeepsOnlyTheFirst64Tasks(){
        final Setup s=setup();nativeCall(s,() -> {
            final var builder=s.ai.beginCombatWorkers(s.p,s.combat);Assert.assertNotNull(builder);
            final long before=s.ai.inputContextState().remainingWork();final List<Future<?>> futures=new ArrayList<>();
            for(int i=0;i<70;i++){
                final var slot=builder.enroll();Assert.assertEquals(slot!=null,i<64);
                final var f=new FutureTask<>(AiAttackController.withDeadline(System.nanoTime()+TimeUnit.SECONDS.toNanos(10),() -> 0,slot));f.run();futures.add(f);
            }
            Assert.assertEquals(before-s.ai.inputContextState().remainingWork(),320L);builder.freeze(70,futures,false);
            Assert.assertEquals(before-s.ai.inputContextState().remainingWork(),320L,"Freezing uses prepaid reads");builder.freeze(70,futures,false);
        });
        Assert.assertEquals(receipts(s).size(),1);final var body=body(receipts(s).get(0));Assert.assertEquals(body.get("enrolled"),64);
        Assert.assertEquals(body.get("totalTasks"),70);Assert.assertEquals(body.get("coverage"),"PREFIX");Assert.assertEquals(body.get("reason"),"PREFIX_LIMIT");
        Assert.assertEquals(((Map<?,?>)body.get("states")).get("RETURNED"),64);Assert.assertEquals(s.ai.inputContextState().nextAdmission().get("ordinal"),2L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void unaffordableSlotDoesNotPartiallyConsumeGlobalWorkOrCreateAWorkerReceipt(){
        final Setup s=setup();nativeCall(s,() -> {
            final var state=s.ai.inputContextState();while(state.remainingWork()>4){Assert.assertTrue(state.acquireWork());}
            final var builder=s.ai.beginCombatWorkers(s.p,s.combat);Assert.assertNotNull(builder);Assert.assertNull(builder.enroll());
            Assert.assertEquals(state.remainingWork(),4L);builder.freeze(1,List.of(new FutureTask<>(() -> 0)),false);
            Assert.assertEquals(state.remainingWork(),4L);
        });
        Assert.assertTrue(receipts(s).isEmpty());final var end=s.ai.captureCombatEvidence(new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null);
        Assert.assertEquals(((Map<?,?>)end.data().get("body")).get("omittedEvidence"),1L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void sampledOrUnownedWorkerBoundariesAllocateNoSinkAndSpendNoWorkerAllowance()throws Exception{
        final Setup unowned=setup();Assert.assertNull(unowned.ai.beginCombatWorkers(unowned.p,unowned.combat));
        Assert.assertNull(field(unowned.ai,"inputContextState"));close(unowned);
        final Setup sampled=setup(AiInputCaptureConfig.hashFour(7));
        nativeCall(sampled,() -> {
            final long before=sampled.ai.inputContextState().remainingWork();Assert.assertNull(sampled.ai.beginCombatWorkers(sampled.p,sampled.combat));
            Assert.assertEquals(sampled.ai.inputContextState().remainingWork(),before);
        });
        Assert.assertEquals(((Map<?,?>)sampled.choices.get(0).data().get("admission")).get("status"),"SAMPLED_OUT");
        Assert.assertEquals(sampled.ai.inputContextState().remainingWork(),AiInputContext.MAX_GAME_WORK/2);
        Assert.assertTrue(receipts(sampled).isEmpty());close(sampled);
    }

    @Test(groups={"UnitTest","fast"})
    public void partialQuestionBudgetKeepsTheCapturedPrefixAndDoesNotReadUnenrolledFutures(){
        final Setup s=setup();nativeCall(s,() -> {
            try{
                final var capture=(AiCombatCapture)field(field(s.ai,"pendingCombat"),"capture");
                final var remaining=AiCombatCapture.class.getDeclaredField("remaining");remaining.setAccessible(true);remaining.setInt(capture,12);
                final var builder=s.ai.beginCombatWorkers(s.p,s.combat);final List<Future<?>> futures=new ArrayList<>();
                for(int i=0;i<3;i++){
                    final var slot=builder.enroll();Assert.assertEquals(slot!=null,i<2);
                    final var future=new FutureTask<Integer>(AiAttackController.withDeadline(System.nanoTime()+TimeUnit.SECONDS.toNanos(10),() -> 0,slot)){
                        @Override public Integer get(){throw new AssertionError("No Future.get in observation");}
                    };future.run();futures.add(future);
                }
                futures.set(2,new FutureTask<Integer>(() -> 0){@Override public boolean isCancelled(){throw new AssertionError("No read outside enrolled prefix");}});
                builder.freeze(3,futures,false);
            }catch(Exception e){throw new IllegalStateException(e);}
        });
        final var body=body(receipts(s).get(0));Assert.assertEquals(body.get("enrolled"),2);Assert.assertEquals(body.get("coverage"),"PREFIX");
        Assert.assertEquals(body.get("reason"),"BUDGET_EXHAUSTED");Assert.assertEquals(body.get("futureCancelled"),0);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void overlappingEnrollmentCannotReplaceTheOneRetirementSinkOrSpendAnotherSlotsBudget()throws Exception{
        final Setup s=setup();nativeCall(s,() -> {
            try{
                final var a=s.ai.beginCombatWorkers(s.p,s.combat);final var b=s.ai.beginCombatWorkers(s.p,s.combat);
                final var slot=a.enroll();slot.start();final Object sink=field(slot,"sink"),recorder=field(s.ai,"pendingCombat");
                final long remaining=s.ai.inputContextState().remainingWork();Assert.assertNull(b.enroll());
                Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);b.freeze(1,List.of(new FutureTask<>(() -> 0)),false);
                Assert.assertSame(field(recorder,"activeWorkers"),sink);
                s.ai.retireCombatCapture();s.game.closeEventObservations();slot.terminal(AiCombatWorkers.RETURNED);a.freeze(1,null,false);
                Assert.assertEquals(((byte[])field(sink,"states"))[0],AiCombatWorkers.RUNNING);
            }catch(Exception e){throw new IllegalStateException(e);}
        });close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void aFailedFiveUnitReservationLeavesSmallerQuestionReadsAvailable()throws Exception{
        final Setup s=setup();nativeCall(s,() -> {
            try{
                final Object recorder=field(s.ai,"pendingCombat");final var capture=(AiCombatCapture)field(recorder,"capture");
                final var remaining=AiCombatCapture.class.getDeclaredField("remaining");remaining.setAccessible(true);remaining.setInt(capture,4);
                final long before=s.ai.inputContextState().remainingWork();Assert.assertFalse(capture.reserveWorker());Assert.assertEquals(s.ai.inputContextState().remainingWork(),before);
                Assert.assertEquals(capture.entry().get("reason"),"QUESTION_LIMIT");Assert.assertEquals(before-s.ai.inputContextState().remainingWork(),4L);
            }catch(Exception e){throw new IllegalStateException(e);}
        });close(s);
    }

    @Test(groups={"UnitTest","fast"},timeOut=10000)
    public void anInterruptedRealInvokeAllKeepsCancellationUnknownAndStillPublishesReceiptAndNativeTerminal()throws Exception{
        final Setup s=setup();final var executor=Executors.newFixedThreadPool(2);final CountDownLatch release=new CountDownLatch(1);
        try{
            nativeCall(s,() -> {
                final var builder=s.ai.beginCombatWorkers(s.p,s.combat);final List<Callable<Integer>> tasks=new ArrayList<>();
                for(int i=0;i<2;i++){tasks.add(AiAttackController.withDeadline(System.nanoTime()+TimeUnit.SECONDS.toNanos(10),() -> {release.await();return 0;},builder.enroll()));}
                boolean interrupted=false;List<Future<Integer>> futures=null;Thread.currentThread().interrupt();
                try{futures=executor.invokeAll(tasks,1,TimeUnit.SECONDS);Assert.fail("Expected native invokeAll interruption");}
                catch(InterruptedException expected){interrupted=true;Thread.currentThread().interrupt();}
                finally{executor.shutdownNow();builder.freeze(tasks.size(),futures,interrupted);}
            });
            Assert.assertTrue(Thread.currentThread().isInterrupted());Assert.assertEquals(receipts(s).size(),1);final var body=body(receipts(s).get(0));
            Assert.assertNull(body.get("futureCancelled"));Assert.assertEquals(body.get("waitInterrupted"),true);Assert.assertEquals(body.get("coverage"),"PREFIX");Assert.assertEquals(body.get("reason"),"INTERRUPTED");
            final var terminal=s.choices.get(s.choices.size()-1).data();Assert.assertEquals(terminal.get("status"),"COMPLETED");Assert.assertEquals(((Map<?,?>)terminal.get("result")).get("reason"),"INTERRUPTED");
        }finally{Thread.interrupted();release.countDown();executor.shutdownNow();Assert.assertTrue(executor.awaitTermination(5,TimeUnit.SECONDS));close(s);}
    }

    @Test(groups={"UnitTest","fast"})
    public void cancelledOrRunningSlotsAreIncompleteAndLateUpdatesCannotRewriteTheirFrozenSnapshot(){
        final var sink=new AiCombatWorkers();final var notStarted=sink.enroll();final var running=sink.enroll();running.start();
        final var a=new FutureTask<Integer>(() -> 0);a.cancel(true);final var b=new FutureTask<Integer>(() -> 0);
        final var frozen=sink.freeze(2,List.of(a,b),false,null);Assert.assertEquals(frozen.get("coverage"),"PREFIX");Assert.assertEquals(frozen.get("reason"),"WORKERS_IN_FLIGHT");
        Assert.assertEquals(((Map<?,?>)frozen.get("states")).get("NOT_STARTED"),1);Assert.assertEquals(((Map<?,?>)frozen.get("states")).get("RUNNING"),1);
        notStarted.start();notStarted.terminal(AiCombatWorkers.RETURNED);running.terminal(AiCombatWorkers.THREW);
        Assert.assertEquals(((Map<?,?>)frozen.get("states")).get("RUNNING"),1);Assert.assertNull(sink.freeze(2,List.of(a,b),false,null));
    }

    @Test(groups={"UnitTest","fast"})
    public void unexpectedCancellationGetterFailureIsVisibleWithoutChangingTheNativeReturn(){
        final Setup s=setup();final RuntimeException failure=new IllegalStateException("observational future getter");
        nativeCall(s,() -> {
            final var builder=s.ai.beginCombatWorkers(s.p,s.combat);final var slot=builder.enroll();
            final var future=new FutureTask<Integer>(AiAttackController.withDeadline(System.nanoTime()+TimeUnit.SECONDS.toNanos(10),() -> 0,slot)){
                @Override public boolean isCancelled(){throw failure;}
                @Override public Integer get(){throw new AssertionError("The observer must not call Future.get");}
            };
            future.run();builder.freeze(1,List.of(future),false);
        });
        Assert.assertSame(s.game.getEventObservationFailure(),failure);Assert.assertTrue(receipts(s).isEmpty());Assert.assertEquals(s.choices.get(s.choices.size()-1).data().get("status"),"COMPLETED");
        Assert.assertEquals(((Map<?,?>)s.ai.observationAccounting().snapshot().get("choiceEvidence")).get("scopeComplete"),false);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nativeInvokeFailureWithoutReturnedFuturesOmitsAnUnprovableWorkerReceipt(){
        final Setup s=setup();nativeCall(s,() -> {
            final var builder=s.ai.beginCombatWorkers(s.p,s.combat);builder.enroll();builder.freeze(1,null,false);
        });
        Assert.assertTrue(receipts(s).isEmpty());Assert.assertNull(s.game.getEventObservationFailure());close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void slotsReachOnlyPrimitiveSinkStateAndRetirementReleasesTheBuilderFrame()throws Exception{
        final Setup s=setup();nativeCall(s,() -> {
            try{
                final var builder=s.ai.beginCombatWorkers(s.p,s.combat);final var slot=builder.enroll();slot.start();
                final Object sink=field(slot,"sink");
                for(final var f:slot.getClass().getDeclaredFields()){
                    if(java.lang.reflect.Modifier.isStatic(f.getModifiers())||f.getType().isPrimitive()){continue;}
                    f.setAccessible(true);Assert.assertSame(f.get(slot),sink,"Slot must not retain builder/frame/Game/task");
                }
                for(final var f:sink.getClass().getDeclaredFields()){
                    if(java.lang.reflect.Modifier.isStatic(f.getModifiers())){continue;}
                    Assert.assertTrue(f.getType().isPrimitive()||f.getType().isArray()&&f.getType().getComponentType().isPrimitive(),f.getName());
                }
                s.ai.retireCombatCapture();s.game.closeEventObservations();slot.terminal(AiCombatWorkers.RETURNED);builder.freeze(1,List.of(new FutureTask<>(() -> 0)),false);
                Assert.assertNull(field(builder,"frame"));Assert.assertNull(field(builder,"sink"));Assert.assertEquals(((byte[])field(sink,"states"))[0],AiCombatWorkers.RUNNING);
            }catch(Exception e){throw new IllegalStateException(e);}
        });Assert.assertTrue(receipts(s).isEmpty());close(s);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void forcedAttackWorkerInheritsEarlierPredictionDeadline() {
        final Setup s = setup();
        final var attacker = addCardToZone("Juggernaut", s.p, ZoneType.Battlefield);
        attacker.setSickness(false);
        final var combat = Mockito.spy(s.combat);
        s.game.getPhaseHandler().setCombat(combat);
        combat.initConstraints();
        s.game.AI_TIMEOUT = 60;
        record Sample(Thread worker, long before, long remaining, long after) { }
        final var sample = new AtomicReference<Sample>();
        Mockito.doAnswer(call -> {
            sample.set(new Sample(Thread.currentThread(), System.nanoTime(),
                    AITimeoutTracker.remainingNanos(), System.nanoTime()));
            return call.callRealMethod();
        }).when(combat).addAttacker(Mockito.same(attacker), Mockito.any());

        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        final Object limit = AITimeoutTracker.arm(deadline, false);
        try {
            s.ai.declareAttackersWithContext(s.p, combat, s.request);
            Assert.assertTrue(combat.getAttackers().contains(attacker));
            final Sample observation = sample.get();
            Assert.assertNotNull(observation);
            Assert.assertNotSame(observation.worker(), Thread.currentThread());
            Assert.assertTrue(observation.remaining() <= deadline - observation.before()
                    && observation.remaining() >= deadline - observation.after(),
                    "Unexpected attack worker time remaining in ns: " + observation.remaining());
            Assert.assertFalse(AITimeoutTracker.isActive(AITimeoutTracker.key(s.game.getId(), s.p.getId())));
        } finally {
            AITimeoutTracker.disarm(limit);
            close(s);
        }
    }

    @Test(groups={"UnitTest","fast"})
    public void actualForcedAttackSubmissionProducesWorkerReceiptBeforeNativeReturn(){
        final Setup s=setup();addCardToZone("Juggernaut",s.p,ZoneType.Battlefield).setSickness(false);
        addCardToZone("Grizzly Bears",s.p,ZoneType.Battlefield).setSickness(false);addCardToZone("Runeclaw Bear",s.p,ZoneType.Battlefield).setSickness(false);
        s.combat.initConstraints();s.game.AI_TIMEOUT=20;s.ai.declareAttackersWithContext(s.p,s.combat,s.request);
        Assert.assertEquals(receipts(s).size(),1);final var body=body(receipts(s).get(0));Assert.assertEquals(body.get("totalTasks"),3);Assert.assertEquals(body.get("enrolled"),3);
        Assert.assertEquals(body.get("coverage"),"COMPLETE");Assert.assertEquals(body.get("futureCancelled"),0);Assert.assertEquals(((Map<?,?>)body.get("states")).get("RETURNED"),3);
        Assert.assertTrue(s.combat.getAttackers().stream().anyMatch(c -> c.getName().equals("Juggernaut")));
        Assert.assertEquals(s.choices.get(s.choices.size()-1).data().get("status"),"COMPLETED");Assert.assertNull(s.game.getEventObservationFailure());close(s);
    }
}
