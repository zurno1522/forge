package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.DataProvider;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Actual bounded capture, explicit native facts and guarded list/identity collaborators. */
public class AiPriorityCandidatesTest extends AITest {
    private record Fixture(Game game, Player player, PlayerControllerAi owner, AiPriorityCapture capture, SpellAbility ability) { }
    private Fixture fixture() {
        final Game game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var sa = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(p); game.setRecordAiDecisions(true);
        return new Fixture(game, p, owner, AiPriorityCapture.begin(owner, new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY,
                game, game.getPhaseHandler(), p, other, PhaseType.END_OF_TURN), null), sa);
    }
    private List<?> rows(Map<?, ?> value) { return (List<?>) value.get("value"); }
    private void close(Fixture f) { f.capture.retire(); f.game.closeEventObservations(); }
    private boolean record(AiPriorityCandidates facts, SpellAbility sa) {
        return facts.record(sa, AiPriorityCandidates.Point.HEURISTIC, AiPlayDecision.CantPlayAi,
                AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.NOT_REACHED, AiPriorityCandidates.Check.FAIL);
    }
    private void budget(Fixture f, long remaining) throws Exception {
        final var state = f.owner.inputContextState(); final var field = state.getClass().getDeclaredField("remaining"); field.setAccessible(true); ((AtomicLong) field.get(state)).set(remaining);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void singleUseSlotBindsIdentityBeforeNativeMutationAndCannotBeBorrowedByAnotherParent() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false);
        final var other = AiPriorityCandidates.begin(f.capture, false); final var ability = Mockito.spy(f.ability);
        final long originalHost = ability.getHostCard().getId();
        final var assessment = facts.beginAssessment(ability, AiPriorityCandidates.Point.COUNTER_EXTRA);
        ability.setHostCard(addCardToZone("Shock", f.player, ZoneType.Hand)); Mockito.clearInvocations(ability);
        Assert.assertFalse(other.finish(assessment, null, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.FAIL));
        Assert.assertTrue(facts.finish(assessment, null, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.FAIL));
        Assert.assertFalse(facts.finish(assessment, null, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.PASS, AiPriorityCandidates.Check.FAIL));
        Mockito.verifyNoInteractions(ability); final var row = (Map<?, ?>) rows(facts.snapshot()).get(0);
        Assert.assertEquals(row.get("sourceId"), originalHost); Assert.assertEquals(row.get("ordinal"), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void uncompletedSlotCannotBecomeACompleteEmptyProjectionOrResumeAfterSealing() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, true);
        final var assessment = facts.beginAssessment(f.ability, AiPriorityCandidates.Point.FINAL_RECHECK);
        final var snapshot = facts.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "PREFIX");
        Assert.assertEquals(snapshot.get("reason"), "UNBOUND_REFERENCE"); Assert.assertTrue(rows(snapshot).isEmpty());
        Assert.assertFalse(facts.finish(assessment, AiPlayDecision.WillPlay, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void anAlreadyReservedScalarSlotCanCommitAfterALaterBudgetRefusalWithoutMoreReadsOrWork() throws Exception {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false);
        final var assessment = facts.beginAssessment(f.ability, AiPriorityCandidates.Point.FINAL_RECHECK); budget(f, 1);
        Assert.assertNull(facts.beginAssessment(f.ability, AiPriorityCandidates.Point.COUNTER_EXTRA));
        Assert.assertTrue(facts.finish(assessment, AiPlayDecision.CantPlayAi, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN));
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), 1L);
        final var snapshot = facts.snapshot(); Assert.assertEquals(snapshot.get("reason"), "BUDGET_EXHAUSTED"); Assert.assertEquals(rows(snapshot).size(), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void repeatedNativeIdentityKeepsSeparateOrderedDetachedAssessmentsAndExactCheckFacts() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false);
        Assert.assertTrue(record(facts, f.ability)); Assert.assertTrue(record(facts, f.ability));
        final var projection = facts.snapshot(); Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "UNSUPPORTED");
        final var first = (Map<?, ?>) rows(projection).get(0); final var second = (Map<?, ?>) rows(projection).get(1);
        Assert.assertEquals(first.get("abilityId"), f.ability.getId()); Assert.assertEquals(first.get("sourceId"), f.ability.getHostCard().getId());
        Assert.assertEquals(first.get("ordinal"), 1); Assert.assertEquals(second.get("ordinal"), 2);
        Assert.assertEquals(first.get("opinion"), "CantPlayAi");
        Assert.assertEquals(first.get("checks"), Map.of("canPlay", "UNKNOWN", "canTarget", "NOT_REACHED", "canPay", "FAIL"));
        f.ability.setHostCard(null); Assert.assertEquals(first.get("sourceId"), second.get("sourceId"));
        Assert.expectThrows(UnsupportedOperationException.class, () -> rows(projection).clear());
        Assert.expectThrows(UnsupportedOperationException.class, () -> ((Map<?, ?>) first.get("checks")).clear());
        Assert.assertFalse(record(facts, f.ability)); Assert.assertSame(facts.snapshot(), projection); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void diagnosticNativeIdsRetainAllSixtyFourBits() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var ability = Mockito.spy(f.ability);
        final var host = Mockito.mock(forge.game.card.Card.class); Mockito.when(host.getId()).thenReturn(Long.MAX_VALUE - 3);
        Mockito.doReturn(Long.MAX_VALUE - 2).when(ability).getId(); Mockito.doReturn(host).when(ability).getHostCard();
        Assert.assertTrue(record(facts, ability)); final var row = (Map<?, ?>) rows(facts.snapshot()).get(0);
        Assert.assertEquals(row.get("abilityId"), Long.MAX_VALUE - 2); Assert.assertEquals(row.get("sourceId"), Long.MAX_VALUE - 3); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void missingHostBindsNeitherIdWithoutDiscardingKnownNativeFacts() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); f.ability.setHostCard(null);
        Assert.assertTrue(record(facts, f.ability)); final var row = (Map<?, ?>) rows(facts.snapshot()).get(0);
        Assert.assertNull(row.get("abilityId")); Assert.assertNull(row.get("sourceId")); Assert.assertEquals(row.get("opinion"), "CantPlayAi"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void noWorkMeansNoOptionalIdentityReadAndLeavesRemainingReturnedActionCapacity() throws Exception {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var spy = Mockito.spy(f.ability); budget(f, 7);
        Assert.assertFalse(record(facts, spy)); Mockito.verify(spy, Mockito.never()).getId(); Mockito.verify(spy, Mockito.never()).getHostCard();
        Assert.assertEquals(facts.snapshot().get("reason"), "BUDGET_EXHAUSTED");
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), 7L, "Failed atomic row reservation is not consumed/refunded"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualQuestionLimitStopsAnUnboundedOfferedSourceBeforeFurtherIteratorOrIdentityReads() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var probes = new AtomicInteger(); final var advances = new AtomicInteger();
        final Iterable<SpellAbility> unbounded = () -> new Iterator<>() {
            public boolean hasNext() { probes.incrementAndGet(); return true; }
            public SpellAbility next() { advances.incrementAndGet(); return f.ability; }
        };
        facts.offered(unbounded, () -> { throw new AssertionError("No traversal of later list after prefix failure"); });
        final var snapshot = facts.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "PREFIX"); Assert.assertEquals(snapshot.get("reason"), "QUESTION_LIMIT");
        Assert.assertTrue(rows(snapshot).size() < 64); Assert.assertTrue(advances.get() <= rows(snapshot).size() + 1); final int atStop = advances.get();
        facts.offered(unbounded, List.of()); Assert.assertEquals(advances.get(), atStop); Assert.assertEquals(probes.get(), atStop); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void offeredOrderIsApprovedThenExtrasWithNoInferredOpinionOrChecks() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false);
        final var extra = addCardToZone("Shock", f.player, ZoneType.Hand).getFirstSpellAbility(); facts.offered(List.of(f.ability), List.of(extra));
        final var captured = rows(facts.snapshot()); Assert.assertEquals(captured.size(), 2);
        Assert.assertEquals(((Map<?, ?>) captured.get(0)).get("abilityId"), f.ability.getId()); Assert.assertEquals(((Map<?, ?>) captured.get(1)).get("abilityId"), extra.getId());
        Assert.assertNull(((Map<?, ?>) captured.get(0)).get("opinion"));
        Assert.assertEquals(((Map<?, ?>) captured.get(0)).get("checks"), Map.of("canPlay", "UNKNOWN", "canTarget", "UNKNOWN", "canPay", "UNKNOWN")); close(f);
    }

    @DataProvider public Object[][] cutoffs() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "cutoffs", groups = {"UnitTest", "fast"})
    public void closureInsideIdentityReadDiscardsTheInflightRowBeforeReadingTheHost(boolean retire) {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var spy = Mockito.spy(f.ability);
        Mockito.doAnswer(call -> { if (retire) { f.capture.retire(); } else { f.capture.closeCapture(); } return call.callRealMethod(); }).when(spy).getId();
        Assert.assertFalse(record(facts, spy)); Mockito.verify(spy, Mockito.never()).getHostCard(); Assert.assertEquals(facts.snapshot().get("reason"), "CLOSED"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void aGetterFailureAfterSelectionClosureCannotAddLateObservationHealth() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var spy = Mockito.spy(f.ability);
        Mockito.doAnswer(call -> { f.capture.closeCapture(); throw new IllegalStateException("late optional getter"); }).when(spy).getHostCard();
        Assert.assertFalse(record(facts, spy)); Assert.assertNull(f.game.getEventObservationFailure());
        Assert.assertEquals(facts.snapshot().get("reason"), "CLOSED"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalGetterFailureStopsItsPrefixAndRecordsHealthWithoutEscaping() {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); Assert.assertTrue(record(facts, f.ability));
        final var spy = Mockito.spy(f.ability); final var failure = new IllegalStateException("optional identity"); Mockito.doThrow(failure).when(spy).getHostCard();
        Assert.assertFalse(record(facts, spy)); Assert.assertSame(f.game.getEventObservationFailure(), failure);
        final var snapshot = facts.snapshot(); Assert.assertEquals(snapshot.get("reason"), "CAPTURE_FAILED"); Assert.assertEquals(rows(snapshot).size(), 1); Assert.assertFalse(record(facts, f.ability)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void ownRowCeilingStopsBeforeReadingTheSixtyFifthIdentityEvenWithAnUnlimitedPermit() {
        // Isolate the independent storage ceiling; production also has the stricter shared/question permit.
        final var permit = Mockito.mock(AiPriorityCapture.class); Mockito.when(permit.coordinatorThread()).thenReturn(true);
        Mockito.when(permit.selectionOpen()).thenReturn(true); Mockito.when(permit.reserveWork(Mockito.anyInt())).thenReturn(true);
        final var facts = AiPriorityCandidates.begin(permit, true); final var ability = Mockito.mock(SpellAbility.class);
        for (int i = 0; i < 64; i++) { Assert.assertTrue(record(facts, ability)); }
        Assert.assertFalse(record(facts, ability)); Mockito.verify(ability, Mockito.times(64)).getId();
        Mockito.verify(ability, Mockito.times(64)).getHostCard();
        final var snapshot = facts.snapshot(); Assert.assertEquals(snapshot.get("coverage"), "PREFIX");
        Assert.assertEquals(snapshot.get("reason"), "PREFIX_LIMIT"); Assert.assertEquals(rows(snapshot).size(), 64);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignThreadCannotReadOrSealAndUnsupportedEmptySnapshotSealsOnItsOwner() throws Exception {
        final var f = fixture(); final var facts = AiPriorityCandidates.begin(f.capture, false); final var spy = Mockito.spy(f.ability); final var executor = Executors.newSingleThreadExecutor();
        final long before = f.owner.inputContextState().remainingWork();
        try {
            Assert.assertFalse(executor.submit(() -> record(facts, spy)).get(5, TimeUnit.SECONDS));
            Assert.assertEquals(executor.submit(facts::snapshot).get(5, TimeUnit.SECONDS).get("reason"), "UNSUPPORTED");
            Mockito.verifyNoInteractions(spy); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before);
            Assert.assertEquals(facts.snapshot().get("coverage"), "UNAVAILABLE"); Assert.assertFalse(record(facts, f.ability));
        } finally { executor.shutdownNow(); close(f); }
    }
}
