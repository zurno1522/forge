package forge.ai;

import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.GameStage;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardCopyService;
import forge.game.mulligan.AbstractMulligan;
import forge.game.mulligan.LondonMulligan;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;
import forge.game.mulligan.MulliganService;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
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

/** Actual original owners and service-initialized native rules; capture remains inactive outside this unit. */
public class AiMulliganCaptureTest extends AITest {
    private record Fixture(Game game, Player player, Player first, PlayerControllerAi owner,
                           AbstractMulligan rule, MulliganProcedure procedure) { }
    private Object field(Object object, String name) throws Exception {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try { final var f = type.getDeclaredField(name); f.setAccessible(true); return f.get(object); }
            catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(name);
    }
    private Fixture fixture(MulliganRule rule, int cards) throws Exception {
        final var participants = List.of(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("first", null)),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("chooser", null)));
        final var rules = new GameRules(GameType.Constructed);
        final var game = new Game(participants, rules, new Match(rules, participants, "Mulligan source unit"));
        game.setAge(GameStage.Mulligan);
        final Player player = game.getPlayers().get(1), first = game.getPlayers().get(0);
        for (int i = 0; i < cards; i++) { addCardToZone("Forest", player, ZoneType.Hand); }
        for (Player p : game.getPlayers()) { fillLibrary(p, 20); }
        final var service = new MulliganService(first);
        final var initialize = MulliganService.class.getDeclaredMethod("initializeMulligans"); initialize.setAccessible(true);
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(rule); initialize.invoke(service); }
        finally { StaticData.instance().setMulliganRule(previous); }
        final AbstractMulligan nativeRule = ((List<AbstractMulligan>) field(service, "mulligans")).stream().filter(r -> r.getPlayer() == player).findFirst().orElseThrow();
        final var snapshot = AbstractMulligan.class.getDeclaredMethod("observationProcedure"); snapshot.setAccessible(true);
        return new Fixture(game, player, first, (PlayerControllerAi) player.getController(), nativeRule, (MulliganProcedure) snapshot.invoke(nativeRule));
    }
    private MulliganDecisionRequest keep(Fixture f) {
        return new MulliganDecisionRequest(MulliganDecisionRequest.Kind.KEEP, MulliganDecisionRequest.Origin.SERVICE_KEEP, f.procedure, f.player, 0, null);
    }
    private MulliganDecisionRequest bottom(Fixture f, CardCollectionView hand, int count) {
        return new MulliganDecisionRequest(MulliganDecisionRequest.Kind.BOTTOM,
                f.procedure.rule() == MulliganRule.Houston ? MulliganDecisionRequest.Origin.HOUSTON_KEEP_BOTTOM : MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM,
                f.procedure, f.player, count, hand);
    }
    private AiMulliganCapture beginKeep(Fixture f) { return AiMulliganCapture.beginKeep(f.owner, f.first, 0, keep(f)); }
    private AiMulliganCapture beginBottom(Fixture f) {
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand));
        return AiMulliganCapture.beginBottom(f.owner, hand, 0, bottom(f, hand, 0));
    }
    private List<?> refs(Map<?, ?> projection) { return (List<?>) projection.get("value"); }
    private void close(Fixture f, AiMulliganCapture capture) { if (capture != null) { capture.retire(); } f.game.closeEventObservations(); }

    @DataProvider public Object[][] keepRules() { return new Object[][] {{MulliganRule.Original}, {MulliganRule.Paris}, {MulliganRule.Vancouver}, {MulliganRule.London}}; }
    @Test(dataProvider = "keepRules", groups = {"UnitTest", "fast"})
    public void builtInKeepUsesSourceFreeStageActualRolesAndOneOriginalAdmission(MulliganRule rule) throws Exception {
        final var f = fixture(rule, 2); Assert.assertNull(field(f.owner, "inputContextState"));
        f.game.setRecordAiDecisions(true); final var capture = beginKeep(f);
        Assert.assertNotNull(capture); Assert.assertEquals(capture.admission().get("ordinal"), 1L);
        Assert.assertNull(f.game.getPhaseHandler().getPhase()); Assert.assertEquals(f.game.getPhaseHandler().getTurn(), 0);
        Assert.assertEquals(capture.entry().get("value"), Map.of("gameStage", "Mulligan"));
        Assert.assertEquals(capture.procedure(), Map.of("rule", rule.name(), "firstMulliganFree", false, "timesMulliganed", 0, "firstPlayerId", f.first.getId()));
        final var before = capture.hand(); Assert.assertEquals(before.get("coverage"), "COMPLETE"); Assert.assertEquals(refs(before).size(), 2);
        final long remaining = f.owner.inputContextState().remainingWork();
        addCardToZone("Island", f.player, ZoneType.Hand);
        Assert.assertSame(capture.hand(), before, "Later native hand changes repaired the entry");
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining);
        Assert.assertEquals(capture.remainingWork(), AiMulliganCapture.MAX_WORK - (128000L - remaining));
        close(f, capture);
    }

    @DataProvider public Object[][] bottomRules() { return new Object[][] {{MulliganRule.London}, {MulliganRule.Houston}}; }
    @Test(dataProvider = "bottomRules", groups = {"UnitTest", "fast"})
    public void actualReceivedBottomViewIsFrozenBeforeMutationAndResultKeepsRawDuplicatesAndOutsideHand(MulliganRule rule) throws Exception {
        final var f = fixture(rule, 3); f.game.setRecordAiDecisions(true);
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final Card selected = hand.getFirst();
        final var request = bottom(f, hand, 2); final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 2, request);
        Assert.assertNotNull(capture); Assert.assertTrue(capture.matches(request));
        Assert.assertFalse(capture.matches(bottom(f, hand, 2)), "Equal metadata is not the same engine question");
        final var entry = capture.hand(); final int before = refs(entry).size(); hand.remove(selected);
        final var outside = addCardToZone("Island", f.player, ZoneType.Battlefield);
        final List<Card> nativeSequence = List.of(selected, selected, outside);
        final var nativeResult = new CardCollection() {
            @Override public Iterator<Card> iterator() { return nativeSequence.iterator(); }
        };
        final var result = capture.batchResult(nativeResult);
        Assert.assertEquals(result.get("kind"), "BATCH");
        Assert.assertEquals(refs((Map<?, ?>) result.get("items")), List.of(Map.of("type", "CARD", "id", selected.getId()), Map.of("type", "CARD", "id", selected.getId()), Map.of("type", "CARD", "id", outside.getId())));
        Assert.assertSame(nativeSequence.get(0), nativeSequence.get(1)); Assert.assertEquals(hand.size(), before - 1);
        Assert.assertSame(capture.hand(), entry); Assert.assertEquals(refs(entry).size(), before);
        close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualEmptyHandAndNullOrEmptyNativeBatchRemainDistinct() throws Exception {
        final var f = fixture(MulliganRule.London, 0); f.game.setRecordAiDecisions(true);
        final var empty = new CardCollection();
        final var capture = AiMulliganCapture.beginBottom(f.owner, empty, 0, bottom(f, empty, 0));
        Assert.assertEquals(capture.hand().get("coverage"), "COMPLETE"); Assert.assertEquals(refs(capture.hand()), List.of());
        Assert.assertEquals(capture.batchResult(null), Map.of("kind", "NULL_BATCH"));
        final var next = AiMulliganCapture.beginBottom(f.owner, empty, 0, bottom(f, empty, 0));
        final var result = next.batchResult(empty);
        Assert.assertEquals(result.get("kind"), "BATCH");
        Assert.assertEquals(((Map<?, ?>) result.get("items")).get("coverage"), "COMPLETE");
        Assert.assertEquals(refs((Map<?, ?>) result.get("items")), List.of());
        next.retire(); close(f, capture);
    }

    @DataProvider public Object[][] unsupported() {
        return new Object[][] {{"OFF"}, {"NULL"}, {"WRONG_COUNT"}, {"WRONG_FIRST"}, {"WRONG_VIEW"}, {"FOREIGN"}, {"PLAIN_RULE"}, {"STALE_METADATA"}, {"CUSTOM_RULE"}, {"CONTROL"}, {"PLAY"}, {"COPY"}, {"CUSTOM_OWNER"}};
    }
    @Test(dataProvider = "unsupported", groups = {"UnitTest", "fast"})
    public void unsupportedIngressConsumesNoStateTicketOrHandTraversal(String kind) throws Exception {
        final var f = fixture(MulliganRule.London, 1); var request = keep(f); var owner = f.owner;
        if (!kind.equals("OFF")) { f.game.setRecordAiDecisions(true); }
        if (kind.equals("NULL")) { request = null; }
        if (kind.equals("WRONG_COUNT")) { request = new MulliganDecisionRequest(request.kind(), request.origin(), f.procedure, f.player, 1, null); }
        if (kind.equals("WRONG_FIRST")) { request = new MulliganDecisionRequest(request.kind(), request.origin(), new MulliganProcedure(MulliganRule.London, f.rule, f.player, f.player, false, 0), f.player, 0, null); }
        if (kind.equals("WRONG_VIEW")) { request = new MulliganDecisionRequest(request.kind(), request.origin(), f.procedure, f.player, 0, new CardCollection()); }
        if (kind.equals("FOREIGN")) {
            final var other = fixture(MulliganRule.London, 0);
            request = new MulliganDecisionRequest(request.kind(), request.origin(), new MulliganProcedure(MulliganRule.London, other.rule, f.player, f.first, false, 0), f.player, 0, null);
            other.game.closeEventObservations();
        }
        if (kind.equals("PLAIN_RULE") || kind.equals("CUSTOM_RULE")) {
            final var rule = kind.equals("PLAIN_RULE") ? new LondonMulligan(f.player, false) : new LondonMulligan(f.player, false) { };
            request = new MulliganDecisionRequest(request.kind(), request.origin(), new MulliganProcedure(MulliganRule.London, rule, f.player, f.first, false, 0), f.player, 0, null);
        }
        if (kind.equals("STALE_METADATA")) { request = new MulliganDecisionRequest(request.kind(), request.origin(), new MulliganProcedure(MulliganRule.London, f.rule, f.player, f.first, false, 1), f.player, 0, null); }
        if (kind.equals("CONTROL")) { f.player.addController(1L, f.first, f.first.getController(), false); }
        if (kind.equals("PLAY")) { f.game.setAge(GameStage.Play); }
        if (kind.equals("COPY")) { f.game.markAsSimulationCopy(); }
        if (kind.equals("CUSTOM_OWNER")) { owner = new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer()) { }; f.player.dangerouslySetController(owner); }
        Assert.assertNull(AiMulliganCapture.beginKeep(owner, f.first, 0, request));
        Assert.assertNull(field(f.owner, "inputContextState"));
        close(f, null);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exactCapNeedsPrefixAndLocalThenSharedBudgetsCannotReset() throws Exception {
        final var f = fixture(MulliganRule.London, 65); f.game.setRecordAiDecisions(true);
        final var capture = beginBottom(f); final var hand = capture.hand();
        Assert.assertEquals(hand.get("coverage"), "PREFIX"); Assert.assertEquals(hand.get("reason"), "PREFIX_LIMIT"); Assert.assertEquals(refs(hand).size(), 64);
        final var result = capture.batchResult(new CardCollection(f.player.getCardsIn(ZoneType.Hand)));
        Assert.assertEquals(((Map<?, ?>) result.get("items")).get("reason"), "QUESTION_LIMIT");
        Assert.assertEquals(capture.remainingWork(), 0);
        final var state = f.owner.inputContextState(); final long remaining = state.remainingWork();
        capture.entry(); Assert.assertEquals(state.remainingWork(), remaining);
        final var allowance = (AtomicLong) field(state, "remaining"); allowance.set(2);
        final var next = beginKeep(f); Assert.assertEquals(next.admission().get("ordinal"), 2L);
        Assert.assertEquals(next.hand().get("reason"), "BUDGET_EXHAUSTED"); Assert.assertEquals(allowance.get(), 0);
        next.retire(); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sampledAdmissionDoesNotReadAnyReceivedViewOrTakeAnExitTicket() throws Exception {
        final var f = fixture(MulliganRule.London, 0);
        long seed = 0;
        while (new AiInputAdmission(AiInputCaptureConfig.hashFour(seed), f.player.getId()).next().get("status").equals("ADMITTED")) { seed++; }
        f.owner.configureInputCapture(AiInputCaptureConfig.hashFour(seed)); f.game.setRecordAiDecisions(true);
        final AtomicInteger reads = new AtomicInteger();
        final CardCollection hand = new CardCollection() { @Override public Iterator<Card> iterator() { reads.incrementAndGet(); throw new AssertionError("Sampled view read"); } };
        final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 0, bottom(f, hand, 0));
        Assert.assertEquals(capture.admission().get("status"), "SAMPLED_OUT");
        Assert.assertEquals(capture.hand().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(((Map<?, ?>) capture.batchResult(hand).get("items")).get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(reads.get(), 0); Assert.assertEquals(capture.remainingWork(), AiMulliganCapture.MAX_WORK);
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), 128000L);
        close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void foreignAndLkiResultBindingsStopAtHonestPrefixWithoutResolvingWholeGameOrRepairingResult() throws Exception {
        final var f = fixture(MulliganRule.London, 1); final var other = fixture(MulliganRule.London, 1);
        f.game.setRecordAiDecisions(true); final var selected = f.player.getCardsIn(ZoneType.Hand).getFirst();
        for (Card bad : java.util.Arrays.asList(other.player.getCardsIn(ZoneType.Hand).getFirst(), CardCopyService.getLKICopy(selected), null)) {
            final var capture = beginBottom(f); final List<Card> nativeSequence = java.util.Arrays.asList(selected, bad);
            final var returned = new CardCollection() { @Override public Iterator<Card> iterator() { return nativeSequence.iterator(); } };
            final var projection = (Map<?, ?>) capture.batchResult(returned).get("items");
            Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "UNBOUND_REFERENCE"); Assert.assertEquals(refs(projection).size(), 1);
            Assert.assertSame(nativeSequence.get(1), bad); capture.retire();
        }
        Assert.assertNull(f.game.getEventObservationFailure()); close(f, null); other.game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void callbackClosureAndRetirementDoNotReopenQuestionOrLoseSeparateEngineIdentity() throws Exception {
        final var f = fixture(MulliganRule.London, 1); f.game.setRecordAiDecisions(true); final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand)); final var request = bottom(f, hand, 0);
        final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 0, request); capture.hand();
        final long remaining = f.owner.inputContextState().remainingWork();
        capture.finishCallback(); Assert.assertTrue(capture.open()); Assert.assertTrue(capture.matches(request));
        Assert.assertNull(field(capture, "request"), "Pending engine association retained the whole native hand request");
        Assert.assertSame(field(capture, "requestIdentity"), request.identity());
        Assert.assertEquals(request.identity().getClass().getDeclaredFields().length, 0, "Identity retained a request/engine back-reference");
        Assert.assertFalse(capture.matches(bottom(f, hand, 0)), "Equal-valued later question borrowed the pending association");
        Assert.assertNull(field(capture, "entryBindings"), "Pending engine association retained callback-only card bindings");
        Assert.assertEquals(capture.hand().get("reason"), "CLOSED"); Assert.assertEquals(capture.entry().get("reason"), "CLOSED");
        Assert.assertEquals(((Map<?, ?>) capture.batchResult(new CardCollection()).get("items")).get("reason"), "CLOSED");
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining);
        capture.retire(); Assert.assertFalse(capture.matches(request));
        for (String name : List.of("owner", "brain", "game", "request", "requestIdentity", "state", "frozenHand", "entryBindings")) { Assert.assertNull(field(capture, name)); }
        close(f, capture);
    }

    @DataProvider public Object[][] cutoffs() {
        return new Object[][] {{"RECORDING"}, {"CONTROLLER"}, {"DELEGATION"}, {"STAGE"}, {"INTERRUPTION"}};
    }
    @Test(dataProvider = "cutoffs", groups = {"UnitTest", "fast"})
    public void originalAuthorityStageAndInterruptionCutoffsCannotResumeOptionalReads(String kind) throws Exception {
        final var f = fixture(MulliganRule.London, 1); f.game.setRecordAiDecisions(true); final var capture = beginBottom(f);
        final var state = f.owner.inputContextState(); final long remaining = state.remainingWork();
        if (kind.equals("RECORDING")) { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); }
        if (kind.equals("CONTROLLER")) {
            f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer()));
            f.player.dangerouslySetController(f.owner);
        }
        if (kind.equals("DELEGATION")) { f.player.addController(99L, f.first, f.first.getController(), false); f.player.removeController(99L, false); }
        if (kind.equals("STAGE")) { f.game.setAge(GameStage.Play); }
        if (kind.equals("INTERRUPTION")) { Thread.currentThread().interrupt(); }
        try {
            Assert.assertEquals(capture.hand().get("reason"), kind.equals("INTERRUPTION") ? "INTERRUPTED" : "CLOSED");
            Thread.interrupted();
            if (kind.equals("STAGE")) { f.game.setAge(GameStage.Mulligan); }
            Assert.assertEquals(((Map<?, ?>) capture.batchResult(new CardCollection()).get("items")).get("reason"), kind.equals("INTERRUPTION") ? "INTERRUPTED" : "CLOSED");
            Assert.assertEquals(state.remainingWork(), remaining); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { Thread.interrupted(); close(f, capture); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exactSixtyFourItemViewStopsWithoutAnAdditionalExhaustionProbe() throws Exception {
        final var f = fixture(MulliganRule.London, 64); final var reads = new AtomicInteger();
        final var nativeCards = new ArrayList<>(f.player.getCardsIn(ZoneType.Hand));
        final var hand = new CardCollection() {
            @Override public Iterator<Card> iterator() {
                final Iterator<Card> actual = nativeCards.iterator();
                return new Iterator<>() {
                    @Override public boolean hasNext() {
                        if (reads.incrementAndGet() > 64) { throw new AssertionError("Read past exact item cap"); }
                        return actual.hasNext();
                    }
                    @Override public Card next() { return actual.next(); }
                };
            }
        };
        f.game.setRecordAiDecisions(true); final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 64, bottom(f, hand, 64));
        final var projection = capture.hand();
        Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "PREFIX_LIMIT");
        Assert.assertEquals(refs(projection).size(), 64); Assert.assertEquals(reads.get(), 64);
        Assert.assertEquals(((Map<?, ?>) field(capture, "entryBindings")).size(), 64);
        close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalIteratorFailureRetainsBoundedPrefixAndHealthWithoutRetryingMutatedView() throws Exception {
        final var f = fixture(MulliganRule.London, 2); final var calls = new AtomicInteger();
        final Card first = f.player.getCardsIn(ZoneType.Hand).getFirst(); final var failure = new IllegalStateException("optional next");
        final var hand = new CardCollection() {
            @Override public Iterator<Card> iterator() {
                return new Iterator<>() {
                    @Override public boolean hasNext() { return true; }
                    @Override public Card next() { if (calls.incrementAndGet() == 1) { return first; } throw failure; }
                };
            }
        };
        f.game.setRecordAiDecisions(true); final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 1, bottom(f, hand, 1));
        final var projection = capture.hand();
        Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "CAPTURE_FAILED");
        Assert.assertEquals(refs(projection).size(), 1); Assert.assertSame(f.game.getEventObservationFailure(), failure);
        final long remaining = f.owner.inputContextState().remainingWork();
        Assert.assertSame(capture.hand(), projection); Assert.assertEquals(calls.get(), 2);
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeSignedCountAndCounterAreTransportedWithoutNormalizationOrRuleRecalculation() throws Exception {
        final var f = fixture(MulliganRule.London, 1);
        final var counter = AbstractMulligan.class.getDeclaredField("timesMulliganed"); counter.setAccessible(true); counter.setInt(f.rule, Integer.MIN_VALUE);
        final var procedure = new MulliganProcedure(MulliganRule.London, f.rule, f.player, f.first, false, Integer.MIN_VALUE);
        final var request = new MulliganDecisionRequest(MulliganDecisionRequest.Kind.KEEP, MulliganDecisionRequest.Origin.SERVICE_KEEP, procedure, f.player, Integer.MIN_VALUE, null);
        f.game.setRecordAiDecisions(true);
        final var capture = AiMulliganCapture.beginKeep(f.owner, f.first, Integer.MIN_VALUE, request);
        Assert.assertNotNull(capture); Assert.assertEquals(capture.cardsToReturn(), Integer.MIN_VALUE);
        Assert.assertEquals(capture.procedure().get("timesMulliganed"), Integer.MIN_VALUE);
        Assert.assertEquals(capture.hand().get("coverage"), "COMPLETE"); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void noopsDoNotRevokeCurrentNativeQuestion() throws Exception {
        final var f = fixture(MulliganRule.London, 1); f.game.setRecordAiDecisions(true); final var capture = beginKeep(f);
        f.game.setRecordAiDecisions(true); f.player.dangerouslySetController(f.owner); f.player.removeController(404L, false);
        Assert.assertTrue(capture.open()); Assert.assertEquals(capture.hand().get("coverage"), "COMPLETE"); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void foreignThreadAndWrongFamilyCannotConsumeNativeSnapshotClaimsOrReadAnotherView() throws Exception {
        final var f = fixture(MulliganRule.London, 1); f.game.setRecordAiDecisions(true); final var capture = beginBottom(f);
        final var poison = new CardCollection() {
            @Override public Iterator<Card> iterator() { throw new AssertionError("Unowned view traversed"); }
        };
        final var state = f.owner.inputContextState(); final long remaining = state.remainingWork();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> {
                Assert.assertEquals(capture.hand().get("reason"), "UNSUPPORTED");
                Assert.assertEquals(capture.entry().get("reason"), "UNSUPPORTED");
                Assert.assertEquals(((Map<?, ?>) capture.batchResult(poison).get("items")).get("reason"), "UNSUPPORTED");
            }).get(5, TimeUnit.SECONDS);
            Assert.assertEquals(state.remainingWork(), remaining);
            Assert.assertEquals(capture.hand().get("coverage"), "COMPLETE", "Unowned caller consumed entry claim");
            Assert.assertEquals(((Map<?, ?>) capture.batchResult(new CardCollection()).get("items")).get("coverage"), "COMPLETE", "Unowned caller consumed result claim");
            final var keep = beginKeep(f); final long after = state.remainingWork();
            Assert.assertEquals(((Map<?, ?>) keep.batchResult(poison).get("items")).get("reason"), "UNSUPPORTED");
            Assert.assertEquals(state.remainingWork(), after); keep.retire();
            Assert.assertNull(f.game.getEventObservationFailure());
        } finally { executor.shutdownNow(); close(f, capture); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sameNativeIdOnAnotherObjectCannotBorrowReceivedHandMembership() throws Exception {
        final var f = fixture(MulliganRule.London, 1); f.game.setRecordAiDecisions(true); final var capture = beginBottom(f);
        final Card original = f.player.getCardsIn(ZoneType.Hand).getFirst();
        Assert.assertEquals(capture.hand().get("coverage"), "COMPLETE");
        final Card alias = new Card(original.getId(), f.game); alias.setOwner(f.player); alias.setController(f.player, 0);
        Assert.assertFalse(alias.isLKI()); Assert.assertNotSame(alias, original); Assert.assertEquals(alias.getId(), original.getId());
        final var result = (Map<?, ?>) capture.batchResult(new CardCollection(alias)).get("items");
        Assert.assertEquals(result.get("coverage"), "PREFIX"); Assert.assertEquals(result.get("reason"), "UNBOUND_REFERENCE");
        Assert.assertEquals(refs(result).size(), 0); Assert.assertNull(f.game.getEventObservationFailure()); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeResultCannotBeFollowedByALateEntrySnapshotAfterMutation() throws Exception {
        final var f = fixture(MulliganRule.London, 2); f.game.setRecordAiDecisions(true);
        final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand));
        final var capture = AiMulliganCapture.beginBottom(f.owner, hand, 1, bottom(f, hand, 1));
        capture.batchResult(new CardCollection(hand.getFirst())); hand.clear();
        final long remaining = f.owner.inputContextState().remainingWork();
        Assert.assertEquals(capture.hand().get("reason"), "CLOSED");
        Assert.assertEquals(f.owner.inputContextState().remainingWork(), remaining, "Late entry traversed a mutated native view");
        close(f, capture);
    }

    @DataProvider public Object[][] blocked() { return new Object[][] {{false, false}, {false, true}, {true, false}, {true, true}}; }
    @Test(dataProvider = "blocked", groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void blockedResultGetterCannotPublishDataWorkOrHealthAfterRetirementOrRestoredAuthority(boolean restore, boolean fail) throws Exception {
        final var f = fixture(MulliganRule.London, 0);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var blocking = new AtomicBoolean();
        final var failure = new IllegalStateException("late optional identity");
        final Card card = new Card(900003L, f.game) {
            @Override public Game getGame() {
                if (blocking.get()) {
                    entered.countDown();
                    try { if (!release.await(5, TimeUnit.SECONDS)) { throw new AssertionError("Missing test release"); } }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException(interrupted); }
                    if (fail) { throw failure; }
                }
                return super.getGame();
            }
        };
        card.setOwner(f.player); card.setController(f.player, 0);
        f.game.setRecordAiDecisions(true); blocking.set(true);
        final var active = new java.util.concurrent.atomic.AtomicReference<AiMulliganCapture>();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> {
                final var capture = beginBottom(f); active.set(capture);
                return capture.batchResult(new CardCollection(card));
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            final var state = f.owner.inputContextState();
            if (restore) { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); }
            else { active.get().retire(); }
            final long remaining = state.remainingWork(); release.countDown();
            Assert.assertEquals(((Map<?, ?>) result.get(5, TimeUnit.SECONDS).get("items")).get("reason"), "CLOSED");
            Assert.assertEquals(state.remainingWork(), remaining); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); blocking.set(false); executor.shutdownNow(); close(f, active.get()); }
    }
}
