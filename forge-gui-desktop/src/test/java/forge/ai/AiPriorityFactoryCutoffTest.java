package forge.ai;

import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Cutoff must not wait for coordinator capture factories, including their guarded reservation work. */
public class AiPriorityFactoryCutoffTest extends AITest {
    @DataProvider public Object[][] factories() { return new Object[][] {{"STAGE"}, {"CANDIDATE"}, {"WORKER"}}; }
    @Test(dataProvider = "factories", groups = {"UnitTest", "fast"})
    public void gameCutoffDoesNotWaitForAnOptionalFactoryAndDiscardsItsLateBinding(String kind) throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture(); owner.getAi().setFlatMonteCarloOverride(!kind.equals("CANDIDATE"));
        game.getPhaseHandler().devModeSet(!kind.equals("CANDIDATE") ? PhaseType.UPKEEP : PhaseType.END_OF_TURN, !kind.equals("CANDIDATE") ? p : other); game.getPhaseHandler().setPriority(p);
        if (kind.equals("CANDIDATE")) { addCardToZone("Orzhov Charm", p, ZoneType.Hand); }
        for (var player : game.getPlayers()) { fillLibrary(player, 20); }
        final var parents = new AtomicInteger(); game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { parents.incrementAndGet(); } }); game.setRecordAiDecisions(true);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var nativeCaller = Executors.newSingleThreadExecutor(); final var closer = Executors.newSingleThreadExecutor();
        try {
            final var selection = nativeCaller.submit(() -> {
                final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p,
                        game.getPhaseHandler().getPlayerTurn(), game.getPhaseHandler().getPhase());
                if (kind.equals("STAGE")) {
                    try (var factory = Mockito.mockStatic(AiPriorityStages.class, Mockito.CALLS_REAL_METHODS)) {
                        factory.when(() -> AiPriorityStages.begin(Mockito.any(), Mockito.eq(true))).thenAnswer(call -> {
                            entered.countDown(); Assert.assertTrue(release.await(20, TimeUnit.SECONDS)); return call.callRealMethod();
                        });
                        return owner.chooseSpellAbilityToPlayWithContext(request);
                    }
                }
                if (kind.equals("WORKER")) {
                    try (var factory = Mockito.mockStatic(AiPriorityWorkers.class, Mockito.CALLS_REAL_METHODS)) {
                        factory.when(() -> AiPriorityWorkers.begin(Mockito.any(), Mockito.eq(true))).thenAnswer(call -> {
                            entered.countDown(); Assert.assertTrue(release.await(20, TimeUnit.SECONDS)); return call.callRealMethod();
                        });
                        return owner.chooseSpellAbilityToPlayWithContext(request);
                    }
                }
                try (var factory = Mockito.mockStatic(AiPriorityCandidates.class, Mockito.CALLS_REAL_METHODS)) {
                    factory.when(() -> AiPriorityCandidates.begin(Mockito.any(), Mockito.eq(false))).thenAnswer(call -> {
                        entered.countDown(); Assert.assertTrue(release.await(20, TimeUnit.SECONDS)); return call.callRealMethod();
                    });
                    return owner.chooseSpellAbilityToPlayWithContext(request);
                }
            });
            Assert.assertTrue(entered.await(8, TimeUnit.SECONDS)); closer.submit(game::closeEventObservations).get(2, TimeUnit.SECONDS);
            Assert.assertEquals(release.getCount(), 1L, "Cutoff must finish before the optional factory is released");
            release.countDown(); Assert.assertNull(selection.get(8, TimeUnit.SECONDS)); Assert.assertEquals(parents.get(), 0);
            Assert.assertNull(game.getEventObservationFailure());
        } finally { release.countDown(); nativeCaller.shutdownNow(); closer.shutdownNow(); game.closeEventObservations(); owner.getAi().retireRecordedActions(); }
    }
    @Test(groups = {"UnitTest", "fast"})
    public void refusedStageScopeCannotResumeAfterTheThreadInterruptIsCleared() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p); game.setRecordAiDecisions(true);
        final var capture = AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game,
                game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), null);
        final var recorder = new AiPriorityDecisionRecorder(game, p.getId(), game.nextAiDecisionSequence(), capture, null, null);
        final java.util.List<java.util.Map<String, Object>> parents = new java.util.ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        try {
            Thread.currentThread().interrupt(); Assert.assertNull(recorder.beginStages(true)); Thread.interrupted();
            Assert.assertNull(recorder.beginStages(true), "A refused scope cannot become a late complete-empty history");
            recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED);
            final var projection = (java.util.Map<?, ?>) parents.get(0).get("stages"); Assert.assertEquals(projection.get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection.get("reason"), "INTERRUPTED");
        } finally { Thread.interrupted(); recorder.retire(); game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void candidateFactoryKeepsItsActualRefusalReasonAfterSmallerWorkClearsTheSharedHint() throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p); game.setRecordAiDecisions(true);
        final var capture = AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game,
                game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), null);
        final var recorder = new AiPriorityDecisionRecorder(game, p.getId(), game.nextAiDecisionSequence(), capture, null, null);
        final var state = owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); ((java.util.concurrent.atomic.AtomicLong) field.get(state)).set(1);
        final java.util.List<java.util.Map<String, Object>> parents = new java.util.ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        try {
            Assert.assertNull(recorder.beginCandidates()); Assert.assertTrue(capture.reserveWork(1));
            recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED);
            final var projection = (java.util.Map<?, ?>) parents.get(0).get("candidates"); Assert.assertEquals(projection.get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection.get("reason"), "BUDGET_EXHAUSTED");
        } finally { recorder.retire(); game.closeEventObservations(); }
    }

}
