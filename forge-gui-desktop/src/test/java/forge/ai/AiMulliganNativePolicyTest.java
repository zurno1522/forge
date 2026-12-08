package forge.ai;

import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.simulation.DeckPlan;
import forge.ai.simulation.OpeningHand;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.event.Event;
import forge.game.mulligan.AbstractMulligan;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;
import forge.game.mulligan.MulliganService;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Real contextual/native controller, recorder and ledger; smart collaborators control the native catch. */
public class AiMulliganNativePolicyTest extends AITest {
    private static final class TraceGame extends Game {
        RuntimeException stageFailure;
        TraceGame(List<RegisteredPlayer> players, GameRules rules, Match match) { super(players, rules, match); }
        @Override public void fireEvent(Event event) {
            if (stageFailure != null && event instanceof AiChoiceEvent choice && "EVIDENCE".equals(choice.data().get("status"))) { throw stageFailure; }
            super.fireEvent(event);
        }
    }
    private record Fixture(TraceGame game, Player player, Player first, PlayerControllerAi ai, AiController brain,
                           MulliganProcedure procedure, AiMulliganObservation source, AiObservationAccounting ledger,
                           List<Map<String, Object>> events) { }
    private Object field(Object object, String name) throws Exception {
        final var f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    private void set(Object object, String name, Object value) throws Exception {
        final var f = object.getClass().getDeclaredField(name); f.setAccessible(true); f.set(object, value);
    }
    private Fixture fixture(boolean smart) throws Exception {
        final var players = List.of(new RegisteredPlayer(new Deck("native first")).setPlayer(new LobbyPlayerAi("first", null)),
                new RegisteredPlayer(new Deck("native chooser")).setPlayer(new LobbyPlayerAi("chooser", null)));
        final var rules = new GameRules(GameType.Constructed); final var game = new TraceGame(players, rules, new Match(rules, players, "Native policy")); game.setAge(GameStage.Mulligan);
        final var first = game.getPlayers().get(0); final var player = game.getPlayers().get(1); game.setStartingPlayer(first);
        for (int i = 0; i < 3; i++) { addCardToZone("Forest", player, ZoneType.Hand); }
        for (Player p : game.getPlayers()) { fillLibrary(p, 20); }
        final var service = new MulliganService(first); final var initialize = MulliganService.class.getDeclaredMethod("initializeMulligans"); initialize.setAccessible(true);
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(MulliganRule.London); initialize.invoke(service); }
        finally { StaticData.instance().setMulliganRule(previous); }
        final var rule = ((List<AbstractMulligan>) field(service, "mulligans")).stream().filter(r -> r.getPlayer() == player).findFirst().orElseThrow();
        final var snapshot = AbstractMulligan.class.getDeclaredMethod("observationProcedure"); snapshot.setAccessible(true);
        final var ai = (PlayerControllerAi) player.getController(); final var brain = Mockito.spy(ai.getAi()); set(ai, "brains", brain);
        Mockito.doReturn(smart).when(brain).useSmartMulligan(); Mockito.doReturn(DeckPlan.NONE).when(brain).deckPlan(player);
        ai.configureMulliganCapture(); final var source = (AiMulliganObservation) field(ai, "mulliganObservation"); final var events = new ArrayList<Map<String, Object>>();
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice && Integer.valueOf(2).equals(choice.data().get("choiceSchemaVersion"))) { events.add(choice.data()); } });
        game.setRecordAiDecisions(true);
        return new Fixture(game, player, first, ai, brain, (MulliganProcedure) snapshot.invoke(rule), source, ai.configureObservationAccounting(), events);
    }
    private MulliganDecisionRequest request(Fixture f, boolean bottom, CardCollectionView hand) {
        return new MulliganDecisionRequest(bottom ? MulliganDecisionRequest.Kind.BOTTOM : MulliganDecisionRequest.Kind.KEEP,
                bottom ? MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM : MulliganDecisionRequest.Origin.SERVICE_KEEP,
                f.procedure, f.player, bottom ? 2 : 0, hand);
    }
    private Object nativeCall(Fixture f, boolean bottom, CardCollectionView hand) {
        return bottom ? f.ai.tuckCardsViaMulliganWithContext(hand, 2, request(f, true, hand)) : f.ai.mulliganKeepHandWithContext(f.first, 0, request(f, false, null));
    }
    private List<String> paths(Fixture f) { return f.events.stream().filter(r -> r.get("status").equals("EVIDENCE")).map(r -> (String) ((Map<?, ?>) r.get("body")).get("path")).toList(); }
    private Map<String, Object> terminal(Fixture f) { return f.events.get(f.events.size() - 1); }
    private Map<?, ?> cell(Fixture f, boolean bottom) { return (Map<?, ?>) ((Map<?, ?>) f.ledger.snapshot().get("boundaries")).get(bottom ? "MULLIGAN_BOTTOM_BATCH" : "MULLIGAN_KEEP_HAND"); }
    private RuntimeException expired() throws Exception { final var c = AITimeoutTracker.Expired.class.getDeclaredConstructor(); c.setAccessible(true); return c.newInstance(); }
    private void close(Fixture f) { f.ai.retireMulliganCapture(); f.game.closeEventObservations(); f.ledger.close(); }

    @DataProvider public Object[][] nativePaths() { return new Object[][] {{false, "STANDARD"}, {false, "SMART"}, {false, "SMART_FALLBACK"}, {false, "SMART_FALLBACK_EXPIRED"}, {true, "STANDARD"}, {true, "SMART"}, {true, "SMART_FALLBACK"}, {true, "SMART_FALLBACK_EXPIRED"}}; }
    @Test(dataProvider = "nativePaths", groups = {"UnitTest", "fast"})
    public void actualNativeBranchesEmitOrderedStagesAndTerminalWithoutExtraQueriesOrChangedViews(boolean bottom, String mode) throws Exception {
        final String path = mode.equals("SMART_FALLBACK_EXPIRED") ? "SMART_FALLBACK" : mode;
        final var nativeFailure = mode.endsWith("EXPIRED") ? expired() : new IllegalStateException("native smart");
        final var f = fixture(!path.equals("STANDARD")); final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final var selected = new CardCollection(hand.getLast());
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenAnswer(call -> {
                if (path.equals("SMART_FALLBACK")) { throw nativeFailure; } return false;
            });
            smart.when(() -> OpeningHand.toBottom(f.player, hand, 2, false, DeckPlan.NONE)).thenAnswer(call -> {
                if (path.equals("SMART_FALLBACK")) { throw nativeFailure; } return selected;
            });
            standard.when(() -> ComputerUtil.wantMulligan(f.player, 0)).thenReturn(false);
            smart.clearInvocations(); standard.clearInvocations();
            final var returned = nativeCall(f, bottom, hand);
            if (bottom) {
                if (path.equals("SMART")) { Assert.assertSame(returned, selected); Assert.assertEquals(hand.size(), 3); }
                else { Assert.assertEquals(((CardCollectionView) returned).size(), 2); Assert.assertEquals(hand.size(), 2); }
            } else { Assert.assertEquals(returned, !path.equals("SMART")); standard.verify(() -> ComputerUtil.wantMulligan(f.player, 0), Mockito.times(path.equals("SMART") ? 0 : 1)); }
            if (bottom) { smart.verify(() -> OpeningHand.toBottom(f.player, hand, 2, false, DeckPlan.NONE), Mockito.times(path.equals("STANDARD") ? 0 : 1)); }
            else { smart.verify(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt()), Mockito.times(path.equals("STANDARD") ? 0 : 1)); }
            Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan(); Mockito.verify(f.brain, Mockito.times(path.equals("STANDARD") ? 0 : 1)).deckPlan(f.player);
            final var expected = path.equals("SMART_FALLBACK") ? List.of("SMART", "SMART_FALLBACK") : List.of(path);
            Assert.assertEquals(paths(f), expected); Assert.assertEquals(terminal(f).get("policyPath"), path); Assert.assertEquals(terminal(f).get("status"), "COMPLETED");
            for (int i = 0; i < expected.size(); i++) { Assert.assertEquals(f.events.get(i + 1).get("ordinal"), i + 1); }
            final var evidence = (Map<?, ?>) f.ledger.snapshot().get("choiceEvidence"); Assert.assertEquals(evidence.get("attempts"), (long) expected.size()); Assert.assertEquals(evidence.get("returned"), (long) expected.size()); Assert.assertEquals(evidence.get("collectorReceived"), 0L);
            Assert.assertEquals(cell(f, bottom).get("callbackReturned"), 1L); Assert.assertNull(f.game.getEventObservationFailure());
            final var frame = field(f.source, "pending"); Assert.assertFalse((Boolean) field(frame, "nativeActive")); Assert.assertFalse((Boolean) field(frame, "methodOpen"));
            Assert.assertEquals(field(frame, "nativeCall").getClass().getDeclaredFields().length, 0);
        } finally { close(f); }
    }

    @DataProvider public Object[][] nativeFailures() { return new Object[][] {{false, "QUERY"}, {false, "QUERY_EXPIRED"}, {false, "SMART_ERROR"}, {false, "STANDARD"}, {true, "QUERY"}, {true, "QUERY_EXPIRED"}, {true, "SMART_ERROR"}, {true, "STANDARD"}}; }
    @Test(dataProvider = "nativeFailures", groups = {"UnitTest", "fast"})
    public void actualEscapingNativeFailuresKeepIdentityAndOnlyReachedPath(boolean bottom, String failureAt) throws Exception {
        final var f = fixture(!failureAt.equals("STANDARD")); final var enteredNative = new AtomicBoolean();
        final Throwable failure = failureAt.endsWith("EXPIRED") ? expired() : failureAt.equals("SMART_ERROR") ? new AssertionError("native smart Error") : new IllegalStateException("native failure");
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)) { @Override public Iterator<Card> iterator() { if (enteredNative.get()) { throw (RuntimeException) failure; } return super.iterator(); } };
        if (failureAt.startsWith("QUERY")) { Mockito.doThrow(failure).when(f.brain).useSmartMulligan(); }
        if (failureAt.equals("STANDARD")) { Mockito.doAnswer(call -> { enteredNative.set(true); return false; }).when(f.brain).useSmartMulligan(); }
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenThrow(failure);
            smart.when(() -> OpeningHand.toBottom(f.player, hand, 2, false, DeckPlan.NONE)).thenThrow(failure);
            standard.when(() -> ComputerUtil.wantMulligan(f.player, 0)).thenThrow(failure);
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> nativeCall(f, bottom, hand)), failure);
            final String path = failureAt.startsWith("QUERY") ? "UNKNOWN" : failureAt.equals("SMART_ERROR") ? "SMART" : "STANDARD";
            Assert.assertEquals(paths(f), path.equals("UNKNOWN") ? List.of() : List.of(path)); Assert.assertEquals(terminal(f).get("status"), "ERROR"); Assert.assertEquals(terminal(f).get("policyPath"), path); Assert.assertNull(terminal(f).get("result"));
            Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan(); Assert.assertEquals(cell(f, bottom).get("callbackThrew"), 1L); Assert.assertEquals(cell(f, bottom).get("observationFailures"), 0L); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { close(f); }
    }

    @DataProvider public Object[][] metadataFailures() { return new Object[][] {{false, false}, {false, true}, {true, false}, {true, true}}; }
    @Test(dataProvider = "metadataFailures", groups = {"UnitTest", "fast"})
    public void metadataRuntimeOrExpiredNeverEntersNativeSmartCatchOrReplaysSelection(boolean bottom, boolean timeout) throws Exception {
        final var f = fixture(true); final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final var selected = new CardCollection(hand.getLast()); final var failure = timeout ? expired() : new IllegalStateException("optional stage");
        f.game.observeEventEmission(event -> {
            if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals("STARTED")) {
                try { final var frame = field(f.source, "pending"); final var capture = Mockito.spy((AiMulliganCapture) field(frame, "capture")); Mockito.doThrow(failure).when(capture).policyEvidencePermit(); set(frame, "capture", capture); }
                catch (Exception e) { throw new IllegalStateException(e); }
            }
        });
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenReturn(false);
            smart.when(() -> OpeningHand.toBottom(f.player, hand, 2, false, DeckPlan.NONE)).thenReturn(selected);
            final var result = nativeCall(f, bottom, hand); if (bottom) { Assert.assertSame(result, selected); } else { Assert.assertEquals(result, false); }
            standard.verify(() -> ComputerUtil.wantMulligan(f.player, 0), Mockito.never()); Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan(); Mockito.verify(f.brain, Mockito.times(1)).deckPlan(f.player);
            Assert.assertEquals(paths(f), List.of()); Assert.assertEquals(terminal(f).get("policyPath"), "SMART"); Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(cell(f, bottom).get("observationFailures"), 1L);
            Assert.assertEquals(field(field(f.source, "pending"), "omittedEvidence"), 1L);
        } finally { close(f); }
    }

    @DataProvider public Object[][] publicationFailures() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "publicationFailures", groups = {"UnitTest", "fast"})
    public void failedStagePublicationRetiresUncertainAssociationWithoutNativeFallback(boolean timeout) throws Exception {
        final var f = fixture(true); f.game.stageFailure = timeout ? expired() : new IllegalStateException("stage publication");
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenReturn(false);
            Assert.assertEquals(nativeCall(f, false, null), false); standard.verify(() -> ComputerUtil.wantMulligan(f.player, 0), Mockito.never()); Mockito.verify(f.brain, Mockito.times(1)).deckPlan(f.player);
            Assert.assertEquals(f.events.size(), 1); Assert.assertNull(field(f.source, "pending")); Assert.assertSame(f.game.getEventObservationFailure(), f.game.stageFailure);
            final var counts = (Map<?, ?>) f.ledger.snapshot().get("choiceEvidence"); Assert.assertEquals(counts.get("attempts"), 1L); Assert.assertEquals(counts.get("returned"), 0L); Assert.assertEquals(cell(f, false).get("callbackReturned"), 1L); Assert.assertEquals(cell(f, false).get("terminalAttempts"), 0L);
        } finally { close(f); }
    }

    @DataProvider public Object[][] publisherReentrancy() { return new Object[][] {{"STARTED"}, {"EVIDENCE"}, {"COMPLETED"}}; }
    @Test(dataProvider = "publisherReentrancy", groups = {"UnitTest", "fast"})
    public void plainNativeCallsFromAnyPublisherPhaseCannotBorrowTheActualInvocation(String point) throws Exception {
        final var f = fixture(false); final var nested = new AtomicInteger();
        f.game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice && point.equals(choice.data().get("status")) && nested.getAndIncrement() == 0) { f.ai.mulliganKeepHand(f.first, 0); } });
        try { nativeCall(f, false, null); Assert.assertEquals(paths(f), List.of("STANDARD")); Assert.assertEquals(f.events.size(), 3); Mockito.verify(f.brain, Mockito.times(2)).useSmartMulligan(); Assert.assertNull(f.game.getEventObservationFailure()); }
        finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nestedContextCannotClaimAgainAndPlainCallsAfterClosureCannotRepairOldPendingFrame() throws Exception {
        final var f = fixture(false); final var queries = new AtomicInteger();
        Mockito.doAnswer(call -> { if (queries.incrementAndGet() == 1) { nativeCall(f, false, null); } return false; }).when(f.brain).useSmartMulligan();
        try {
            nativeCall(f, false, null); Assert.assertEquals(paths(f), List.of("STANDARD")); Assert.assertEquals(f.events.size(), 3); Assert.assertEquals(cell(f, false).get("entered"), 2L); Assert.assertEquals(cell(f, false).get("prepared"), 1L);
            final long remaining = f.ai.inputContextState().remainingWork(); f.ai.mulliganKeepHand(f.first, 0); Assert.assertEquals(f.events.size(), 3); Assert.assertEquals(f.ai.inputContextState().remainingWork(), remaining); Assert.assertEquals(queries.get(), 3);
        } finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void wrongFamilyCannotConsumeTheMatchingNativeMethodClaim() throws Exception {
        final var f = fixture(false); final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand));
        try {
            f.source.keep(f.first, 0, request(f, false, null), () -> { Assert.assertEquals(f.ai.tuckCardsViaMulligan(hand, 1).size(), 1); return f.ai.mulliganKeepHand(f.first, 0); });
            Assert.assertEquals(paths(f), List.of("STANDARD")); Assert.assertEquals(f.events.size(), 3); Mockito.verify(f.brain, Mockito.times(2)).useSmartMulligan();
        } finally { close(f); }
    }

    @DataProvider public Object[][] availability() { return new Object[][] {{"SAMPLED"}, {"EXHAUSTED"}}; }
    @Test(dataProvider = "availability", groups = {"UnitTest", "fast"})
    public void knownNativePathSurvivesMissingOptionalEvidenceWithoutAnotherTicketOrBudget(String mode) throws Exception {
        final var f = fixture(false);
        if (mode.equals("SAMPLED")) {
            f.game.setRecordAiDecisions(false); long seed = 0; while (new AiInputAdmission(AiInputCaptureConfig.hashFour(seed), f.player.getId()).next().get("status").equals("ADMITTED")) { seed++; }
            f.ai.configureInputCapture(AiInputCaptureConfig.hashFour(seed)); f.game.setRecordAiDecisions(true);
        } else { ((AtomicLong) field(f.ai.inputContextState(), "remaining")).set(0); }
        try {
            nativeCall(f, false, null); Assert.assertEquals(paths(f), List.of()); Assert.assertEquals(terminal(f).get("policyPath"), "STANDARD"); Assert.assertEquals(f.events.size(), 2);
            Assert.assertEquals(((Map<?, ?>) f.events.get(0).get("admission")).get("ordinal"), 1L); Assert.assertEquals(field(field(f.source, "pending"), "omittedEvidence"), 1L);
            Assert.assertEquals(f.ai.inputContextState().remainingWork(), mode.equals("EXHAUSTED") ? 0L : 128000L); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeFallbackRetainsKnownFinalPathWhenSharedAllowanceExhaustsAfterFirstStage() throws Exception {
        final var f = fixture(true);
        f.game.observeEventEmission(event -> {
            if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals("EVIDENCE")) {
                try { ((AtomicLong) field(f.ai.inputContextState(), "remaining")).set(0); } catch (Exception e) { throw new IllegalStateException(e); }
            }
        });
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenThrow(new IllegalStateException("native fallback"));
            standard.when(() -> ComputerUtil.wantMulligan(f.player, 0)).thenReturn(false);
            Assert.assertEquals(nativeCall(f, false, null), true); Assert.assertEquals(paths(f), List.of("SMART")); Assert.assertEquals(terminal(f).get("policyPath"), "SMART_FALLBACK");
            Assert.assertEquals(field(field(f.source, "pending"), "omittedEvidence"), 1L); Assert.assertEquals(f.ai.inputContextState().remainingWork(), 0L);
            Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan(); standard.verify(() -> ComputerUtil.wantMulligan(f.player, 0), Mockito.times(1)); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void foreignNativeThreadCannotClaimWhileOriginalMethodIsRunning() throws Exception {
        final var f = fixture(false); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var queries = new AtomicInteger();
        Mockito.doAnswer(call -> { if (queries.incrementAndGet() == 1) { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); } return false; }).when(f.brain).useSmartMulligan();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var active = executor.submit(() -> nativeCall(f, false, null)); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); f.ai.mulliganKeepHand(f.first, 0); Assert.assertEquals(f.events.size(), 1);
            release.countDown(); active.get(5, TimeUnit.SECONDS); Assert.assertEquals(paths(f), List.of("STANDARD")); Assert.assertEquals(f.events.size(), 3); Assert.assertEquals(queries.get(), 2);
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }

    @DataProvider public Object[][] lateCutoffs() { return new Object[][] {{false, false}, {false, true}, {true, false}, {true, true}}; }
    @Test(dataProvider = "lateCutoffs", groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void blockedOptionalStageCannotResumeWorkPublicationOrHealthAfterRetirementOrRestoredRecording(boolean restore, boolean fail) throws Exception {
        final var f = fixture(false); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        f.game.observeEventEmission(event -> {
            if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals("STARTED")) {
                try {
                    final var frame = field(f.source, "pending"); final var capture = Mockito.spy((AiMulliganCapture) field(frame, "capture"));
                    Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); if (fail) { throw new IllegalStateException("late stage"); } return call.callRealMethod(); }).when(capture).policyEvidencePermit(); set(frame, "capture", capture);
                } catch (Exception e) { throw new IllegalStateException(e); }
            }
        });
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var active = executor.submit(() -> nativeCall(f, false, null)); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            if (restore) { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); } else { f.source.retire(); }
            final long remaining = f.ai.inputContextState().remainingWork(); release.countDown(); active.get(5, TimeUnit.SECONDS);
            Assert.assertEquals(f.events.size(), 1); Assert.assertEquals(f.ai.inputContextState().remainingWork(), remaining); Assert.assertNull(f.game.getEventObservationFailure()); Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan(); Assert.assertEquals(cell(f, false).get("callbackReturned"), 1L);
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }
}
