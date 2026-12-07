package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Inactive bridge: real reserved banks, detached worker records and coordinator snapshots. */
public class AiPriorityWorkerBridgeTest extends AITest {
    private record Fixture(Game game, PlayerControllerAi owner, AiPriorityCapture capture, AiPriorityCandidates candidates,
                           AiPriorityWorkers workers, SpellAbility ability, AiPriorityObservationAccounting accounting) { }
    private Fixture fixture() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var sa = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(p); game.setRecordAiDecisions(true);
        final var accounting = new AiPriorityObservationAccounting();
        final var capture = AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), accounting.enter());
        return new Fixture(game, owner, capture, AiPriorityCandidates.begin(capture, false), AiPriorityWorkers.begin(capture, true), sa, accounting);
    }
    private void budget(Fixture f, long value) throws Exception { final var state = f.owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); ((AtomicLong) field.get(state)).set(value); }
    private boolean record(Fixture f, AiPriorityCandidates.Point point) { return f.candidates.record(f.ability, point, null, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN); }
    private List<?> rows(Map<?, ?> projection) { return (List<?>) projection.get("value"); }
    private void finish(Fixture f, AiPriorityWorkers.Bank bank) { Assert.assertNotNull(f.workers.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null)); }
    private void worker(AiPriorityWorkers.Bank bank, SpellAbility ability, int count, boolean probeNext) throws Exception {
        final var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> {
                Assert.assertTrue(bank.sink.enterWorker());
                for (int i = 0; i < count; i++) {
                    final var assessment = bank.sink.beginHeuristic(ability); Assert.assertNotNull(assessment);
                    if (i != 0) { assessment.canPlay(AiPriorityCandidates.Check.PASS); assessment.canPay(AiPriorityCandidates.Check.FAIL); }
                    Assert.assertTrue(assessment.finish(i == 0 ? null : AiPlayDecision.CantAfford));
                }
                if (probeNext) { Assert.assertNull(bank.sink.beginHeuristic(ability)); }
                bank.sink.returned();
            }).get(5, TimeUnit.SECONDS);
        } finally { executor.shutdownNow(); }
    }
    private void close(Fixture f) { f.workers.close(); f.capture.retire(); f.game.closeEventObservations(); f.accounting.close(); }

    @Test(groups = {"UnitTest", "fast"})
    public void prepaidRowsMergeInSourceOrderWithoutNativeIdentityReadExtraWorkOrRecyclingCapacity() throws Exception {
        final var f = fixture(); Assert.assertTrue(record(f, AiPriorityCandidates.Point.PRE_FILTER)); final long before = f.owner.inputContextState().remainingWork();
        final var bank = f.workers.bank(f.candidates); Assert.assertNotNull(bank); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before - 224);
        final var spy = Mockito.spy(f.ability); worker(bank, spy, 2, false); finish(f, bank); Mockito.clearInvocations(spy);
        final long mergeBudget = f.owner.inputContextState().remainingWork(); Assert.assertTrue(f.candidates.mergeWorker(bank)); Mockito.verifyNoInteractions(spy);
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), mergeBudget); Assert.assertEquals(f.workers.reservedScalars(), 16);
        Assert.assertEquals(f.candidates.workerCapacity(), 64 - 1 - 16, "Unused prepaid row capacity is not recycled");
        Assert.assertTrue(record(f, AiPriorityCandidates.Point.FINAL_RECHECK)); final var snapshot = f.candidates.snapshot(); final var data = rows(snapshot); Assert.assertEquals(data.size(), 4);
        Assert.assertEquals(((Map<?, ?>) data.get(0)).get("point"), "PRE_FILTER"); Assert.assertEquals(((Map<?, ?>) data.get(3)).get("point"), "FINAL_RECHECK");
        for (int i = 0; i < 4; i++) { Assert.assertEquals(((Map<?, ?>) data.get(i)).get("ordinal"), i + 1); }
        Assert.assertEquals(((Map<?, ?>) data.get(1)).get("checks"), Map.of("canPlay", "NOT_REACHED", "canTarget", "NOT_REACHED", "canPay", "NOT_REACHED"));
        Assert.assertEquals(((Map<?, ?>) data.get(2)).get("checks"), Map.of("canPlay", "PASS", "canTarget", "NOT_REACHED", "canPay", "FAIL"));
        Assert.assertEquals(((Map<?, ?>) data.get(2)).get("opinion"), "CantAfford"); Assert.assertEquals(snapshot.get("reason"), "UNSUPPORTED");
        Assert.expectThrows(UnsupportedOperationException.class, () -> ((Map<?, ?>) data.get(1)).clear()); Assert.assertFalse(f.candidates.mergeWorker(bank)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void zeroRemainingWorkStillPermitsPrepaidMergeAndFinalSnapshotReportsItsOwnBudgetRefusal() throws Exception {
        final var f = fixture(); budget(f, 80); final var bank = f.workers.bank(f.candidates); Assert.assertEquals(bank.capacity(), 4);
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), 0L); worker(bank, f.ability, 2, false); finish(f, bank);
        Assert.assertTrue(f.candidates.mergeWorker(bank)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), 0L);
        final var snapshot = f.candidates.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "PREFIX"); Assert.assertEquals(snapshot.get("reason"), "BUDGET_EXHAUSTED"); Assert.assertEquals(rows(snapshot).size(), 2); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void missingScalarPrefixStopsLaterCoordinatorReadsAndKeepsTheOriginalCommittedRows() throws Exception {
        final var f = fixture(); final var bank = f.workers.bank(f.candidates); final var spy = Mockito.spy(f.ability); worker(bank, spy, 16, true); finish(f, bank);
        Mockito.verify(spy, Mockito.times(16)).getId(); Assert.assertTrue(f.candidates.mergeWorker(bank)); Mockito.clearInvocations(spy);
        Assert.assertFalse(f.candidates.record(spy, AiPriorityCandidates.Point.SEARCH_OFFERED, null, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN)); Mockito.verifyNoInteractions(spy);
        final var snapshot = f.candidates.snapshot(); Assert.assertEquals(snapshot.get("reason"), "PREFIX_LIMIT"); Assert.assertEquals(rows(snapshot).size(), 16); Assert.assertSame(f.candidates.snapshot(), snapshot); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void anUnfinishedBankCannotLookEmptyOrAllowAnOutOfOrderCoordinatorPoint() {
        final var f = fixture(); final var bank = f.workers.bank(f.candidates); Assert.assertNotNull(bank.reservation); Assert.assertFalse(f.candidates.mergeWorker(bank));
        final var spy = Mockito.spy(f.ability); Assert.assertFalse(f.candidates.record(spy, AiPriorityCandidates.Point.FINAL_RECHECK, null, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN)); Mockito.verifyNoInteractions(spy);
        final var snapshot = f.candidates.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "PREFIX"); Assert.assertEquals(snapshot.get("reason"), "UNBOUND_REFERENCE"); Assert.assertTrue(rows(snapshot).isEmpty()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignScopeCannotReserveOrMergeAnotherQuestionsPaidCapacity() throws Exception {
        final var f = fixture(); final var foreign = fixture(); final long before = f.owner.inputContextState().remainingWork();
        try {
            Assert.assertNull(f.workers.bank(foreign.candidates)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before);
            final var bank = f.workers.bank(f.candidates); Assert.assertFalse(foreign.candidates.reserveWorker(bank)); worker(bank, f.ability, 1, false); finish(f, bank);
            Assert.assertFalse(foreign.candidates.mergeWorker(bank)); Assert.assertTrue(f.candidates.mergeWorker(bank)); Assert.assertFalse(f.candidates.mergeWorker(bank));
            Assert.assertEquals(rows(f.candidates.snapshot()).size(), 1); Assert.assertEquals(foreign.candidates.snapshot().get("coverage"), "UNAVAILABLE");
        } finally { close(foreign); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedBankReservationStopsTheCandidatePrefixBeforeAnyLaterPointWithoutConsumingWork() throws Exception {
        final var f = fixture(); budget(f, 20); final var spy = Mockito.spy(f.ability); Assert.assertNull(f.workers.bank(f.candidates));
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), 20L); Assert.assertFalse(f.candidates.record(spy, AiPriorityCandidates.Point.FINAL_RECHECK, null, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN)); Mockito.verifyNoInteractions(spy);
        Assert.assertEquals(f.candidates.snapshot().get("reason"), "BUDGET_EXHAUSTED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unfinishedCoordinatorAssessmentCannotBeOvertakenByAWorkerBank() {
        final var f = fixture(); Assert.assertNotNull(f.candidates.beginAssessment(f.ability, AiPriorityCandidates.Point.COUNTER_EXTRA));
        final var bank = f.workers.bank(f.candidates); Assert.assertNotNull(bank); Assert.assertNull(bank.reservation); Assert.assertEquals(bank.capacity(), 0);
        Assert.assertEquals(f.candidates.snapshot().get("reason"), "UNBOUND_REFERENCE"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sealingAnUnfinishedBankCannotLookEmptyOrAcceptItsLaterMerge() throws Exception {
        final var f = fixture(); final var bank = f.workers.bank(f.candidates); worker(bank, f.ability, 1, false); finish(f, bank);
        final var frozen = f.candidates.snapshot(); Assert.assertEquals(frozen.get("reason"), "UNBOUND_REFERENCE"); Assert.assertFalse(f.candidates.mergeWorker(bank));
        Assert.assertEquals(frozen.get("coverage"), "PREFIX"); Assert.assertTrue(rows(frozen).isEmpty()); Assert.assertSame(f.candidates.snapshot(), frozen); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualEpochRevocationBeforeFirstSnapshotRefusesMergeEvenAfterAuthorityRestoration() throws Exception {
        final var f = fixture(); final var bank = f.workers.bank(f.candidates); worker(bank, f.ability, 1, false); finish(f, bank);
        f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); Assert.assertFalse(f.candidates.mergeWorker(bank));
        final var snapshot = f.candidates.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "UNAVAILABLE"); Assert.assertEquals(snapshot.get("reason"), "CLOSED");
        Assert.assertFalse(f.candidates.mergeWorker(bank)); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void workerFailureRetainsItsEarlierRowAndReportsHealthOnceAcrossDrainAndMerge() throws Exception {
        final var f = fixture(); final var bank = f.workers.bank(f.candidates); final var spy = Mockito.spy(f.ability);
        Mockito.doThrow(new IllegalStateException("optional identity")).when(spy).getId(); final var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> { Assert.assertTrue(bank.sink.enterWorker()); Assert.assertTrue(bank.sink.beginHeuristic(f.ability).finish(AiPlayDecision.CantPlayAi));
                Assert.assertNull(bank.sink.beginHeuristic(spy)); bank.sink.returned(); }).get(5, TimeUnit.SECONDS);
            Assert.assertNull(f.game.getEventObservationFailure(), "Worker has no coordinator health access"); finish(f, bank); Assert.assertNotNull(f.game.getEventObservationFailure());
            Assert.assertEquals(f.accounting.snapshot().counts().get("observationFailures"), 1L); Assert.assertTrue(f.candidates.mergeWorker(bank));
            Assert.assertEquals(f.accounting.snapshot().counts().get("observationFailures"), 1L, "Merge must not report the same fixed worker failure again");
            final var snapshot = f.candidates.snapshot(); Assert.assertEquals(snapshot.get("reason"), "CAPTURE_FAILED"); Assert.assertEquals(rows(snapshot).size(), 1);
            Assert.assertEquals(((Map<?, ?>) rows(snapshot).get(0)).get("opinion"), "CantPlayAi");
        } finally { executor.shutdownNow(); close(f); }
    }
}
