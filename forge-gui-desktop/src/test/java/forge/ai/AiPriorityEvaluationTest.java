package forge.ai;

import forge.game.Game;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Inactive causal module: actual recorder/pool/token authority, native facts and immutable publication. */
public class AiPriorityEvaluationTest extends AITest {
    private record Fixture(Game game, Player player, PlayerControllerAi owner, AiPriorityCapture capture,
                           AiPriorityDecisionRecorder recorder, List<Map<String, Object>> parents) { }
    private Fixture fixture() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0); final var owner = (PlayerControllerAi) p.getController();
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p); game.setRecordAiDecisions(true);
        final var capture = AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), null);
        final var recorder = new AiPriorityDecisionRecorder(game, p.getId(), game.nextAiDecisionSequence(), capture, null, null);
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        game.observeEventEmission(new EventEmissionObserver() { @Override public void capture(Event e) { } @Override public void close() { recorder.retire(); } });
        return new Fixture(game, p, owner, capture, recorder, parents);
    }
    private void budget(Fixture f, long value) throws Exception { final var state = f.owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); ((AtomicLong) field.get(state)).set(value); }
    private AiPriorityWorkers.Bank end(Fixture f, AiPriorityEvaluation token, AiPriorityWorkers.GetOutcome get, AiPriorityWorkers.WorkerOutcome worker, Boolean discovered) throws Exception {
        final var pool = f.recorder.beginWorkers(); final var bank = pool.bank(false); Assert.assertTrue(f.recorder.bindEvaluation(token, bank)); final var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> { Assert.assertTrue(bank.sink.enterWorker()); switch (worker) { case RETURNED -> bank.sink.returned(); case EXPIRED -> bank.sink.expired(); case THREW -> bank.sink.threw(); default -> { } } }).get(5, TimeUnit.SECONDS);
        } finally { executor.shutdownNow(); }
        pool.finish(bank, get, get != AiPriorityWorkers.GetOutcome.RETURNED, null, null, null, null); Assert.assertTrue(f.recorder.observeEvaluation(token, bank, discovered)); return bank;
    }
    private String publish(Fixture f) { f.recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED); Assert.assertEquals(f.parents.size(), 1); return (String) f.parents.get(0).get("passCause"); }
    private void close(Fixture f) { f.recorder.retire(); f.game.closeEventObservations(); }

    @DataProvider public Object[][] single() { return new Object[][] {
            {"RETURNED", "RETURNED", "NO_APPROVED_CANDIDATES"}, {"RETURNED", "EXPIRED", "EVALUATION_TIMEOUT"},
            {"RETURNED", "UNKNOWN", "UNKNOWN"}, {"TIMED_OUT", "UNKNOWN", "EVALUATION_TIMEOUT"},
            {"INTERRUPTED", "UNKNOWN", "EVALUATION_INTERRUPTED"}, {"ERROR", "THREW", "EVALUATION_ERROR"}}; }
    @Test(dataProvider = "single", groups = {"UnitTest", "fast"})
    public void exactCurrentEmptySingleUsesItsOwnActualBankEndFacts(String get, String worker, String cause) throws Exception {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); final var bank = end(f, token, AiPriorityWorkers.GetOutcome.valueOf(get), AiPriorityWorkers.WorkerOutcome.valueOf(worker), null);
        Assert.assertTrue(f.recorder.evaluationResultEmpty(token, true)); Assert.assertFalse(f.recorder.observeEvaluation(token, bank, false)); f.recorder.singleEvaluationPass(token);
        Assert.assertEquals(publish(f), cause); Assert.assertFalse(f.recorder.evaluationResultEmpty(token, true)); assertDetached(token, Collections.newSetFromMap(new IdentityHashMap<>())); close(f);
    }

    @DataProvider public Object[][] inputs() { return new Object[][] {{true, "NO_APPROVED_CANDIDATES"}, {false, "UNKNOWN"}}; }
    @Test(dataProvider = "inputs", groups = {"UnitTest", "fast"})
    public void originalNonnullEmptyInputWitnessDiffersFromNullWithoutInventingAWorker(boolean nonnull, String cause) {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC);
        Assert.assertTrue(f.recorder.evaluationInputEmpty(token, nonnull)); Assert.assertTrue(f.recorder.evaluationResultEmpty(token, true)); f.recorder.singleEvaluationPass(token);
        Assert.assertEquals(publish(f), cause); Assert.assertEquals(((Map<?, ?>) f.parents.get(0).get("workerProcedures")).get("coverage"), "UNAVAILABLE"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void partialApprovalDoesNotBecomeAnEvaluationPassAndAResultCannotBeFilledRetroactively() throws Exception {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); end(f, token, AiPriorityWorkers.GetOutcome.RETURNED, AiPriorityWorkers.WorkerOutcome.EXPIRED, false);
        Assert.assertTrue(f.recorder.evaluationResultEmpty(token, false)); f.recorder.singleEvaluationPass(token); Assert.assertEquals(publish(f), "UNKNOWN"); close(f);
        final var missing = fixture(); final var later = missing.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); final var pool = missing.recorder.beginWorkers(); final var bank = pool.bank(false);
        Assert.assertTrue(missing.recorder.bindEvaluation(later, bank)); Assert.assertTrue(missing.recorder.evaluationResultEmpty(later, true)); pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
        Assert.assertFalse(missing.recorder.observeEvaluation(later, bank, false)); missing.recorder.singleEvaluationPass(later); Assert.assertEquals(publish(missing), "UNKNOWN"); close(missing);
    }

    @DataProvider public Object[][] preliminary() { return new Object[][] {{false, "UNKNOWN"}, {true, "NO_APPROVED_CANDIDATES"}}; }
    @Test(dataProvider = "preliminary", groups = {"UnitTest", "fast"})
    public void preliminaryEvidenceCanOnlyRefuseNormalExhaustionAndNeverSupplyAnEarlierFailure(boolean normal, String expected) throws Exception {
        final var f = fixture(); final var prior = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.BEFORE_LAND);
        if (normal) { Assert.assertTrue(f.recorder.evaluationInputEmpty(prior, true)); }
        else { end(f, prior, AiPriorityWorkers.GetOutcome.ERROR, AiPriorityWorkers.WorkerOutcome.THREW, false); }
        Assert.assertTrue(f.recorder.evaluationResultEmpty(prior, true)); f.recorder.preliminaryPass(AiPriorityEvaluation.Role.BEFORE_LAND, prior);
        final var current = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); Assert.assertTrue(f.recorder.evaluationInputEmpty(current, true)); Assert.assertTrue(f.recorder.evaluationResultEmpty(current, true));
        f.recorder.singleEvaluationPass(current); Assert.assertEquals(publish(f), expected); close(f);
    }

    @DataProvider public Object[][] pools() { return new Object[][] {
            {"UNKNOWN", null, true, false, false, false, "UNKNOWN"}, {"UNKNOWN", null, false, false, false, false, "EVALUATION_TIMEOUT"},
            {"THREW", false, true, false, false, false, "EVALUATION_TIMEOUT"}, {"THREW", true, true, false, false, false, "UNKNOWN"},
            {"THREW", false, true, true, false, false, "UNKNOWN"}, {"THREW", false, true, false, true, false, "UNKNOWN"},
            {"THREW", false, true, false, false, true, "UNKNOWN"}}; }
    @Test(dataProvider = "pools", groups = {"UnitTest", "fast"})
    public void anEmptyPoolNeedsARealNegativeDiscoveryWitnessAndNoCompetingLaterSource(String worker, Boolean discovered, boolean discovery, boolean counter, boolean extra, boolean error, String cause) throws Exception {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.REACTIVE_POOL); end(f, token, AiPriorityWorkers.GetOutcome.TIMED_OUT, AiPriorityWorkers.WorkerOutcome.valueOf(worker), discovered);
        Assert.assertTrue(f.recorder.evaluationResultEmpty(token, true)); f.recorder.emptyPoolPass(token, counter, extra, error, discovery); Assert.assertEquals(publish(f), cause); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void normalConfigFallbackUsesItsOwnCauseInsteadOfPretendingUniversalExhaustion() throws Exception {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.REACTIVE_FALLBACK); end(f, token, AiPriorityWorkers.GetOutcome.RETURNED, AiPriorityWorkers.WorkerOutcome.RETURNED, false);
        Assert.assertTrue(f.recorder.evaluationResultEmpty(token, true)); f.recorder.singleEvaluationPass(token); Assert.assertEquals(publish(f), "FALLBACK_NO_PLAY"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignRootRoleOrBankAndDuplicateBindingsCannotBorrowAuthority() throws Exception {
        final var f = fixture(); final var foreign = fixture();
        try {
            final var first = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); final var other = foreign.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC);
            final var bank = f.recorder.beginWorkers().bank(false); Assert.assertFalse(foreign.recorder.bindEvaluation(other, bank)); Assert.assertFalse(foreign.recorder.bindEvaluation(first, bank)); Assert.assertTrue(f.recorder.bindEvaluation(first, bank));
            Assert.assertFalse(f.recorder.bindEvaluation(first, bank)); final var second = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.REACTIVE_FALLBACK); Assert.assertFalse(f.recorder.bindEvaluation(second, bank));
            Assert.assertFalse(foreign.recorder.evaluationInputEmpty(first, true)); Assert.assertFalse(foreign.recorder.evaluationResultEmpty(first, true));
            final var nextBank = f.recorder.beginWorkers().bank(false); f.recorder.beginWorkers().finish(nextBank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
            Assert.assertFalse(f.recorder.observeEvaluation(first, nextBank, false)); f.recorder.emptyPoolPass(first, false, false, false, false);
            Assert.assertTrue(f.recorder.evaluationResultEmpty(first, true), "Wrong role did not consume the valid single token"); f.recorder.singleEvaluationPass(first); Assert.assertEquals(publish(f), "UNKNOWN");
        } finally { close(foreign); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void refusedFactoryHasNoAllocationRetryOrNewAdmissionAfterWorkBecomesAvailable() throws Exception {
        final var f = fixture(); budget(f, 2); final var before = f.owner.inputContextState().remainingWork();
        Assert.assertNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before); budget(f, 100);
        Assert.assertNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), 100L);
        Assert.assertNotNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.REACTIVE_POOL)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), 97L);
        Assert.assertEquals(f.owner.inputContextState().nextAdmission().get("ordinal"), 2L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalFactoryExpiryIsHealthOnTheActualInvocationAndCannotBecomeANativeTimeoutOrRetry() throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0); final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture();
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p); game.setRecordAiDecisions(true);
        final var field = AiController.class.getDeclaredField("priorityObservation"); field.setAccessible(true); final var observation = (AiPriorityObservation) field.get(owner.getAi());
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        final var source = observation.begin(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), game.getPhaseHandler(), true);
        final var armed = AITimeoutTracker.arm(System.nanoTime() - 1, false); final RuntimeException failure;
        try { failure = Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(armed); }
        try (var factory = Mockito.mockStatic(AiPriorityEvaluation.class, Mockito.CALLS_REAL_METHODS)) {
            factory.when(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any())).thenThrow(failure);
            Assert.assertNull(source.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC)); Assert.assertNull(source.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC));
            factory.verify(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any()), Mockito.times(1));
            source.returned(null, AiPriorityDecisionRecorder.Status.COMPLETED); observation.end(source);
            Assert.assertEquals(parents.size(), 1); Assert.assertEquals(parents.get(0).get("status"), "COMPLETED"); Assert.assertEquals(parents.get(0).get("passCause"), "UNKNOWN"); Assert.assertSame(game.getEventObservationFailure(), failure);
        } finally { game.closeEventObservations(); owner.getAi().retireRecordedActions(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualEpochRevocationAndPublicationCutoffRefuseLateFactsEvenAfterRecordingRestores() throws Exception {
        final var f = fixture(); final var token = f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC); final var bank = f.recorder.beginWorkers().bank(false);
        Assert.assertTrue(f.recorder.bindEvaluation(token, bank)); f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true);
        Assert.assertFalse(f.recorder.evaluationInputEmpty(token, true)); Assert.assertFalse(f.recorder.evaluationResultEmpty(token, true)); f.recorder.singleEvaluationPass(token); f.recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.ETB)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void pausedFactoryCannotBlockActualGameCloseOrBindOrPublishAfterItsOneAttempt() throws Exception {
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var holder = new AtomicReference<Fixture>(); final var caller = Executors.newSingleThreadExecutor(); final var closer = Executors.newSingleThreadExecutor();
        try {
            final var pending = caller.submit(() -> { final var f = fixture(); holder.set(f);
                try (var factory = Mockito.mockStatic(AiPriorityEvaluation.class, Mockito.CALLS_REAL_METHODS)) {
                    factory.when(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any())).thenAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); return call.callRealMethod(); });
                    Assert.assertNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC)); Assert.assertNull(f.recorder.beginEvaluation(AiPriorityEvaluation.Role.FINAL_HEURISTIC)); f.recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED);
                    factory.verify(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any()), Mockito.times(1));
                } finally { close(f); }
                return true;
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); closer.submit(() -> holder.get().game.closeEventObservations()).get(2, TimeUnit.SECONDS); release.countDown(); Assert.assertTrue(pending.get(5, TimeUnit.SECONDS)); Assert.assertTrue(holder.get().parents.isEmpty());
        } finally { release.countDown(); caller.shutdownNow(); closer.shutdownNow(); }
    }

    private void assertDetached(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value) || value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) { return; }
        Assert.assertTrue(value.getClass() == Object.class || value.getClass() == AiPriorityEvaluation.class || value.getClass() == AiPriorityEvaluation.Scope.class, "Forbidden causal retention: " + value.getClass());
        for (var field : value.getClass().getDeclaredFields()) { if (!Modifier.isStatic(field.getModifiers())) { field.setAccessible(true); assertDetached(field.get(value), seen); } }
    }
}
