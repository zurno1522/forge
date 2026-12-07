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

import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Inactive reservation/sink/pool unit; native evaluator integration is a separate increment. */
public class AiPriorityWorkersTest extends AITest {
    private record Fixture(Game game, Player p, PlayerControllerAi owner, AiPriorityCapture capture, SpellAbility ability) { }
    private Fixture fixture() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var sa = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(p); game.setRecordAiDecisions(true);
        return new Fixture(game, p, owner, AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY,
                game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), null), sa);
    }
    private void budget(Fixture f, long value) throws Exception {
        final var state = f.owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); ((AtomicLong) field.get(state)).set(value);
    }
    private void close(Fixture f, AiPriorityWorkers pool) { pool.close(); f.capture.retire(); f.game.closeEventObservations(); }
    private List<?> receipts(Map<?, ?> snapshot) { return (List<?>) snapshot.get("value"); }
    private AiPriorityWorkers.Drain returned(AiPriorityWorkers pool, AiPriorityWorkers.Bank bank) {
        return pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void prechargedWorkerRowsPreserveNativeLongIdsAndAnUnfinishedSlotCannotClaimCompleteEvidence() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); bank.sink.enterWorker();
        final var ability = Mockito.spy(f.ability); final var host = Mockito.mock(forge.game.card.Card.class);
        Mockito.doReturn(Long.MAX_VALUE - 1).when(ability).getId(); Mockito.doReturn(host).when(ability).getHostCard(); Mockito.when(host.getId()).thenReturn(Long.MAX_VALUE - 2);
        Assert.assertTrue(bank.sink.beginAssessment(ability).finish(AiPlayDecision.WillPlay)); Assert.assertNotNull(bank.sink.beginAssessment(ability)); bank.sink.returned();
        final var drain = returned(pool, bank); Assert.assertEquals(drain.rows().get(0).abilityId(), Long.valueOf(Long.MAX_VALUE - 1));
        Assert.assertEquals(drain.rows().get(0).sourceId(), Long.valueOf(Long.MAX_VALUE - 2)); Assert.assertFalse(drain.scalarComplete());
        Assert.assertEquals(drain.scalarReason(), "UNBOUND_REFERENCE"); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignCallsCannotScheduleOrFinishOrSealAnOwnedPoolOrChangeItsWorkerOutcome() throws Exception {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(false); bank.sink.enterWorker();
        final var executor = Executors.newSingleThreadExecutor(); final long before = f.owner.inputContextState().remainingWork();
        try {
            Assert.assertNull(executor.submit(() -> pool.bank(false)).get(5, TimeUnit.SECONDS));
            Assert.assertNull(executor.submit(() -> returned(pool, bank)).get(5, TimeUnit.SECONDS));
            Assert.assertEquals(executor.submit(pool::snapshot).get(5, TimeUnit.SECONDS).get("reason"), "UNSUPPORTED");
            Assert.assertFalse(executor.submit(bank.sink::enterWorker).get(5, TimeUnit.SECONDS)); executor.submit(bank.sink::returned).get(5, TimeUnit.SECONDS);
            Assert.assertEquals(f.owner.inputContextState().remainingWork(), before); Assert.assertEquals(returned(pool, bank).workerOutcome(), AiPriorityWorkers.WorkerOutcome.UNKNOWN);
            Assert.assertEquals(pool.snapshot().get("coverage"), "COMPLETE");
        } finally { executor.shutdownNow(); close(f, pool); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void emptyAuditedProcedureHistoryStillNeedsSnapshotWork() throws Exception {
        final var f = fixture(); final var empty = AiPriorityWorkers.begin(f.capture, true); budget(f, 0);
        Assert.assertEquals(empty.snapshot().get("reason"), "BUDGET_EXHAUSTED"); Assert.assertNull(empty.bank(false)); close(f, empty);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void controlFailureStopsNewBanksAndMissingGetCannotEraseItsOriginalFailureReason() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); bank.sink.enterWorker();
        final var failure = new IllegalStateException("coordinator control observation"); pool.failed(failure); final var spy = Mockito.spy(f.ability);
        Assert.assertNull(bank.sink.beginAssessment(spy)); Mockito.verifyNoInteractions(spy); Assert.assertNull(pool.bank(false));
        pool.finish(bank, null, false, null, null, null, null); Assert.assertEquals(pool.snapshot().get("reason"), "CAPTURE_FAILED"); Assert.assertSame(f.game.getEventObservationFailure(), failure); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void procedureOnlyBankReservesControlButNoUnwiredScalarSlotsOrOptionalGetters() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final long before = f.owner.inputContextState().remainingWork();
        final var bank = pool.bank(false); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before - 32); Assert.assertEquals(pool.reservedScalars(), 0);
        final var ability = Mockito.spy(f.ability); Assert.assertTrue(bank.sink.enterWorker()); Assert.assertNull(bank.sink.beginAssessment(ability)); Mockito.verifyNoInteractions(ability);
        bank.sink.returned(); final var drain = returned(pool, bank); Assert.assertEquals(drain.workerOutcome(), AiPriorityWorkers.WorkerOutcome.RETURNED);
        Assert.assertEquals(drain.scalarReason(), "UNSUPPORTED"); Assert.assertFalse(drain.scalarComplete());
        final var snapshot = pool.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "COMPLETE"); Assert.assertEquals(receipts(snapshot).size(), 1); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void scalarReservationUsesOneSharedPermitWithoutRefundOrRecyclingUnusedSlots() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final long before = f.owner.inputContextState().remainingWork();
        final var first = pool.bank(true); Assert.assertEquals(pool.reservedScalars(), 16); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before - 32 - 192);
        first.sink.enterWorker(); Assert.assertTrue(first.sink.beginAssessment(f.ability).finish(AiPlayDecision.CantPlayAi)); first.sink.returned();
        Assert.assertEquals(returned(pool, first).rows().size(), 1); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before - 224);
        final var second = pool.bank(true); Assert.assertEquals(pool.reservedScalars(), 16); second.sink.enterWorker();
        final var spy = Mockito.spy(f.ability); Assert.assertNull(second.sink.beginAssessment(spy)); Mockito.verifyNoInteractions(spy); second.sink.returned();
        Assert.assertEquals(returned(pool, second).scalarReason(), "PREFIX_LIMIT");
        Assert.assertEquals(f.owner.inputContextState().nextAdmission().get("ordinal"), 2L, "Banks cannot start admission tickets"); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void smallerAtomicReservationCapturesOnlyItsPrechargedPrefixAndNeverReadsTheNextIdentity() throws Exception {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); budget(f, 80); final var bank = pool.bank(true);
        Assert.assertEquals(pool.reservedScalars(), 4); Assert.assertEquals(f.owner.inputContextState().remainingWork(), 0L); bank.sink.enterWorker(); final var spy = Mockito.spy(f.ability);
        for (int i = 0; i < 4; i++) { Assert.assertTrue(bank.sink.beginAssessment(spy).finish(AiPlayDecision.WillPlay)); }
        Assert.assertNull(bank.sink.beginAssessment(spy)); Mockito.verify(spy, Mockito.times(4)).getId(); Mockito.verify(spy, Mockito.times(4)).getHostCard(); bank.sink.returned();
        final var drain = returned(pool, bank); Assert.assertEquals(drain.rows().size(), 4); Assert.assertEquals(drain.scalarReason(), "BUDGET_EXHAUSTED"); Assert.assertFalse(drain.scalarComplete());
        Assert.assertNull(pool.bank(false)); Assert.assertEquals(pool.snapshot().get("reason"), "BUDGET_EXHAUSTED"); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void workerScalarIdentityAndCheckStateAreDetachedBeforeMutationAndBecomeImmutableOnceCommitted() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); bank.sink.enterWorker();
        final long original = f.ability.getHostCard().getId(); final var slot = bank.sink.beginAssessment(f.ability);
        f.ability.setHostCard(addCardToZone("Shock", f.p, ZoneType.Hand)); slot.canPlay(AiPriorityCandidates.Check.PASS); slot.canPay(AiPriorityCandidates.Check.FAIL);
        Assert.assertTrue(slot.finish(AiPlayDecision.CantAfford)); slot.canPay(AiPriorityCandidates.Check.PASS); Assert.assertFalse(slot.finish(AiPlayDecision.WillPlay)); bank.sink.returned();
        final var drain = returned(pool, bank); final var row = drain.rows().get(0); Assert.assertEquals(row.sourceId(), Long.valueOf(original));
        Assert.assertEquals(row.opinion(), AiPlayDecision.CantAfford); Assert.assertEquals(row.canPlay(), AiPriorityCandidates.Check.PASS); Assert.assertEquals(row.canTarget(), AiPriorityCandidates.Check.UNKNOWN);
        Assert.assertEquals(row.canPay(), AiPriorityCandidates.Check.FAIL); Assert.assertTrue(drain.scalarComplete()); Assert.expectThrows(UnsupportedOperationException.class, () -> drain.rows().clear()); close(f, pool);
    }

    @DataProvider public Object[][] terminals() { return new Object[][] {
            {"RETURNED", "RETURNED"}, {"RETURNED", "EXPIRED"}, {"ERROR", "THREW"}, {"TIMED_OUT", "UNKNOWN"}, {"INTERRUPTED", "UNKNOWN"}}; }
    @Test(dataProvider = "terminals", groups = {"UnitTest", "fast"})
    public void independentProcedureFactsDoNotInferWorkerDeathFromGetOrCancellation(String get, String outcome) {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(false); bank.sink.enterWorker();
        switch (outcome) { case "RETURNED" -> bank.sink.returned(); case "EXPIRED" -> bank.sink.expired(); case "THREW" -> bank.sink.threw(); default -> { } }
        final boolean cancelled = !get.equals("RETURNED"); final Boolean joined = cancelled ? get.equals("INTERRUPTED") : null;
        final var drained = pool.finish(bank, AiPriorityWorkers.GetOutcome.valueOf(get), cancelled, joined, cancelled ? true : null, cancelled ? true : null, cancelled ? true : null);
        Assert.assertEquals(drained.workerOutcome().name(), outcome); final var row = (Map<?, ?>) receipts(pool.snapshot()).get(0);
        Assert.assertEquals(row.get("getOutcome"), get); Assert.assertEquals(row.get("workerOutcome"), outcome); Assert.assertEquals(row.get("cancelRequested"), cancelled);
        Assert.assertEquals(row.get("joinInterrupted"), joined); Assert.assertEquals(row.get("aliveAtCheck"), cancelled ? true : null);
        Assert.assertNull(f.game.getEventObservationFailure()); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void procedureCapStopsBeforeBankNineAndFreezesTheOriginalOrdinalOrder() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true);
        for (int i = 0; i < 8; i++) { returned(pool, pool.bank(false)); }
        final long before = f.owner.inputContextState().remainingWork(); Assert.assertNull(pool.bank(false)); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before);
        final var snapshot = pool.snapshot(); Assert.assertEquals(snapshot.get("reason"), "PREFIX_LIMIT"); Assert.assertEquals(receipts(snapshot).size(), 8);
        for (int i = 0; i < 8; i++) { Assert.assertEquals(((Map<?, ?>) receipts(snapshot).get(i)).get("ordinal"), i + 1); }
        Assert.assertSame(pool.snapshot(), snapshot); Assert.expectThrows(UnsupportedOperationException.class, () -> receipts(snapshot).clear()); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void banksCannotBeDrainedByAnotherPoolOrTwiceAndMissingGetCannotBecomeAnErrorReceipt() {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var other = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(false);
        Assert.assertNull(returned(other, bank)); Assert.assertNotNull(pool.finish(bank, null, false, null, null, null, null)); Assert.assertNull(returned(pool, bank));
        final var snapshot = pool.snapshot(); Assert.assertEquals(snapshot.get("reason"), "UNBOUND_REFERENCE"); Assert.assertTrue(receipts(snapshot).isEmpty()); other.close(); close(f, pool);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void cutoffReturnsWhileAnOptionalGetterIsBlockedAndLateFailureCannotCommitOrReportHealth() throws Exception {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final Object nativeResult = new Object();
        Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); throw new IllegalStateException("late optional getter"); }).when(spy).getId();
        final var task = new FutureTask<>(() -> { bank.sink.enterWorker(); Assert.assertNull(bank.sink.beginAssessment(spy)); bank.sink.returned(); return nativeResult; });
        final var executor = Executors.newFixedThreadPool(2);
        try {
            executor.submit(task); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); executor.submit(pool::close).get(5, TimeUnit.SECONDS);
            Assert.assertEquals(pool.snapshot().get("reason"), "CLOSED"); release.countDown(); Assert.assertSame(task.get(5, TimeUnit.SECONDS), nativeResult);
            Assert.assertNull(returned(pool, bank)); Assert.assertNull(f.game.getEventObservationFailure()); Mockito.verify(spy, Mockito.never()).getHostCard();
        } finally { release.countDown(); executor.shutdownNow(); close(f, pool); }
    }

    @DataProvider public Object[][] optionalFailures() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "optionalFailures", groups = {"UnitTest", "fast"})
    public void optionalRuntimeOrExpiryIsFlaggedWithoutChangingTheRealFutureResultOrNativeOutcome(boolean expiry) throws Exception {
        final var f = fixture(); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability);
        final RuntimeException failure;
        if (expiry) {
            final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
            try { failure = Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(token); }
        } else { failure = new IllegalStateException("optional worker getter"); }
        Mockito.doThrow(failure).when(spy).getHostCard(); final Object nativeResult = new Object();
        final var future = new FutureTask<>(() -> { bank.sink.enterWorker(); Assert.assertNull(bank.sink.beginAssessment(spy)); bank.sink.returned(); return nativeResult; });
        final var executor = Executors.newSingleThreadExecutor();
        try { executor.submit(future); Assert.assertSame(future.get(5, TimeUnit.SECONDS), nativeResult); }
        finally { executor.shutdownNow(); }
        Assert.assertNull(f.game.getEventObservationFailure(), "Worker cannot reach Game health"); final var drain = returned(pool, bank);
        Assert.assertEquals(drain.workerOutcome(), AiPriorityWorkers.WorkerOutcome.RETURNED); Assert.assertTrue(drain.observationFailed()); Assert.assertEquals(drain.scalarReason(), "CAPTURE_FAILED");
        Assert.assertNotNull(f.game.getEventObservationFailure()); Assert.assertNotSame(f.game.getEventObservationFailure(), failure);
        assertDetached(bank.sink, Collections.newSetFromMap(new IdentityHashMap<>())); Assert.assertNull(returned(pool, bank)); close(f, pool);
    }

    /** Walk the actual retained sink graph, including a drained failure, rather than just checking field names. */
    private void assertDetached(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value) || value instanceof Number || value instanceof String || value instanceof Boolean
                || value instanceof Enum<?> || value instanceof AtomicInteger || value instanceof AtomicLong) { return; }
        if (value instanceof forge.game.ObservationPermission) {
            for (var field : value.getClass().getDeclaredFields()) { if (!Modifier.isStatic(field.getModifiers())) { Assert.assertTrue(field.getType().isPrimitive()); } }
            return;
        }
        if (value.getClass().isArray()) { Assert.assertTrue(value.getClass().componentType().isPrimitive()); return; }
        if (value instanceof Iterable<?> values) { for (Object item : values) { assertDetached(item, seen); } return; }
        Assert.assertTrue(value.getClass().getName().startsWith("forge.ai.AiPriorityWorkers$"), "Forbidden worker retention: " + value.getClass().getName());
        for (var field : value.getClass().getDeclaredFields()) { if (!Modifier.isStatic(field.getModifiers())) { field.setAccessible(true); assertDetached(field.get(value), seen); } }
    }
}
