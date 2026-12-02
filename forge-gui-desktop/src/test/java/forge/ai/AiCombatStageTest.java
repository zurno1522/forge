package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.CombatObservationContext;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Actual native checkpoints, search application, and original-thread callback ownership. */
public class AiCombatStageTest extends AITest {
    private record Setup(Game game,Player turn,Player other,Player subject,PlayerControllerAi ai,
                         Combat combat,CombatDeclarationRequest request,List<AiChoiceEvent> choices){ }
    private Setup setup(boolean attack,boolean creatures){
        final Game game=initAndCreateGame();final Player turn=game.getPlayers().get(1),other=game.getPlayers().get(0),subject=attack?turn:other;
        if(creatures){addCardToZone("Grizzly Bears",turn,ZoneType.Battlefield).setSickness(false);addCardToZone("Runeclaw Bear",other,ZoneType.Battlefield);}
        final var ai=(PlayerControllerAi)subject.getController();ai.configureInputCapture();ai.configureCombatCapture();ai.getAi().setFlatMonteCarloOverride(false);
        game.getPhaseHandler().devModeSet(attack?PhaseType.COMBAT_DECLARE_ATTACKERS:PhaseType.COMBAT_DECLARE_BLOCKERS,turn);
        final Combat combat=new Combat(turn);game.getPhaseHandler().setCombat(combat);
        if(!attack && creatures){combat.addAttacker(turn.getCreaturesInPlay().getFirst(),other);}
        final var request=new CombatDeclarationRequest(attack?CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION:CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,subject,subject,combat);
        final List<AiChoiceEvent> choices=new ArrayList<>();game.observeEventEmission(event -> {if(event instanceof AiChoiceEvent value){choices.add(value);}});game.setRecordAiDecisions(true);
        return new Setup(game,turn,other,subject,ai,combat,request,choices);
    }
    private List<String> points(Setup s){return s.choices.stream().map(AiChoiceEvent::data).filter(c -> "NATIVE_STAGE".equals(c.get("tag"))).map(c -> (String)((Map<?,?>)c.get("body")).get("point")).toList();}
    private void stage(Setup s,AiCombatRecorder.Point point){s.ai.observeCombatStage(s.subject,s.combat,s.request.origin(),point);}
    private void close(Setup s){s.ai.retireCombatCapture();s.game.closeEventObservations();}
    private void nativeCall(Setup s){if(s.subject==s.turn){s.ai.declareAttackersWithContext(s.subject,s.combat,s.request);}else{s.ai.declareBlockersWithContext(s.subject,s.combat,s.request);}}

    @DataProvider public Object[][] paths(){return new Object[][]{{true,false},{false,false},{true,true},{false,true}};}
    @Test(dataProvider="paths",groups={"UnitTest","fast"})
    public void actualNormalAndExpiredNativeDeclarationsReportTheirRealCheckpoints(boolean attack,boolean expired){
        final Setup s=setup(attack,true);final var key=AITimeoutTracker.key(s.game.getId(),s.subject.getId());
        if(expired){AITimeoutTracker.begin(key,0);}
        try{
            nativeCall(s);final var points=points(s);
            if(expired){
                Assert.assertTrue(points.contains("OUTER_EXPIRED"),points.toString());Assert.assertFalse(points.contains("HEURISTIC_RETURNED"));
                Assert.assertTrue(points.contains(attack?"FEASIBILITY_FILTERED":"REQUIRED_BLOCKS_COMPLETED"));
            }else{Assert.assertEquals(points,attack?List.of("HEURISTIC_RETURNED","BANDING_RETURNED","FEASIBILITY_FILTERED"):List.of("HEURISTIC_RETURNED"));}
            final var terminal=s.choices.get(s.choices.size()-1).data();Assert.assertEquals(terminal.get("status"),"COMPLETED");
            Assert.assertFalse(points.stream().anyMatch(p -> p.startsWith("SEARCH_")),"Disabled search is not an entered unchanged search");
            Assert.assertTrue(s.choices.subList(1,s.choices.size()-1).stream().allMatch(c -> "EVIDENCE".equals(c.data().get("status"))));
            Assert.assertNull(s.game.getEventObservationFailure());
        }finally{if(expired){AITimeoutTracker.end(key);}close(s);}
    }

