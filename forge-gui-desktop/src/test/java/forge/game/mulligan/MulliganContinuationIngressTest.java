package forge.game.mulligan;

import forge.MulliganDefs.MulliganRule;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.GameAction;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.event.EngineObservationContext;
import forge.game.event.MulliganObservationContext;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual service/rule/action continuations and native iterator/Throwable behavior, without trace bridge. */
public class MulliganContinuationIngressTest extends AITest {
    private final MulliganContextIngressTest setup = new MulliganContextIngressTest();
    private List<MulliganObservationContext> contexts(Game game) {
        final var result = new ArrayList<MulliganObservationContext>();
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { }
            // This fixture collects question continuations. Independent no-ask facts have their own ingress tests.
            @Override public void captureObservation(EngineObservationContext context) { if (context instanceof MulliganObservationContext c && !(c instanceof MulliganObservationContext.ForcedKeep)) { result.add(c); } }
        });
        return result;
    }
    private void observer(Game game, java.util.function.Consumer<MulliganObservationContext> action) {
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { }
            @Override public void captureObservation(EngineObservationContext context) { if (context instanceof MulliganObservationContext c) { action.accept(c); } }
        });
    }
    private GameAction action(Game game) throws Exception {
        final var action = Mockito.spy(game.getAction()); final var field = Game.class.getDeclaredField("action"); field.setAccessible(true); field.set(game, action); return action;
    }
    private MulliganDecisionRequest request(MulliganObservationContext c) {
        if (c instanceof MulliganObservationContext.KeepApplied v) { return v.request(); }
        if (c instanceof MulliganObservationContext.MulliganSelected v) { return v.request(); }
        if (c instanceof MulliganObservationContext.MoveReturned v) { return v.request(); }
        if (c instanceof MulliganObservationContext.BatchIterated v) { return v.request(); }
        if (c instanceof MulliganObservationContext.Close v) { return v.request(); }
        return null;
    }
    @DataProvider public Object[][] rules() { final var cases = new ArrayList<Object[]>(); for (MulliganRule rule : MulliganRule.values()) { for (boolean free : List.of(false, true)) { cases.add(new Object[] {rule, free}); } } return cases.toArray(Object[][]::new); }
    @Test(dataProvider = "rules", groups = {"UnitTest", "fast"})
    public void realAllRuleServiceReportsOnlyActualKeepOrHoustonBatchAndSameRequestIdentity(MulliganRule rule, boolean free) {
        final var game = setup.game(free); final var policies = setup.install(game, new ArrayList<>()); final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            setup.perform(game, game.getPlayers().get(1), rule);
            for (var policy : policies) {
                final var req = policy.requests.get(0); final var owned = facts.stream().filter(c -> request(c) == req).toList();
                if (rule == MulliganRule.Houston) {
                    Assert.assertEquals(policy.keepCalls, 0); Assert.assertEquals(policy.bottomCalls, 1); Assert.assertEquals(owned.size(), 4);
                    for (int i = 0; i < 3; i++) { Assert.assertTrue(owned.get(i) instanceof MulliganObservationContext.MoveReturned); }
                    Assert.assertTrue(owned.get(3) instanceof MulliganObservationContext.BatchIterated);
                } else { Assert.assertEquals(policy.keepCalls, 1); Assert.assertEquals(policy.bottomCalls, 0); Assert.assertEquals(owned.size(), 1); Assert.assertTrue(owned.get(0) instanceof MulliganObservationContext.KeepApplied); }
                Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), 7);
            }
            Assert.assertFalse(facts.stream().anyMatch(c -> c instanceof MulliganObservationContext.ForcedKeep || c instanceof MulliganObservationContext.Close)); Assert.assertNull(game.getEventObservationFailure());
        } finally { game.closeEventObservations(); }
    }

    @DataProvider public Object[][] booleans() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void londonSelectionClosesBeforePaidOrFreeBottomAndLaterKeepHasIndependentIdentity(boolean free) {
        final var game = setup.game(free); final var policy = setup.install(game, new ArrayList<>()).get(1); policy.rejectKeeps = 1;
        final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            setup.perform(game, policy.subject, MulliganRule.London);
            Assert.assertEquals(policy.requests.size(), 3); final var first = policy.requests.get(0); final var bottom = policy.requests.get(1); final var last = policy.requests.get(2);
            final var owned = facts.stream().filter(c -> request(c).chooser() == policy.subject).toList();
            Assert.assertTrue(owned.get(0) instanceof MulliganObservationContext.MulliganSelected); Assert.assertSame(request(owned.get(0)), first);
            final var batch = owned.stream().filter(c -> c instanceof MulliganObservationContext.BatchIterated).findFirst().orElseThrow(); Assert.assertSame(request(batch), bottom);
            Assert.assertEquals(owned.stream().filter(c -> c instanceof MulliganObservationContext.MoveReturned).count(), free ? 0L : 1L);
            Assert.assertTrue(owned.get(owned.size() - 1) instanceof MulliganObservationContext.KeepApplied); Assert.assertSame(request(owned.get(owned.size() - 1)), last);
            Assert.assertNotSame(first.identity(), bottom.identity()); Assert.assertNotSame(bottom.identity(), last.identity()); Assert.assertEquals(bottom.cardsToReturn(), free ? 0 : 1);
        } finally { game.closeEventObservations(); }
    }

    @DataProvider public Object[][] ruleFailures() { return new Object[][] {{MulliganRule.London, false}, {MulliganRule.London, true}, {MulliganRule.Houston, false}, {MulliganRule.Houston, true}}; }
    @Test(dataProvider = "ruleFailures", groups = {"UnitTest", "fast"})
    public void actualAskRuntimeOrErrorKeepsOriginalObjectAndOneErrorClose(MulliganRule rule, boolean error) {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); final Throwable failure = error ? new AssertionError("native ask") : new IllegalStateException("native ask"); policy.failure = failure;
        final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> setup.perform(game, policy.subject, rule)), failure);
            Assert.assertEquals(policy.requests.size(), 1); Assert.assertEquals(facts.size(), 1); final var close = (MulliganObservationContext.Close) facts.get(0); Assert.assertSame(close.request(), policy.requests.get(0)); Assert.assertEquals(close.outcome(), MulliganObservationContext.CloseOutcome.ERROR); Assert.assertNull(game.getEventObservationFailure());
        } finally { game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualCancellationAfterAskClosesCancelledWithoutApplyingKeepOrRedraw() {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); policy.cancel = true; final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            setup.perform(game, policy.subject, MulliganRule.London); Assert.assertEquals(policy.keepCalls, 1); Assert.assertEquals(policy.bottomCalls, 0);
            Assert.assertEquals(facts.size(), 1); final var close = (MulliganObservationContext.Close) facts.get(0); Assert.assertEquals(close.outcome(), MulliganObservationContext.CloseOutcome.CANCELLED); Assert.assertSame(close.request(), policy.requests.get(0));
        } finally { game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void observerRuntimeReportsHealthAndDoesNotReplayAskMoveOrChangeNativeCompletion() {
        final var game = setup.game(false); final var policies = setup.install(game, new ArrayList<>()); final var facts = contexts(game); final var failure = new IllegalStateException("observer"); final var captures = new AtomicInteger();
        observer(game, c -> { captures.incrementAndGet(); throw failure; }); game.setRecordAiDecisions(true);
        try {
            setup.perform(game, game.getPlayers().get(1), MulliganRule.Houston); Assert.assertSame(game.getEventObservationFailure(), failure); Assert.assertEquals(captures.get(), 1);
            Assert.assertEquals(facts.size(), 8); for (var policy : policies) { Assert.assertEquals(policy.bottomCalls, 1); Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), 7); }
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void nativeFailureDominatesSecondaryCloseObserverErrorWithoutSelfSuppression(boolean same) {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); final var primary = new AssertionError("native primary"); final var secondary = same ? primary : new AssertionError("observer secondary"); policy.failure = primary;
        observer(game, c -> { if (c instanceof MulliganObservationContext.Close) { throw secondary; } }); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(AssertionError.class, () -> setup.perform(game, policy.subject, MulliganRule.London)), primary);
            Assert.assertEquals(primary.getSuppressed().length, same ? 0 : 1); if (!same) { Assert.assertSame(primary.getSuppressed()[0], secondary); }
            Assert.assertEquals(policy.keepCalls, 1);
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void trueNativeKeepReturnDoesNotInventAppliedSuccessWhenActualKeepRoutineThrows(boolean error) {
        final var game = setup.game(false); final var first = game.getPlayers().get(1); final var policy = setup.install(game, new ArrayList<>()).get(1);
        final Throwable failure = error ? new AssertionError("keep continuation") : new IllegalStateException("keep continuation"); final var calls = new AtomicInteger();
        final var rule = new LondonMulligan(first, false) {
            @Override public void keep() { calls.incrementAndGet(); if (failure instanceof Error e) { throw e; } throw (RuntimeException) failure; }
        };
        rule.initializeObservation(MulliganRule.London, first); final var service = new MulliganService(first); service.mulligans.add(rule);
        final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> MulliganContextIngressTest.run(service)), failure); Assert.assertEquals(policy.keepCalls, 1); Assert.assertEquals(calls.get(), 1); Assert.assertEquals(facts.size(), 1);
            final var close = (MulliganObservationContext.Close) facts.get(0); Assert.assertSame(close.request(), policy.requests.get(0)); Assert.assertEquals(close.outcome(), MulliganObservationContext.CloseOutcome.ERROR);
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void nativeIteratorFailureKeepsOneCompletedMoveAndErrorWithoutExtraProbeOrBatchRepair(boolean error) {
        final var game = setup.game(false); final var first = game.getPlayers().get(1); final Throwable iteratorFailure = error ? new AssertionError("iterator") : new IllegalStateException("iterator"); final var probes = new AtomicInteger(); final var next = new AtomicInteger();
        setup.install(game, new ArrayList<>());
        final var policy = new MulliganContextIngressTest.Policy(game, first, new ArrayList<>()) {
            @Override public CardCollectionView tuckCardsViaMulligan(CardCollectionView hand, int count) {
                bottomCalls++; final var card = hand.getFirst();
                return new CardCollection() { @Override public Iterator<Card> iterator() { return new Iterator<>() {
                    @Override public boolean hasNext() { if (probes.incrementAndGet() == 1) { return true; } if (iteratorFailure instanceof Error e) { throw e; } throw (RuntimeException) iteratorFailure; }
                    @Override public Card next() { next.incrementAndGet(); return card; }
                }; } };
            }
        };
        first.dangerouslySetController(policy); final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(iteratorFailure.getClass(), () -> setup.perform(game, first, MulliganRule.Houston)), iteratorFailure);
            Assert.assertEquals(policy.bottomCalls, 1); Assert.assertEquals(probes.get(), 2); Assert.assertEquals(next.get(), 1); Assert.assertEquals(facts.size(), 2); Assert.assertTrue(facts.get(0) instanceof MulliganObservationContext.MoveReturned); Assert.assertTrue(facts.get(1) instanceof MulliganObservationContext.Close);
            Assert.assertEquals(((MulliganObservationContext.Close) facts.get(1)).outcome(), MulliganObservationContext.CloseOutcome.ERROR);
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void actualActionReturnIsPassedThroughAndNotGuessedFromDestination(boolean nullReturn) throws Exception {
        final var game = setup.game(false); final var first = game.getPlayers().get(1); final var policy = setup.install(game, new ArrayList<>()).get(1); policy.rejectKeeps = 1;
        final var action = action(game); final var alternative = addCardToZone("Island", game.getPlayers().get(0), ZoneType.Battlefield); final Card returned = nullReturn ? null : alternative;
        Mockito.doReturn(returned).when(action).moveToLibrary(Mockito.any(Card.class), Mockito.eq(-1), Mockito.isNull()); final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            setup.perform(game, first, MulliganRule.London); final var moves = facts.stream().filter(c -> c instanceof MulliganObservationContext.MoveReturned).map(c -> (MulliganObservationContext.MoveReturned) c).toList();
            Assert.assertEquals(moves.size(), 1); Assert.assertSame(moves.get(0).returnedCard(), returned); Assert.assertSame(moves.get(0).request(), policy.requests.get(1));
            Assert.assertTrue(first.getCardsIn(ZoneType.Hand).contains(moves.get(0).requestedCard()), "A routine return was incorrectly treated as a successful move");
            Mockito.verify(action, Mockito.times(1)).moveToLibrary(Mockito.any(Card.class), Mockito.eq(-1), Mockito.isNull());
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void actualMoveFailureKeepsEarlierReturnAndEscapesOriginalWithoutFalseExhaustion(boolean error) throws Exception {
        final var game = setup.game(false); final var first = game.getPlayers().get(1); setup.install(game, new ArrayList<>()); final var action = action(game); final var calls = new AtomicInteger(); final Throwable failure = error ? new AssertionError("move") : new IllegalStateException("move");
        Mockito.doAnswer(call -> { if (calls.incrementAndGet() == 2) { if (failure instanceof Error e) { throw e; } throw (RuntimeException) failure; } return call.callRealMethod(); }).when(action).moveToLibrary(Mockito.any(Card.class), Mockito.eq(-1), Mockito.isNull());
        final var facts = contexts(game); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> setup.perform(game, first, MulliganRule.Houston)), failure); Assert.assertEquals(calls.get(), 2); Assert.assertEquals(facts.size(), 2);
            Assert.assertTrue(facts.get(0) instanceof MulliganObservationContext.MoveReturned); Assert.assertTrue(facts.get(1) instanceof MulliganObservationContext.Close);
            Assert.assertEquals(((MulliganObservationContext.Close) facts.get(1)).outcome(), MulliganObservationContext.CloseOutcome.ERROR);
        } finally { game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void recordingOffKeepsActualNativeMulliganAndMovesWithoutPublishingContexts() {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); policy.rejectKeeps = 1; final var facts = contexts(game);
        try { setup.perform(game, policy.subject, MulliganRule.London); Assert.assertTrue(facts.isEmpty()); Assert.assertEquals(policy.keepCalls, 2); Assert.assertEquals(policy.bottomCalls, 1); Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), 6); }
        finally { game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void standaloneRuleWithoutServiceProvenanceCannotInventAnEngineAssociation() {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); final var facts = contexts(game); game.setRecordAiDecisions(true);
        try { new LondonMulligan(policy.subject, false).mulliganDraw(); Assert.assertTrue(facts.isEmpty()); Assert.assertEquals(policy.bottomCalls, 1); Assert.assertNull(policy.requests.get(0)); }
        finally { game.closeEventObservations(); }
    }

    @DataProvider public Object[][] bottomRules() { return new Object[][] {{MulliganRule.London}, {MulliganRule.Houston}}; }
    @Test(dataProvider = "bottomRules", groups = {"UnitTest", "fast"})
    public void fatalBatchPublicationAfterActualExhaustionCannotInventAnotherEngineErrorClose(MulliganRule rule) {
        final var game = setup.game(false); final var policy = setup.install(game, new ArrayList<>()).get(1); if (rule == MulliganRule.London) { policy.rejectKeeps = 1; }
        final var facts = contexts(game); final var failure = new AssertionError("batch publication"); observer(game, c -> { if (c instanceof MulliganObservationContext.BatchIterated) { throw failure; } }); game.setRecordAiDecisions(true);
        try {
            Assert.assertSame(Assert.expectThrows(AssertionError.class, () -> setup.perform(game, policy.subject, rule)), failure);
            Assert.assertEquals(facts.stream().filter(c -> c instanceof MulliganObservationContext.BatchIterated).count(), 1L);
            Assert.assertFalse(facts.stream().anyMatch(c -> c instanceof MulliganObservationContext.Close), "Metadata failure after completed consumption invented a second native close");
        } finally { game.closeEventObservations(); }
    }
}
