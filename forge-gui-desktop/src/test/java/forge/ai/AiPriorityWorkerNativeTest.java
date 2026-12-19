package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Actual native evaluation helper/FutureTask; controlled ability faults, no synthetic native get implementation. */
public class AiPriorityWorkerNativeTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservation observation, SpellAbility ability, List<Map<String, Object>> parents) { }
    private Fixture fixture() throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture(); owner.getAi().setFlatMonteCarloOverride(false);
        for (Player player : game.getPlayers()) { fillLibrary(player, 20); }
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var card = addCardToZone("Archivist", p, ZoneType.Battlefield);
        final var sa = Mockito.spy(card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow()); sa.setActivatingPlayer(p);
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } }); game.setRecordAiDecisions(true);
        return new Fixture(game, p, other, owner, owner.getAi(), (AiPriorityObservation) get(owner.getAi(), "priorityObservation"), sa, parents);
    }
    private Object get(Object owner, String name) throws Exception { final var field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
    private void set(Object owner, String name, Object value) throws Exception { final var field = owner.getClass().getDeclaredField(name); field.setAccessible(true); field.set(owner, value); }
    private AiPriorityObservation.Invocation begin(Fixture f) {
        final var source = f.observation.begin(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game,
                f.game.getPhaseHandler(), f.p, f.other, PhaseType.END_OF_TURN), f.game.getPhaseHandler(), true);
        source.beginStages(); source.beginWorkers(); return source;
    }
    private SpellAbility single(Fixture f, AiPriorityObservation.Invocation source) throws Throwable {
        final var method = AiController.class.getDeclaredMethod("chooseSpellAbilityToPlayFromList", List.class, boolean.class, AiPriorityObservation.Invocation.class); method.setAccessible(true);
        final boolean previous = AiPlanningSuppression.enter(true);
        try { return (SpellAbility) method.invoke(f.brain, new ArrayList<>(List.of(f.ability)), false, source); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
        finally { AiPlanningSuppression.restore(previous); }
    }
    private AiPriorityWorkers pool(AiPriorityObservation.Invocation source) throws Exception { return ((AiPriorityDecisionRecorder) get(source, "recorder")).beginWorkers(); }
    private Map<?, ?> receipt(Fixture f) {
        Assert.assertEquals(f.parents.size(), 1); final var projection = (Map<?, ?>) f.parents.get(0).get("workerProcedures");
        Assert.assertEquals(projection.get("coverage"), "COMPLETE"); final var rows = (List<?>) projection.get("value"); Assert.assertEquals(rows.size(), 1); return (Map<?, ?>) rows.get(0);
    }
    private void publish(Fixture f, AiPriorityObservation.Invocation source) { source.returned(null, AiPriorityDecisionRecorder.Status.COMPLETED); f.observation.end(source); }
    private void close(Fixture f) { f.game.closeEventObservations(); f.brain.retireRecordedActions(); }
    private AITimeoutTracker.Expired expired() {
        final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        try { return Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(token); }
    }

    @DataProvider public Object[][] nestedLimits() {
        return new Object[][] {{10, 60}, {60, 10}};
    }

    @Test(dataProvider = "nestedLimits", groups = {"UnitTest", "fast"})
    public void nestedEvaluationKeepsTheEarlierDeadline(int callerSeconds, int gameSeconds) throws Throwable {
        final var f = fixture();
        f.game.AI_TIMEOUT = gameSeconds;
        final var source = begin(f);
        final var key = AITimeoutTracker.key(f.game.getId(), f.p.getId());
        final var worker = new AtomicReference<Thread>();
        final long caller = System.nanoTime() + TimeUnit.SECONDS.toNanos(callerSeconds);
        Mockito.doAnswer(call -> {
            worker.set(Thread.currentThread());
            final long session = AITimeoutTracker.deadlineNanos(key, 0);
            final long expected = callerSeconds < gameSeconds ? caller : session;
            Assert.assertTrue(session - System.nanoTime() > 0);
            assertArmedUntil(expected);
            return false;
        }).when(f.ability).canPlay();
        final Object limit = AITimeoutTracker.arm(caller, false);
        try {
            Assert.assertNull(single(f, source));
            publish(f, source);
            Assert.assertNotNull(worker.get());
            Assert.assertNotSame(worker.get(), Thread.currentThread());
            Assert.assertEquals(receipt(f).get("workerOutcome"), "RETURNED");
            assertArmedUntil(caller);
            Assert.assertFalse(AITimeoutTracker.isActive(key));
        } finally {
            AITimeoutTracker.disarm(limit);
            close(f);
        }
    }

    private static void assertArmedUntil(long deadline) {
        final long before = System.nanoTime();
        final long remaining = AITimeoutTracker.remainingNanos();
        final long after = System.nanoTime();
        Assert.assertTrue(remaining <= deadline - before && remaining >= deadline - after,
                "Expected remaining time near " + (deadline - before) + " ns, got " + remaining);
    }

    @DataProvider public Object[][] outcomes() { return new Object[][] {{"RETURN"}, {"EXPIRED"}, {"RUNTIME"}, {"ERROR"}}; }
    @Test(dataProvider = "outcomes", groups = {"UnitTest", "fast"})
    public void actualNativeFutureDistinguishesCompletedPartialExpiryAndExecutionFailure(String kind) throws Throwable {
        final var f = fixture(); final var source = begin(f); final var calls = new AtomicInteger(); final var worker = new AtomicReference<Thread>();
        final Throwable failure = kind.equals("EXPIRED") ? expired() : kind.equals("ERROR") ? new AssertionError("native evaluation") : new IllegalStateException("native evaluation");
        Mockito.doAnswer(call -> { calls.incrementAndGet(); worker.set(Thread.currentThread()); Assert.assertTrue(AiPlanningSuppression.active());
            if (!kind.equals("RETURN")) { throw failure; } return false; }).when(f.ability).canPlay();
        Assert.assertNull(single(f, source)); Assert.assertEquals(calls.get(), 1); Assert.assertNotSame(worker.get(), Thread.currentThread());
        Assert.assertEquals(worker.get().getName(), "Game AI Eval"); Assert.assertEquals(pool(source).reservedScalars(), 16);
        final var banks = (AiPriorityWorkers.Bank[]) get(pool(source), "banks");
        Assert.assertEquals(get(banks[0].sink, "scalarClosed"), kind.equals("RUNTIME") || kind.equals("ERROR"));
        publish(f, source); final var row = receipt(f);
        Assert.assertEquals(row.get("getOutcome"), kind.equals("RUNTIME") || kind.equals("ERROR") ? "ERROR" : "RETURNED");
        Assert.assertEquals(row.get("workerOutcome"), switch (kind) { case "EXPIRED" -> "EXPIRED"; case "RETURN" -> "RETURNED"; default -> "THREW"; });
        Assert.assertEquals(row.get("cancelRequested"), kind.equals("RUNTIME") || kind.equals("ERROR"));
        Assert.assertNull(row.get("stopAttempted")); Assert.assertNull(f.game.getEventObservationFailure()); Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED");
        Assert.assertEquals(f.parents.get(0).get("passCause"), "UNKNOWN", "A helper alone has no actual final caller/result witness"); Assert.assertFalse(AiPlanningSuppression.active()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeCleanupFailureOverridesItsEarlierReturnExpressionWithoutBeingAnObservationFailure() throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(false).when(f.ability).canPlay();
        final var original = get(f.brain, "evaluationDecision"); final var failure = new IllegalStateException("native ThreadLocal cleanup");
        final var legacy = new AiDecisionRecorder(f.game, f.p, f.game.nextAiDecisionSequence());
        set(f.brain, "decisionRecorder", legacy);
        set(f.brain, "evaluationDecision", new ThreadLocal<AiDecisionRecorder>() { @Override public void remove() { throw failure; } });
        try { Assert.assertNull(single(f, source)); }
        finally { set(f.brain, "evaluationDecision", original); set(f.brain, "decisionRecorder", null); }
        publish(f, source); final var row = receipt(f); Assert.assertEquals(row.get("getOutcome"), "ERROR"); Assert.assertEquals(row.get("workerOutcome"), "THREW");
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void secondaryProcedureErrorCannotReplaceAnOriginalNativeCleanupError() throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(false).when(f.ability).canPlay();
        final var primary = new AssertionError("native session cleanup"); final var secondary = new AssertionError("procedure observation");
        final var recorder = get(source, "recorder"); final var facts = Mockito.spy(pool(source)); set(recorder, "workers", facts);
        Mockito.doThrow(secondary).when(facts).finish(Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        final var key = AITimeoutTracker.key(f.game.getId(), f.p.getId());
        try {
            try (var timer = Mockito.mockStatic(AITimeoutTracker.class, Mockito.CALLS_REAL_METHODS)) {
                timer.when(() -> AITimeoutTracker.end(key)).thenThrow(primary);
                Assert.assertSame(Assert.expectThrows(Error.class, () -> single(f, source)), primary);
            }
            Assert.assertEquals(primary.getSuppressed(), new Throwable[] {secondary});
            source.threw(primary); f.observation.end(source);
            Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(f.parents.get(0).get("status"), "ERROR");
            Mockito.verify(f.ability, Mockito.times(1)).canPlay();
        } finally { AITimeoutTracker.end(key); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualTimedGetAndExistingStopFallbackFreezeUnknownLiveWorkerWithoutInventingDeath() throws Throwable {
        final var f = fixture(); f.game.AI_TIMEOUT = 1; final var source = begin(f); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var worker = new AtomicReference<Thread>();
        Mockito.doAnswer(call -> { worker.set(Thread.currentThread()); entered.countDown();
            while (release.getCount() != 0) { try { release.await(); } catch (InterruptedException ignored) { /* deliberately noncooperative native test collaborator */ } }
            return false; }).when(f.ability).canPlay();
        try {
            Assert.assertNull(single(f, source)); Assert.assertEquals(entered.getCount(), 0L); publish(f, source); final var row = receipt(f);
            final var prefix = (Map<?, ?>) f.parents.get(0).get("candidates");
            Assert.assertEquals(prefix.get("coverage"), "PREFIX"); Assert.assertEquals(prefix.get("reason"), "CLOSED"); Assert.assertEquals(prefix.get("value"), List.of());
            Assert.assertEquals(row.get("getOutcome"), "TIMED_OUT"); Assert.assertEquals(row.get("cancelRequested"), true);
            Assert.assertEquals(row.get("joinInterrupted"), false); Assert.assertEquals(row.get("aliveAtCheck"), true); Assert.assertEquals(row.get("stopAttempted"), true);
            if (Boolean.TRUE.equals(row.get("stopUnsupported"))) { Assert.assertEquals(row.get("workerOutcome"), "UNKNOWN"); Assert.assertTrue(worker.get().isAlive()); }
            final Object frozen = row.get("workerOutcome"); release.countDown(); worker.get().join(5000);
            Assert.assertFalse(worker.get().isAlive()); Assert.assertEquals(receipt(f).get("workerOutcome"), frozen); Assert.assertNull(f.game.getEventObservationFailure());
            Assert.assertSame(f.parents.get(0).get("candidates"), prefix, "Late native completion cannot add a row to the immutable cutoff prefix");
        } finally { release.countDown(); if (worker.get() != null) { worker.get().join(5000); } close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualGetInterruptionIsSeparateFromJoinInterruptionAndOuterStatus() throws Exception {
        final var f = fixture(); f.game.AI_TIMEOUT = 30; final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var caller = new AtomicReference<Thread>();
        Mockito.doAnswer(call -> { entered.countDown(); try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) { } return false; }).when(f.ability).canPlay();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> {
                caller.set(Thread.currentThread()); final var source = begin(f);
                try { Assert.assertNull(single(f, source)); publish(f, source); return receipt(f); }
                catch (Throwable failure) { throw new AssertionError(failure); }
                finally { Thread.interrupted(); }
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); caller.get().interrupt(); final var row = result.get(8, TimeUnit.SECONDS);
            Assert.assertEquals(row.get("getOutcome"), "INTERRUPTED"); Assert.assertEquals(row.get("joinInterrupted"), false); Assert.assertEquals(row.get("aliveAtCheck"), false);
            Assert.assertEquals(row.get("cancelRequested"), true); Assert.assertNull(row.get("stopAttempted")); Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void secondActualInterruptionRecordsJoinFailureAndKeepsInterruptedParentProjectionUnavailable() throws Exception {
        final var f = fixture(); f.game.AI_TIMEOUT = 30;
        final var entered = new CountDownLatch(1); final var cancelled = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var caller = new AtomicReference<Thread>(); final var worker = new AtomicReference<Thread>();
        Mockito.doAnswer(call -> {
            worker.set(Thread.currentThread()); entered.countDown();
            while (release.getCount() != 0) { try { release.await(); } catch (InterruptedException ignored) { cancelled.countDown(); } }
            return false;
        }).when(f.ability).canPlay();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> {
                caller.set(Thread.currentThread()); final var source = begin(f);
                try {
                    Assert.assertNull(single(f, source)); Assert.assertTrue(Thread.currentThread().isInterrupted());
                    final var banks = (AiPriorityWorkers.Bank[]) get(pool(source), "banks"); final var row = (Map<?, ?>) get(banks[0], "receipt");
                    publish(f, source); return row;
                } catch (Throwable failure) { throw new AssertionError(failure); }
                finally { Thread.interrupted(); }
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); caller.get().interrupt(); Assert.assertTrue(cancelled.await(5, TimeUnit.SECONDS)); caller.get().interrupt();
            final var row = result.get(8, TimeUnit.SECONDS); Assert.assertEquals(row.get("getOutcome"), "INTERRUPTED"); Assert.assertEquals(row.get("joinInterrupted"), true);
            Assert.assertEquals(row.get("aliveAtCheck"), true); Assert.assertEquals(row.get("stopAttempted"), true);
            final var projection = (Map<?, ?>) f.parents.get(0).get("workerProcedures"); Assert.assertEquals(projection.get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection.get("reason"), "INTERRUPTED");
            Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); if (worker.get() != null) { worker.get().join(5000); } executor.shutdownNow(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void procedureScopeCannotReopenAfterItsFirstInterruptedFactoryRefusal() throws Exception {
        final var f = fixture();
        final var source = f.observation.begin(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game,
                f.game.getPhaseHandler(), f.p, f.other, PhaseType.END_OF_TURN), f.game.getPhaseHandler(), true);
        try {
            Thread.currentThread().interrupt(); source.beginWorkers(); Thread.interrupted(); source.beginWorkers();
            Assert.assertNull(pool(source)); publish(f, source);
            final var projection = (Map<?, ?>) f.parents.get(0).get("workerProcedures"); Assert.assertEquals(projection.get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection.get("reason"), "INTERRUPTED");
        } finally { Thread.interrupted(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void procedureSetupObservationExpiryNeverBecomesNativeTimeoutOrChangesTheWait() throws Exception {
        final var f = fixture(); f.game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, f.p); f.brain.setFlatMonteCarloOverride(true); final var failure = expired();
        try (var storage = Mockito.mockStatic(AiPriorityWorkers.class, Mockito.CALLS_REAL_METHODS)) {
            storage.when(() -> AiPriorityWorkers.begin(Mockito.any(), Mockito.eq(true))).thenThrow(failure);
            final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, f.game.getPhaseHandler(), f.p, f.p, PhaseType.UPKEEP);
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request)); storage.verify(() -> AiPriorityWorkers.begin(Mockito.any(), Mockito.eq(true)), Mockito.times(1));
        }
        Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertEquals(f.parents.get(0).get("passCause"), "WAIT_FOR_MAIN");
        Assert.assertEquals(((Map<?, ?>) f.parents.get(0).get("workerProcedures")).get("reason"), "CAPTURE_FAILED"); Assert.assertSame(f.game.getEventObservationFailure(), failure); close(f);
    }
}