    @Test(groups={"UnitTest","fast"})
    public void nestedUnsupportedSameQuestionCannotBorrowTheOuterStageScopeAndRestoresItAfterwards(){
        final Setup s=setup(true,false);
        AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,s.request,s.request.origin(),() -> {
            stage(s,AiCombatRecorder.Point.HEURISTIC_RETURNED);
            final var nested=new CombatDeclarationRequest(s.request.origin(),s.subject,s.subject,s.combat);
            AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,nested,nested.origin(),() -> {stage(s,AiCombatRecorder.Point.BANDING_RETURNED);return null;});
            stage(s,AiCombatRecorder.Point.FEASIBILITY_FILTERED);return null;
        });
        Assert.assertEquals(points(s),List.of("HEURISTIC_RETURNED","FEASIBILITY_FILTERED"));
        Assert.assertEquals(s.ai.inputContextState().nextAdmission().get("ordinal"),2L);
        stage(s,AiCombatRecorder.Point.BANDING_RETURNED);Assert.assertEquals(points(s).size(),2);close(s);
    }

    @Test(groups={"UnitTest","fast"},timeOut=10000)
    public void wrongThreadWorkingCombatSubjectOriginAndPointReadNoOptionalGraph()throws Exception{
        final Setup s=setup(true,false);final AtomicReference<Throwable> failure=new AtomicReference<>();
        AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,s.request,s.request.origin(),() -> {
            final long remaining=s.ai.inputContextState().remainingWork();
            s.ai.observeCombatStage(s.other,s.combat,s.request.origin(),AiCombatRecorder.Point.HEURISTIC_RETURNED);
            s.ai.observeCombatStage(s.subject,new Combat(s.subject),s.request.origin(),AiCombatRecorder.Point.HEURISTIC_RETURNED);
            s.ai.observeCombatStage(s.subject,s.combat,CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,AiCombatRecorder.Point.HEURISTIC_RETURNED);
            stage(s,AiCombatRecorder.Point.REQUIRED_BLOCKS_COMPLETED);
            final Thread worker=new Thread(() -> {try{stage(s,AiCombatRecorder.Point.HEURISTIC_RETURNED);}catch(Throwable t){failure.set(t);}});
            synchronized(s.ai){
                worker.start();try{worker.join(5000);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                Assert.assertFalse(worker.isAlive(),"A foreign thread must reject before reading/locking the pending frame");
            }
            Assert.assertFalse(worker.isAlive());Assert.assertNull(failure.get());Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);return null;
        });
        Assert.assertTrue(points(s).isEmpty());close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nativeStagesShareThePrefixWithEngineEvidenceAndReserveTheObservedClose(){
        final Setup s=setup(true,false);
        AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,s.request,s.request.origin(),() -> {
            for(int i=0;i<20;i++){stage(s,AiCombatRecorder.Point.HEURISTIC_RETURNED);}return null;
        });
        Assert.assertEquals(points(s).size(),16);
        Assert.assertNull(s.ai.captureCombatEvidence(new CombatObservationContext.Repair(s.request,s.combat),null));
        final var end=s.ai.captureCombatEvidence(new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null);
        Assert.assertEquals(end.data().get("ordinal"),17);Assert.assertEquals(((Map<?,?>)end.data().get("body")).get("omittedEvidence"),5L);close(s);
    }

    private void refine(Setup s){
        try{
            final var method=AiController.class.getDeclaredMethod("refineAttackWithFlatMonteCarlo",Player.class,Combat.class);method.setAccessible(true);method.invoke(s.ai.getAi(),s.subject,s.combat);
        }catch(InvocationTargetException e){if(e.getCause() instanceof Error error){throw error;}if(e.getCause() instanceof RuntimeException runtime){throw runtime;}throw new IllegalStateException(e.getCause());}
        catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private void searchEnabled(Setup s){s.game.AI_FLAT_MONTE_CARLO=true;s.ai.getAi().setFlatMonteCarloOverride(true);s.ai.getAi().setFlatMonteCarloAttackOverride(true);}

    @Test(groups={"UnitTest","fast"})
    public void anActuallyEnteredSingleCandidateSearchReportsUnchangedRatherThanClaimingItWasSkipped(){
        final Setup s=setup(true,false);searchEnabled(s);
        AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,s.request,s.request.origin(),() -> {refine(s);return null;});
        Assert.assertNotNull(s.ai.getAi().getLastFlatMonteCarloResult());Assert.assertEquals(s.ai.getAi().getLastFlatMonteCarloResult().reason,"single-candidate");
        Assert.assertEquals(points(s),List.of("SEARCH_NOT_REPLACED"));close(s);
    }

    @Test(groups={"UnitTest","fast"},timeOut=60000)
    public void actualSearchReplacementSnapshotIsTakenAfterApplyingTheChosenAttack(){
        final Setup s=setup(true,false);searchEnabled(s);s.game.AI_FLAT_MONTE_CARLO_MAX=true;s.game.AI_TIMEOUT=20;
        final Card bear=addCardToZone("Colossal Dreadmaw",s.subject,ZoneType.Battlefield);bear.setSickness(false);
        addCardToZone("Runeclaw Bear",s.other,ZoneType.Battlefield);
        final Card lure=addCardToZone("Lure",s.subject,ZoneType.Battlefield);lure.attachToEntity(bear,null);
        for(int i=0;i<10;i++){addCardToZone("Forest",s.subject,ZoneType.Library);addCardToZone("Mountain",s.other,ZoneType.Library);}
        AiCombatRecorder.observeDeclaration(s.ai,s.subject,s.combat,s.request,s.request.origin(),() -> {refine(s);return null;});
        final var result=s.ai.getAi().getLastFlatMonteCarloResult();Assert.assertNotNull(result);Assert.assertTrue(result.decidedByRollouts,result.reason);
        Assert.assertTrue(s.combat.getAttackers().contains(bear),"Search reason="+result.reason+", chosen="+result.attackers+", points="+points(s));Assert.assertEquals(points(s),List.of("SEARCH_REPLACED"));
        final var fact=s.choices.stream().map(AiChoiceEvent::data).filter(c -> "NATIVE_STAGE".equals(c.get("tag"))).findFirst().orElseThrow();
        final var projection=(Map<?,?>)((Map<?,?>)fact.get("body")).get("assignment");Assert.assertEquals(((List<?>)projection.get("value")).size(),1);
        final var edge=(Map<?,?>)((List<?>)projection.get("value")).get(0);Assert.assertEquals(((Map<?,?>)edge.get("attacker")).get("id"),bear.getId());close(s);
    }
}
