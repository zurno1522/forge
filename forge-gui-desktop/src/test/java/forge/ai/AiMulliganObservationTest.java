package forge.ai;

import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.simulation.OpeningHand;
import forge.ai.simulation.DeckPlan;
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
import forge.game.event.EventEmissionObserver;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Real source adapter/Game transport/shared ledger and native policy calls; production wiring stays disabled. */
public class AiMulliganObservationTest extends AITest {
    private static final class TraceGame extends Game {
        String failStatus; Throwable failure;
        TraceGame(List<RegisteredPlayer> players, GameRules rules, Match match) { super(players, rules, match); }
        @Override public void fireEvent(Event event) {
            if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals(failStatus)) {
                if (failure instanceof RuntimeException r) { throw r; }
                if (failure instanceof Error e) { throw e; }
            }
            super.fireEvent(event);
        }
    }
    private record Fixture(TraceGame game, Player player, Player first, PlayerControllerAi owner,
                           MulliganProcedure procedure, AiObservationAccounting ledger, AiMulliganObservation source,
                           List<Map<String, Object>> events) { }
    private Object field(Object object, String name) throws Exception {
        final var f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    private Fixture fixture() throws Exception {
        return fixture(GameType.Constructed, 2);
    }
    private Fixture fixture(GameType type, int count) throws Exception {
        final List<RegisteredPlayer> players = new ArrayList<>();
        for (int i = 0; i < count; i++) { players.add(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("player" + i, null))); }
        final var rules = new GameRules(type);
        final var game = new TraceGame(players, rules, new Match(rules, players, "Mulligan source adapter")); game.setAge(GameStage.Mulligan);
        final Player player = game.getPlayers().get(1), first = game.getPlayers().get(0);
        for (int i = 0; i < 3; i++) { addCardToZone("Forest", player, ZoneType.Hand); }
        for (Player p : game.getPlayers()) { fillLibrary(p, 20); }
        final var service = new MulliganService(first); final var initialize = MulliganService.class.getDeclaredMethod("initializeMulligans"); initialize.setAccessible(true);
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(MulliganRule.London); initialize.invoke(service); }
        finally { StaticData.instance().setMulliganRule(previous); }
        final var nativeRule = ((List<AbstractMulligan>) field(service, "mulligans")).stream().filter(r -> r.getPlayer() == player).findFirst().orElseThrow();
        final var snapshot = AbstractMulligan.class.getDeclaredMethod("observationProcedure"); snapshot.setAccessible(true);
        final var owner = (PlayerControllerAi) player.getController(); final var ledger = AiObservationAccounting.sourceFreeDiagnostics();
        final var source = new AiMulliganObservation(owner, ledger); final List<Map<String, Object>> events = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice && Integer.valueOf(2).equals(choice.data().get("choiceSchemaVersion"))) { events.add(choice.data()); } });
        game.setRecordAiDecisions(true);
        return new Fixture(game, player, first, owner, (MulliganProcedure) snapshot.invoke(nativeRule), ledger, source, events);
    }
    private MulliganDecisionRequest keep(Fixture f) { return new MulliganDecisionRequest(MulliganDecisionRequest.Kind.KEEP, MulliganDecisionRequest.Origin.SERVICE_KEEP, f.procedure, f.player, 0, null); }
    private MulliganDecisionRequest bottom(Fixture f, CardCollectionView hand, int count) { return new MulliganDecisionRequest(MulliganDecisionRequest.Kind.BOTTOM, MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM, f.procedure, f.player, count, hand); }
    private Map<?, ?> cell(Fixture f, boolean bottom) { return (Map<?, ?>) ((Map<?, ?>) f.ledger.snapshot().get("boundaries")).get(bottom ? "MULLIGAN_BOTTOM_BATCH" : "MULLIGAN_KEEP_HAND"); }
    private void close(Fixture f) { f.source.retire(); f.game.closeEventObservations(); f.ledger.close(); }

    @DataProvider public Object[][] booleans() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void realKeepBoundaryEmitsExactSourceFreeStartAndNativeBooleanWithIndependentReceipt(boolean returned) throws Exception {
        final var f = fixture(); final var request = keep(f); final var calls = new AtomicInteger();
        Assert.assertEquals(f.source.keep(f.first, 0, request, () -> { calls.incrementAndGet(); return returned; }), returned);
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), 2);
        final var start = f.events.get(0); final var end = f.events.get(1);
        Assert.assertEquals(start.keySet(), java.util.Set.of("choiceSchemaVersion", "choiceId", "status", "choiceType", "boundary", "origin", "chooserPlayerId", "chooserKind", "subjectPlayerId", "parentChoiceId", "procedure", "admission", "entry", "request"));
        Assert.assertEquals(start.get("choiceType"), "KEEP_HAND"); Assert.assertNull(start.get("parentChoiceId"));
        Assert.assertEquals(end.get("result"), Map.of("kind", "KEEP_RESULT", "keep", returned));
        Assert.assertEquals(end.get("choiceId"), start.get("choiceId")); Assert.assertEquals(end.get("policyPath"), "UNKNOWN");
        Assert.assertTrue(((Long) end.get("elapsedNanos")) >= 0);
        for (String key : List.of("entered", "prepared", "callbackStarted", "callbackReturned", "startReturned", "terminalReturned", "finished")) { Assert.assertEquals(cell(f, false).get(key), 1L); }
        Assert.assertEquals(f.ledger.snapshot().get("collectorStarts"), 0L, "List subscriber is not a successful writer receipt");
        Assert.assertTrue(f.source.matchesPending(request)); close(f);
    }

    @DataProvider public Object[][] batches() { return new Object[][] {{"NULL"}, {"EMPTY"}, {"ALIASED"}}; }
    @Test(dataProvider = "batches", groups = {"UnitTest", "fast"})
    public void nativeBottomNullEmptyAndMutatingAliasedViewReturnExactlyWithoutRepair(String kind) throws Exception {
        final var f = fixture(); final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final var request = bottom(f, hand, 2);
        final CardCollectionView returned = kind.equals("NULL") ? null : kind.equals("EMPTY") ? new CardCollection() : hand;
        final var calls = new AtomicInteger();
        Assert.assertSame(f.source.bottom(hand, 2, request, () -> { calls.incrementAndGet(); hand.remove(hand.getFirst()); return returned; }), returned);
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), 2);
        final var originalHand = (Map<?, ?>) ((Map<?, ?>) f.events.get(0).get("request")).get("hand");
        Assert.assertEquals(((List<?>) originalHand.get("value")).size(), 3); Assert.assertEquals(hand.size(), 2);
        final var result = (Map<?, ?>) f.events.get(1).get("result"); Assert.assertEquals(result.get("kind"), kind.equals("NULL") ? "NULL_BATCH" : "BATCH");
        if (!kind.equals("NULL")) { Assert.assertEquals(((List<?>) ((Map<?, ?>) result.get("items")).get("value")).size(), kind.equals("EMPTY") ? 0 : 2); }
        Assert.assertTrue(f.source.matchesPending(request)); close(f);
    }

    @Test(dataProvider = "booleans", groups = {"UnitTest", "fast"})
    public void originalNativeRuntimeAndErrorRemainTheSameObjectAndHaveOneErrorTerminal(boolean error) throws Exception {
        final var f = fixture(); final Throwable failure = error ? new AssertionError("native") : new IllegalStateException("native"); final var calls = new AtomicInteger();
        final Throwable actual = Assert.expectThrows(failure.getClass(), () -> f.source.keep(f.first, 0, keep(f), () -> {
            calls.incrementAndGet(); if (failure instanceof Error e) { throw e; } throw (RuntimeException) failure;
        }));
        Assert.assertSame(actual, failure); Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), 2);
        Assert.assertEquals(f.events.get(1).get("status"), "ERROR"); Assert.assertNull(f.events.get(1).get("result"));
        Assert.assertEquals(cell(f, false).get("callbackThrew"), 1L); Assert.assertEquals(cell(f, false).get("observationFailures"), 0L);
        final var capture = field(field(f.source, "pending"), "capture");
        Assert.assertTrue(((AiMulliganCapture) capture).callbackClosed()); Assert.assertNull(field(capture, "request")); Assert.assertNull(field(capture, "entryBindings"));
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void plainInvocationCannotRetireABoundIndependentPendingEngineAssociation() throws Exception {
        final var f = fixture(); final var request = keep(f); f.source.keep(f.first, 0, request, () -> true);
        final var events = List.copyOf(f.events); final var state = f.owner.inputContextState(); final long remaining = state.remainingWork();
        Assert.assertFalse(f.source.keep(f.first, 0, null, () -> false));
        Assert.assertEquals(f.events, events); Assert.assertTrue(f.source.matchesPending(request));
        Assert.assertEquals(state.remainingWork(), remaining); Assert.assertEquals(cell(f, false).get("omittedUnsupported"), 1L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void reentrantQuestionRunsNativelyWithoutOverwritingOrBorrowingTheActiveFrame() throws Exception {
        final var f = fixture(); final var request = keep(f); final var nested = keep(f); final var calls = new AtomicInteger();
        Assert.assertTrue(f.source.keep(f.first, 0, request, () -> {
            calls.incrementAndGet(); Assert.assertFalse(f.source.matchesPending(request));
            return !f.source.keep(f.first, 0, nested, () -> { calls.incrementAndGet(); return false; });
        }));
        Assert.assertEquals(calls.get(), 2); Assert.assertEquals(f.events.size(), 2);
        Assert.assertTrue(f.source.matchesPending(request)); Assert.assertFalse(f.source.matchesPending(nested));
        Assert.assertEquals(cell(f, false).get("entered"), 2L); Assert.assertEquals(cell(f, false).get("prepared"), 1L);
        Assert.assertEquals(cell(f, false).get("omittedUnsupported"), 1L); close(f);
    }

    @DataProvider public Object[][] disabled() { return new Object[][] {{"OFF"}, {"CLOSED_LEDGER"}, {"RETIRED"}}; }
    @Test(dataProvider = "disabled", groups = {"UnitTest", "fast"})
    public void disabledOrClosedSourceRunsNativeWithoutStateOrNewMessages(String mode) throws Exception {
        final var f = fixture();
        if (mode.equals("OFF")) { f.game.setRecordAiDecisions(false); }
        if (mode.equals("CLOSED_LEDGER")) { f.ledger.close(); }
        if (mode.equals("RETIRED")) { f.source.retire(); }
        final var calls = new AtomicInteger(); Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
        Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.events.isEmpty()); Assert.assertNull(field(f.owner, "inputContextState")); close(f);
    }

    @DataProvider public Object[][] publicationFailures() { return new Object[][] {{"STARTED"}, {"COMPLETED"}}; }
    @Test(dataProvider = "publicationFailures", groups = {"UnitTest", "fast"})
    public void sourcePublicationRuntimeCannotChangeNativeResultOrLeaveAResolvableMissingStartOrTerminal(String status) throws Exception {
        final var f = fixture(); final var failure = new IllegalStateException("private publication failure"); f.game.failStatus = status; f.game.failure = failure;
        final var request = keep(f); final var calls = new AtomicInteger();
        Assert.assertTrue(f.source.keep(f.first, 0, request, () -> { calls.incrementAndGet(); return true; }));
        Assert.assertEquals(calls.get(), 1); Assert.assertSame(f.game.getEventObservationFailure(), failure);
        Assert.assertEquals(f.events.size(), status.equals("STARTED") ? 0 : 1);
        Assert.assertFalse(f.source.matchesPending(request)); Assert.assertEquals(cell(f, false).get("observationFailures"), 1L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeFailureDominatesSecondaryObservationErrorAndCallbackBindingsStillClose() throws Exception {
        final var f = fixture(); final var primary = new IllegalStateException("native primary"); final var secondary = new AssertionError("observer secondary");
        f.game.failStatus = "ERROR"; f.game.failure = secondary; final var request = keep(f);
        Assert.assertSame(Assert.expectThrows(IllegalStateException.class, () -> f.source.keep(f.first, 0, request, () -> { throw primary; })), primary);
        Assert.assertEquals(primary.getSuppressed().length, 1); Assert.assertSame(primary.getSuppressed()[0], secondary);
        Assert.assertEquals(cell(f, false).get("callbackThrew"), 1L); Assert.assertEquals(cell(f, false).get("observationFailures"), 1L);
        Assert.assertFalse(f.source.matchesPending(request)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void subscriberRuntimeAndSuccessfulSourceReturnDoNotInventWriterReceipts() throws Exception {
        final var f = fixture(); final var failure = new IllegalArgumentException("subscriber");
        f.game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent) { throw failure; } });
        Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> true));
        Assert.assertEquals(cell(f, false).get("startReturned"), 1L); Assert.assertEquals(cell(f, false).get("terminalReturned"), 1L);
        Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(f.ledger.snapshot().get("collectorStarts"), 0L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void authoritativeSubscriberCloseDuringStartDropsAssociationButStillCallsNative() throws Exception {
        final var f = fixture(); final var failure = new IllegalArgumentException("writer"); final var request = keep(f); final var calls = new AtomicInteger();
        f.game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { if (event instanceof AiChoiceEvent) { throw failure; } }
            @Override public void close() { f.source.retire(); }
        });
        Assert.assertTrue(f.source.keep(f.first, 0, request, () -> { calls.incrementAndGet(); return true; }));
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), 1);
        Assert.assertEquals(cell(f, false).get("startReturned"), 1L); Assert.assertEquals(cell(f, false).get("terminalAttempts"), 0L);
        Assert.assertFalse(f.source.matchesPending(request)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void pausedFactoryDoesNotHoldRetirementLockOrBindLateOrAcquireStateAfterRetiredPreflight() throws Exception {
        final var f = fixture(); final var source = Mockito.spy(f.source); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var calls = new AtomicInteger();
        Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); return call.callRealMethod(); })
                .when(source).createKeep(Mockito.any(), Mockito.eq(f.owner), Mockito.eq(f.first), Mockito.eq(0), Mockito.any());
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); source.retire(); release.countDown();
            Assert.assertTrue(result.get(5, TimeUnit.SECONDS)); Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.events.isEmpty());
            Assert.assertNull(field(f.owner, "inputContextState")); Assert.assertFalse(source.matchesPending(keep(f)));
            Assert.assertEquals(cell(f, false).get("omittedClosed"), 1L);
        } finally { release.countDown(); executor.shutdownNow(); source.retire(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void pausedHandProjectionCannotBlockRetirementOrPublishLateData() throws Exception {
        final var f = fixture(); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var blocking = new AtomicBoolean();
        final Card card = new Card(900005L, f.game) {
            @Override public Game getGame() {
                if (blocking.get()) {
                    entered.countDown();
                    try { Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new IllegalStateException(e); }
                }
                return super.getGame();
            }
        };
        card.setOwner(f.player); card.setController(f.player, 0); f.player.getZone(ZoneType.Hand).add(card); blocking.set(true);
        final var executor = Executors.newSingleThreadExecutor(); final var calls = new AtomicInteger();
        try {
            final var result = executor.submit(() -> f.source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); f.source.retire(); final long remaining = f.owner.inputContextState().remainingWork(); release.countDown();
            Assert.assertTrue(result.get(5, TimeUnit.SECONDS)); Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.events.isEmpty());
            Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); blocking.set(false); executor.shutdownNow(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualStandardNativeMethodsKeepTheirBooleanViewMutationAndSingleSmartQuery() throws Exception {
        final var f = fixture(); final var brain = Mockito.spy(f.owner.getAi()); Mockito.doReturn(false).when(brain).useSmartMulligan();
        final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(f.owner, brain);
        final boolean[] kept = new boolean[1];
        final boolean returned = f.source.keep(f.first, 0, keep(f), () -> kept[0] = f.owner.mulliganKeepHand(f.first, 0));
        Assert.assertEquals(returned, kept[0]); Assert.assertEquals(f.events.get(1).get("result"), Map.of("kind", "KEEP_RESULT", "keep", returned));
        Mockito.verify(brain, Mockito.times(1)).useSmartMulligan(); Mockito.clearInvocations(brain);
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final CardCollectionView[] nativeView = new CardCollectionView[1];
        final var actual = f.source.bottom(hand, 2, bottom(f, hand, 2), () -> nativeView[0] = f.owner.tuckCardsViaMulligan(hand, 2));
        Assert.assertSame(actual, nativeView[0]); Assert.assertEquals(actual.size(), 2); Assert.assertEquals(hand.size(), 2);
        Assert.assertEquals(((List<?>) ((Map<?, ?>) ((Map<?, ?>) f.events.get(2).get("request")).get("hand")).get("value")).size(), 3);
        Mockito.verify(brain, Mockito.times(1)).useSmartMulligan(); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] formats() {
        return new Object[][] {{"Commander", 4, true}, {"Constructed", 16, true},
                {"Constructed", 17, false}, {"Draft", 2, false}};
    }
    @Test(dataProvider = "formats", groups = {"UnitTest", "fast"})
    public void actualFormatAndParticipantBoundariesControlObservationWithoutChangingNativeCall(String type, int players, boolean supported) throws Exception {
        final var f = fixture(GameType.valueOf(type), players); final var calls = new AtomicInteger();
        Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), supported ? 2 : 0);
        if (supported) {
            Assert.assertNotNull(field(f.owner, "inputContextState"));
            Assert.assertEquals(((Map<?, ?>) f.events.get(0).get("procedure")).get("firstMulliganFree"), players > 2);
        } else { Assert.assertNull(field(f.owner, "inputContextState")); }
        close(f);
    }

    @DataProvider public Object[][] unsupportedPerspectives() {
        return new Object[][] {{"TEAM"}, {"VARIANT"}, {"CONTROLLED"}, {"CONTROLLING_OTHER"}, {"FULL"}, {"HYBRID"}, {"REPLACED"}, {"COPY"}};
    }
    @Test(dataProvider = "unsupportedPerspectives", groups = {"UnitTest", "fast"})
    public void unsupportedPerspectiveHasNoStateTicketProjectionOrSourceMessages(String kind) throws Exception {
        final var f = fixture();
        switch (kind) {
            case "TEAM" -> f.first.setTeam(f.player.getTeam());
            case "VARIANT" -> f.game.getRules().addAppliedVariant(GameType.Planechase);
            case "CONTROLLED" -> f.player.addController(1L, f.first, f.first.getController(), false);
            case "CONTROLLING_OTHER" -> f.first.addController(1L, f.player, f.owner, false);
            case "FULL" -> f.owner.getAi().setUseSimulation(AIOption.USE_FULL_SIMULATION);
            case "HYBRID" -> f.owner.getAi().setUseSimulation(AIOption.USE_HYBRID_SIMULATION);
            case "REPLACED" -> f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer()));
            case "COPY" -> f.game.markAsSimulationCopy();
            default -> throw new AssertionError(kind);
        }
        final var calls = new AtomicInteger(); Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
        Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.events.isEmpty()); Assert.assertNull(field(f.owner, "inputContextState")); close(f);
    }

    @DataProvider public Object[][] smartFailures() { return new Object[][] {{"NONE"}, {"SOURCE_RUNTIME"}, {"SOURCE_EXPIRED"}, {"NATIVE_SMART"}}; }
    @Test(dataProvider = "smartFailures", groups = {"UnitTest", "fast"})
    public void nativeSmartCatchOnlyFallsBackForNativeFailureAndNeverReplaysAfterSourceFailure(String kind) throws Exception {
        final var f = fixture(); final var brain = Mockito.spy(f.owner.getAi()); Mockito.doReturn(true).when(brain).useSmartMulligan();
        final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(f.owner, brain);
        Mockito.doReturn(DeckPlan.NONE).when(brain).deckPlan(f.player);
        RuntimeException failure = new IllegalStateException(kind);
        if (kind.equals("SOURCE_EXPIRED")) { final var ctor = AITimeoutTracker.Expired.class.getDeclaredConstructor(); ctor.setAccessible(true); failure = ctor.newInstance(); }
        final var source = Mockito.spy(f.source);
        if (kind.startsWith("SOURCE_")) { Mockito.doThrow(failure).when(source).createKeep(Mockito.any(), Mockito.eq(f.owner), Mockito.eq(f.first), Mockito.eq(0), Mockito.any()); }
        if (kind.equals("NATIVE_SMART")) { Mockito.doThrow(failure).when(brain).deckPlan(f.player); }
        try (final var opening = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            opening.when(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenReturn(false);
            standard.when(() -> ComputerUtil.wantMulligan(f.player, 0)).thenReturn(false);
            Assert.assertEquals(source.keep(f.first, 0, keep(f), () -> f.owner.mulliganKeepHand(f.first, 0)), kind.equals("NATIVE_SMART"));
            Mockito.verify(brain, Mockito.times(1)).useSmartMulligan(); Mockito.verify(brain, Mockito.times(1)).deckPlan(f.player);
            if (kind.equals("NATIVE_SMART")) { standard.verify(() -> ComputerUtil.wantMulligan(f.player, 0), Mockito.times(1)); opening.verifyNoInteractions(); }
            else { standard.verifyNoInteractions(); opening.verify(() -> OpeningHand.keep(Mockito.eq(f.player), Mockito.any(), Mockito.eq(0), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt()), Mockito.times(1)); }
        }
        Assert.assertEquals(f.events.size(), kind.startsWith("SOURCE_") ? 0 : 2);
        if (kind.startsWith("SOURCE_")) { Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertNull(field(f.owner, "inputContextState")); }
        else { Assert.assertNull(f.game.getEventObservationFailure()); }
        source.retire(); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualSmartBottomPreservesNativeResultWithoutCallingStandardPolicyOrMutatingEntry() throws Exception {
        final var f = fixture(); f.game.setStartingPlayer(f.first);
        final var brain = Mockito.spy(f.owner.getAi()); Mockito.doReturn(true).when(brain).useSmartMulligan(); Mockito.doReturn(DeckPlan.NONE).when(brain).deckPlan(f.player);
        final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(f.owner, brain);
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final CardCollectionView[] nativeView = new CardCollectionView[1];
        try (final var opening = Mockito.mockStatic(OpeningHand.class, Mockito.CALLS_REAL_METHODS)) {
            final var result = f.source.bottom(hand, 1, bottom(f, hand, 1), () -> nativeView[0] = f.owner.tuckCardsViaMulligan(hand, 1));
            Assert.assertSame(result, nativeView[0]); Assert.assertEquals(result.size(), 1); Assert.assertEquals(hand.size(), 3);
            opening.verify(() -> OpeningHand.toBottom(f.player, hand, 1, false, DeckPlan.NONE), Mockito.times(1));
        }
        Mockito.verify(brain, Mockito.times(1)).useSmartMulligan(); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] preparationRevocations() { return new Object[][] {{"RECORDING"}, {"CONTROLLER"}, {"DELEGATION"}}; }
    @Test(dataProvider = "preparationRevocations", groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void restoredAuthorityCannotRebindPausedOldPreparationButFreshQuestionCanUseOriginalState(String kind) throws Exception {
        final var f = fixture(); final var source = Mockito.spy(f.source); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); return call.callRealMethod(); })
                .when(source).createKeep(Mockito.any(), Mockito.eq(f.owner), Mockito.eq(f.first), Mockito.eq(0), Mockito.any());
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> source.keep(f.first, 0, keep(f), () -> true)); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            switch (kind) {
                case "RECORDING" -> { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); }
                case "CONTROLLER" -> { f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer())); f.player.dangerouslySetController(f.owner); }
                case "DELEGATION" -> { f.player.addController(99L, f.first, f.first.getController(), false); f.player.removeController(99L, false); }
                default -> throw new AssertionError(kind);
            }
            release.countDown(); Assert.assertTrue(result.get(5, TimeUnit.SECONDS)); Assert.assertTrue(f.events.isEmpty()); Assert.assertNull(field(f.owner, "inputContextState"));
            final var fresh = keep(f); Assert.assertTrue(source.keep(f.first, 0, fresh, () -> true)); Assert.assertTrue(source.matchesPending(fresh));
            Assert.assertEquals(((Map<?, ?>) f.events.get(0).get("admission")).get("ordinal"), 1L);
        } finally { release.countDown(); executor.shutdownNow(); source.retire(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void retirementDuringNativeCallbackPreservesReturnAndReleasesFrameWithoutLateTerminal() throws Exception {
        final var f = fixture(); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var executor = Executors.newSingleThreadExecutor();
        try {
            final var request = keep(f); final var result = executor.submit(() -> f.source.keep(f.first, 0, request, () -> {
                entered.countDown(); try { Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new IllegalStateException(e); } return true;
            }));
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); final var frame = field(f.source, "pending"); final var capture = field(frame, "capture");
            f.source.retire(); final long remaining = f.owner.inputContextState().remainingWork(); release.countDown(); Assert.assertTrue(result.get(5, TimeUnit.SECONDS));
            Assert.assertEquals(f.events.size(), 1); Assert.assertFalse(f.source.matchesPending(request)); Assert.assertNull(field(f.source, "pending"));
            for (String name : List.of("request", "requestIdentity", "entryBindings", "owner", "game", "state")) { Assert.assertNull(field(capture, name)); }
            Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nextIndependentNativeQuestionRetiresFinishedFrameWithoutInventingEngineSuccess() throws Exception {
        final var f = fixture(); final var old = keep(f); Assert.assertTrue(f.source.keep(f.first, 0, old, () -> true));
        final var oldCapture = field(field(f.source, "pending"), "capture"); final var fresh = keep(f);
        Assert.assertFalse(f.source.keep(f.first, 0, fresh, () -> false)); Assert.assertFalse(f.source.matchesPending(old)); Assert.assertTrue(f.source.matchesPending(fresh));
        Assert.assertEquals(f.events.size(), 4); Assert.assertNotEquals(f.events.get(0).get("choiceId"), f.events.get(2).get("choiceId"));
        Assert.assertEquals(((Map<?, ?>) f.events.get(2).get("admission")).get("ordinal"), 2L);
        for (String name : List.of("request", "requestIdentity", "entryBindings", "owner", "game", "state")) { Assert.assertNull(field(oldCapture, name)); }
        close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void legacyAccountingCannotSilentlyAcceptSourceFreeMulliganFrames() throws Exception {
        final var f = fixture(); Assert.expectThrows(IllegalArgumentException.class, () -> new AiMulliganObservation(f.owner, new AiObservationAccounting()));
        Assert.assertNull(field(f.owner, "inputContextState")); Assert.assertTrue(f.events.isEmpty()); close(f);
    }

    @Test(dataProvider = "preparationRevocations", groups = {"UnitTest", "fast"})
    public void authorityRestorationDuringNativeCallbackCannotPublishOldTerminalOrResumeItsAssociation(String kind) throws Exception {
        final var f = fixture(); final var request = keep(f); final var calls = new AtomicInteger();
        Assert.assertTrue(f.source.keep(f.first, 0, request, () -> {
            calls.incrementAndGet();
            switch (kind) {
                case "RECORDING" -> { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); }
                case "CONTROLLER" -> { f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer())); f.player.dangerouslySetController(f.owner); }
                case "DELEGATION" -> { f.player.addController(99L, f.first, f.first.getController(), false); f.player.removeController(99L, false); }
                default -> throw new AssertionError(kind);
            }
            return true;
        }));
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(f.events.size(), 1); Assert.assertFalse(f.source.matchesPending(request));
        final var state = f.owner.inputContextState(); final long remaining = state.remainingWork(); Assert.assertEquals(cell(f, false).get("terminalAttempts"), 0L);
        final var fresh = keep(f); Assert.assertFalse(f.source.keep(f.first, 0, fresh, () -> false)); Assert.assertTrue(f.source.matchesPending(fresh));
        Assert.assertSame(f.owner.inputContextState(), state); Assert.assertTrue(state.remainingWork() < remaining);
        Assert.assertEquals(((Map<?, ?>) f.events.get(1).get("admission")).get("ordinal"), 2L); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] planningOutcomes() {
        return new Object[][] {{false, "RETURN"}, {false, "RUNTIME"}, {false, "ERROR"}, {false, "MISSING_START"}, {false, "RETIRED"},
                {true, "RETURN"}, {true, "RUNTIME"}, {true, "ERROR"}, {true, "MISSING_START"}, {true, "RETIRED"}};
    }
    @Test(dataProvider = "planningOutcomes", groups = {"UnitTest", "fast"})
    public void nativePlanningChildrenRunOnceWithoutMetadataStateOrPseudoChoicesAndCleanupRestoresOrdinaryRecording(boolean batch, String outcome) throws Exception {
        final var f = fixture(); final var accounting = PlayerControllerAi.class.getDeclaredField("observationAccounting"); accounting.setAccessible(true); accounting.set(f.owner, f.ledger);
        final var ability = addCardToZone("Lightning Bolt", f.player, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(f.player);
        final var borrowed = Mockito.spy(ability); final var childCalls = new AtomicInteger(); final var parentCalls = new AtomicInteger();
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final var failure = new IllegalStateException("native planning failure"); final var error = new AssertionError("native planning error");
        if (outcome.equals("MISSING_START")) { f.game.failStatus = "STARTED"; f.game.failure = new IllegalStateException("start publisher"); }
        final Runnable nativeBody = () -> {
            parentCalls.incrementAndGet(); if (outcome.equals("RETIRED")) { f.source.retire(); }
            final long remaining = f.owner.inputContextState().remainingWork();
            Assert.assertEquals(AiChoiceRecorder.observeInput(f.player, borrowed, "NUMBER_SELECTION", null, "CONTROLLER_NUMBER_RANGE", "BEFORE_SELECTOR",
                    () -> { throw new AssertionError("Hypothetical options traversed"); }, () -> { childCalls.incrementAndGet(); return 3; },
                    value -> { throw new AssertionError("Hypothetical result projected"); }), Integer.valueOf(3));
            Mockito.verifyNoInteractions(borrowed); Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining);
            if (outcome.equals("RUNTIME")) { throw failure; } if (outcome.equals("ERROR")) { throw error; }
        };
        final Runnable operation = () -> {
            if (batch) { Assert.assertSame(f.source.bottom(hand, 0, bottom(f, hand, 0), () -> { nativeBody.run(); return hand; }), hand); }
            else { Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> { nativeBody.run(); return true; })); }
        };
        try {
            if (outcome.equals("RUNTIME")) { Assert.assertSame(Assert.expectThrows(IllegalStateException.class, operation::run), failure); }
            else if (outcome.equals("ERROR")) { Assert.assertSame(Assert.expectThrows(AssertionError.class, operation::run), error); }
            else { operation.run(); }
            Assert.assertEquals(parentCalls.get(), 1); Assert.assertEquals(childCalls.get(), 1); Assert.assertFalse(AiPlanningSuppression.active());
            // Existing primitive suppression refuses before child boundary/ability classification.
            final var childCell = (Map<?, ?>) ((Map<?, ?>) f.ledger.snapshot().get("boundaries")).get("UNCLASSIFIED");
            Assert.assertEquals(childCell.get("entered"), 1L); Assert.assertEquals(childCell.get("omittedUnsupported"), 1L); Assert.assertEquals(childCell.get("prepared"), 0L);
            Assert.assertEquals(f.events.size(), outcome.equals("MISSING_START") ? 0 : outcome.equals("RETIRED") ? 1 : 2);
            f.game.failStatus = null; final var ordinary = new ArrayList<AiChoiceEvent>();
            f.game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice) { ordinary.add(choice); } });
            Assert.assertEquals(AiNumberChoiceRecorder.range(f.player, ability, "CONTROLLER_NUMBER_RANGE", 0, 9, () -> 3), Integer.valueOf(3));
            Assert.assertEquals(ordinary.size(), 2, "Native marker leaked into the next actual choice");
        } finally { AiPlanningSuppression.restore(false); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void preexistingPlanningRestrictionCannotCreateAFreshMulliganQuestionOrLoseItsOuterMarker() throws Exception {
        final var f = fixture(); final boolean previous = AiPlanningSuppression.enter(true); final var calls = new AtomicInteger();
        try {
            Assert.assertTrue(f.source.keep(f.first, 0, keep(f), () -> { calls.incrementAndGet(); return true; }));
            Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.events.isEmpty()); Assert.assertNull(field(f.owner, "inputContextState")); Assert.assertTrue(AiPlanningSuppression.active());
        } finally { AiPlanningSuppression.restore(previous); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void plainUnsupportedCallbackPreservesUnmarkedNativeScope() throws Exception {
        final var f = fixture(); Assert.assertFalse(AiPlanningSuppression.active());
        Assert.assertTrue(f.source.keep(f.first, 0, null, () -> { Assert.assertFalse(AiPlanningSuppression.active()); return true; }));
        Assert.assertFalse(AiPlanningSuppression.active()); Assert.assertNull(field(f.owner, "inputContextState")); close(f);
    }
}
