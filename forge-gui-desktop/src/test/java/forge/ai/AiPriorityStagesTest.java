package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Typed stage storage on the actual shared capture/parent protocol; native source wiring is a later increment. */
public class AiPriorityStagesTest extends AITest {
    private record Fixture(Game game, Player p, PlayerControllerAi owner, AiPriorityCapture capture, SpellAbility ability) { }
    private Fixture fixture() { return fixture(null); }
    private Fixture fixture(AiInputCaptureConfig config) {
        final Game game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); if (config != null) { owner.configureInputCapture(config); } game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var ability = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(p);
        game.setRecordAiDecisions(true);
        final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN);
        return new Fixture(game, p, owner, AiPriorityCapture.begin(owner, request, null), ability);
    }
    private List<?> rows(Map<?, ?> value) { return (List<?>) value.get("value"); }
    private void close(Fixture f) { f.capture.retire(); f.game.closeEventObservations(); }
    private AtomicLong budget(Fixture f) throws Exception {
        final var state = f.owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); return (AtomicLong) field.get(state);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void typedFactsKeepActualOrderIndependentFlagsAndImmutableDetachedBodies() {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true); Assert.assertNotNull(stages);
        Assert.assertTrue(stages.branch(AiPriorityStages.Branch.REACTIVE_SEARCH)); Assert.assertTrue(stages.mustRespond(false));
        Assert.assertTrue(stages.searchMode(AiPriorityStages.SearchMode.END_STEP));
        Assert.assertTrue(stages.searchResult(FlatMonteCarloPicker.Result.keepHeuristic(null, "hold")));
        Assert.assertTrue(stages.targetApplication(false)); Assert.assertTrue(stages.finalRecheck(true));
        Assert.assertTrue(stages.fallback(AiPriorityStages.Fallback.RECHECK_REFUSED)); Assert.assertTrue(stages.ownStackVeto());
        final var snapshot = stages.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "COMPLETE");
        Assert.assertEquals(rows(snapshot).stream().map(row -> ((Map<?, ?>) row).get("point")).toList(),
                List.of("POLICY_BRANCH", "MUST_RESPOND", "SEARCH_MODE", "SEARCH_RESULT", "TARGET_APPLICATION", "FINAL_RECHECK", "FALLBACK", "OWN_STACK_VETO"));
        final var result = (Map<?, ?>) ((Map<?, ?>) rows(snapshot).get(3)).get("body");
        Assert.assertEquals(result, Map.of("hold", true, "decidedByRollouts", false, "reason", "hold"));
        Assert.assertFalse(stages.branch(AiPriorityStages.Branch.WAIT)); Assert.assertSame(stages.snapshot(), snapshot);
        Assert.expectThrows(UnsupportedOperationException.class, () -> rows(snapshot).clear());
        Assert.expectThrows(UnsupportedOperationException.class, () -> ((Map<?, ?>) rows(snapshot).get(0)).clear()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void incompleteWiringNeverClaimsCompleteEvenWhenItsCapturedPrefixIsSmall() {
        final Fixture f = fixture(); final var unwired = AiPriorityStages.begin(f.capture, false);
        Assert.assertEquals(unwired.snapshot().get("coverage"), "UNAVAILABLE");
        Assert.assertFalse(unwired.branch(AiPriorityStages.Branch.WAIT), "Even unavailable snapshots seal their capture");
        final var stages = AiPriorityStages.begin(f.capture, false);
        Assert.assertTrue(stages.branch(AiPriorityStages.Branch.WAIT)); final var snapshot = stages.snapshot();
        Assert.assertEquals(snapshot.get("coverage"), "PREFIX"); Assert.assertEquals(snapshot.get("reason"), "UNSUPPORTED");
        Assert.assertEquals(rows(snapshot).size(), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exactStageCapIsAnHonestPrefixWithoutPoisoningReturnedActionCapacity() {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true);
        for (int i = 0; i < AiPriorityStages.MAX_ROWS; i++) { Assert.assertTrue(stages.mustRespond(false)); }
        final int remaining = f.capture.remainingWork(); Assert.assertFalse(stages.ownStackVeto());
        final var projection = stages.snapshot(); Assert.assertEquals(projection.get("coverage"), "PREFIX");
        Assert.assertEquals(projection.get("reason"), "PREFIX_LIMIT"); Assert.assertEquals(rows(projection).size(), 32);
        Assert.assertEquals(f.capture.remainingWork(), remaining);
        final var returned = f.capture.returned(List.of(f.ability), f.p.getId() + ":100", f.p.getId());
        Assert.assertEquals(returned.projection().get("coverage"), "COMPLETE"); Assert.assertNotNull(returned.actions()); close(f);
    }

    @DataProvider public Object[][] reasons() {
        return new Object[][] {{"a".repeat(254) + "🧪", true}, {"a".repeat(255) + "🧪", false}, {"a\uD800", false}, {"\uDC00", false}};
    }
    @Test(dataProvider = "reasons", groups = {"UnitTest", "fast"})
    public void nativeReasonIsPreservedOrRefusedWithoutTruncatingOrSplittingUnicode(String reason, boolean valid) {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true);
        Assert.assertEquals(stages.searchResult(FlatMonteCarloPicker.Result.keepHeuristic(null, reason)), valid);
        final var snapshot = stages.snapshot(); Assert.assertEquals(snapshot.get("coverage"), valid ? "COMPLETE" : "PREFIX");
        if (valid) { Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) rows(snapshot).get(0)).get("body")).get("reason"), reason); }
        else { Assert.assertEquals(snapshot.get("reason"), "PREFIX_LIMIT"); Assert.assertTrue(rows(snapshot).isEmpty()); }
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void rejectedLargeReservationRetainsSmallerWorkAndItsAlreadyObservedPrefix() {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true);
        Assert.assertTrue(stages.searchResult(FlatMonteCarloPicker.Result.keepHeuristic(null, "x".repeat(256))));
        Assert.assertFalse(stages.searchResult(FlatMonteCarloPicker.Result.keepHeuristic(null, "y".repeat(256))));
        final var snapshot = stages.snapshot(); Assert.assertEquals(snapshot.get("reason"), "QUESTION_LIMIT"); Assert.assertEquals(rows(snapshot).size(), 1);
        Assert.assertTrue(f.capture.remainingWork() > 0);
        final var returned = f.capture.returned(List.of(f.ability), f.p.getId() + ":101", f.p.getId());
        Assert.assertEquals(returned.projection().get("coverage"), "COMPLETE"); Assert.assertNotNull(returned.actions()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sharedBudgetFailureDoesNotRefundWorkOrEraseCapturedFacts() throws Exception {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true); budget(f).set(7);
        Assert.assertTrue(stages.mustRespond(true)); Assert.assertFalse(stages.branch(AiPriorityStages.Branch.HEURISTIC));
        final var snapshot = stages.snapshot(); Assert.assertEquals(snapshot.get("reason"), "BUDGET_EXHAUSTED"); Assert.assertEquals(rows(snapshot).size(), 1);
        Assert.assertEquals(budget(f).get(), 1L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignThreadCannotAppendOrSealTheCoordinatorAndRetirementStopsFurtherFacts() throws Exception {
        final Fixture f = fixture(); final var stages = AiPriorityStages.begin(f.capture, true); final var executor = Executors.newSingleThreadExecutor();
        final long before = f.owner.inputContextState().remainingWork();
        try {
            Assert.assertFalse(executor.submit(() -> stages.branch(AiPriorityStages.Branch.WAIT)).get(5, TimeUnit.SECONDS));
            Assert.assertEquals(executor.submit(stages::snapshot).get(5, TimeUnit.SECONDS).get("reason"), "UNSUPPORTED");
            Assert.assertEquals(f.owner.inputContextState().remainingWork(), before); Assert.assertTrue(stages.mustRespond(true));
            f.capture.retire(); Assert.assertFalse(stages.ownStackVeto()); Assert.assertEquals(stages.snapshot().get("reason"), "CLOSED");
        } finally { executor.shutdownNow(); close(f); }
    }

    @DataProvider public Object[][] parentStatuses() { return new Object[][] {{"COMPLETED"}, {"NONNULL"}, {"ERROR"}, {"AI_TIMEOUT"}}; }
    @Test(dataProvider = "parentStatuses", groups = {"UnitTest", "fast"})
    public void actualParentFreezesPartialStagesAndRetainsNativeStatusAndCauseRules(String kind) {
        final Fixture f = fixture(); final List<Map<String, Object>> parents = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent parent) { parents.add(parent.data()); } });
        final var recorder = new AiPriorityDecisionRecorder(f.game, f.p.getId(), f.game.nextAiDecisionSequence(), f.capture, null, null);
        final var stages = recorder.beginStages(false); Assert.assertNotNull(stages); Assert.assertSame(recorder.beginStages(true), stages);
        Assert.assertTrue(stages.branch(AiPriorityStages.Branch.WAIT)); recorder.finalCause(AiPriorityStages.Cause.WAIT_FOR_MAIN);
        recorder.publish(kind.equals("NONNULL") ? List.of(f.ability) : null, kind.equals("NONNULL") ? AiPriorityDecisionRecorder.Status.COMPLETED : AiPriorityDecisionRecorder.Status.valueOf(kind));
        Assert.assertEquals(parents.size(), 1); final var parent = parents.get(0);
        Assert.assertEquals(parent.get("passCause"), kind.equals("COMPLETED") ? "WAIT_FOR_MAIN" : kind.equals("AI_TIMEOUT") ? "AI_TIMEOUT" : null);
        final var projection = (Map<?, ?>) parent.get("stages"); Assert.assertEquals(projection.get("coverage"), "PREFIX");
        Assert.assertEquals(projection.get("reason"), "UNSUPPORTED"); Assert.assertEquals(rows(projection).size(), 1);
        Assert.assertFalse(stages.branch(AiPriorityStages.Branch.HEURISTIC)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sampledParentCopiesKnownNativeCauseWithoutAllocatingOrTraversingOptionalStageData() {
        final Fixture f = fixture(AiInputCaptureConfig.hashFour(7)); AiPriorityCapture sample = f.capture;
        for (int i = 0; i < 16 && !sample.admission().get("status").equals("SAMPLED_OUT"); i++) {
            sample.retire();
            sample = AiPriorityCapture.begin(f.owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY,
                    f.game, f.game.getPhaseHandler(), f.p, f.game.getPhaseHandler().getPlayerTurn(), PhaseType.END_OF_TURN), null);
        }
        Assert.assertEquals(sample.admission().get("status"), "SAMPLED_OUT");
        final long before = f.owner.inputContextState().remainingWork(); final List<Map<String, Object>> parents = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent parent) { parents.add(parent.data()); } });
        final var recorder = new AiPriorityDecisionRecorder(f.game, f.p.getId(), f.game.nextAiDecisionSequence(), sample, null, null);
        Assert.assertNull(recorder.beginStages(true)); recorder.finalCause(AiPriorityStages.Cause.WAIT_FOR_MAIN);
        recorder.publish(null, AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(parents.size(), 1); Assert.assertEquals(parents.get(0).get("passCause"), "WAIT_FOR_MAIN");
        Assert.assertEquals(((Map<?, ?>) parents.get(0).get("stages")).get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), before); close(f);
    }
}
