package forge.game.mulligan;

import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.AITest;
import forge.ai.AiChoiceEvent;
import forge.ai.AiController;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameStage;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.event.GameEventStartingHandFinalized;
import forge.game.event.GameEventScry;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

/** Actual service/rule calls and legacy policies, including received views before native mutation. */
public class MulliganContextIngressTest extends AITest {
    private static class Policy extends PlayerControllerForTests {
        final List<MulliganDecisionRequest> requests = new ArrayList<>();
        final List<Integer> entrySizes = new ArrayList<>();
        final List<String> order;
        final Player subject;
        int keepCalls, bottomCalls, rejectKeeps;
        Throwable failure;
        boolean cancel, mutate = true;
        Runnable onKeep = () -> { };
        CardCollectionView lastHand, returned;

        Policy(Game game, Player player, List<String> order) {
            super(game, player, player.getLobbyPlayer());
            this.order = order;
            this.subject = player;
        }
        @Override public boolean mulliganKeepHandWithContext(Player first, int count, MulliganDecisionRequest request) {
            requests.add(request);
            if (request != null) {
                Assert.assertSame(request.chooser(), player);
                Assert.assertSame(request.procedure().subject(), player);
                Assert.assertSame(request.procedure().firstPlayer(), first);
                Assert.assertEquals(request.cardsToReturn(), count);
                Assert.assertNull(request.hand());
                entrySizes.add(player.getCardsIn(ZoneType.Hand).size());
            }
            return super.mulliganKeepHandWithContext(first, count, request);
        }
        @Override public boolean mulliganKeepHand(Player first, int count) {
            keepCalls++;
            order.add("keep:" + count);
            fail();
            onKeep.run();
            if (cancel) {
                for (Player p : player.getGame().getPlayers()) { p.intentionalDraw(); }
                player.getGame().setGameOver(GameEndReason.Draw);
            }
            return keepCalls > rejectKeeps;
        }
        @Override public CardCollectionView tuckCardsViaMulliganWithContext(CardCollectionView hand, int count,
                MulliganDecisionRequest request) {
            requests.add(request);
            if (request != null) {
                Assert.assertSame(request.hand(), hand);
                Assert.assertSame(request.chooser(), player);
                Assert.assertEquals(request.cardsToReturn(), count);
                entrySizes.add(hand.size());
            }
            return super.tuckCardsViaMulliganWithContext(hand, count, request);
        }
        @Override public CardCollectionView tuckCardsViaMulligan(CardCollectionView hand, int count) {
            bottomCalls++;
            order.add("bottom:" + count);
            lastHand = hand;
            fail();
            final CardCollection result = new CardCollection();
            for (int i = 0; i < count; i++) { result.add(hand.get(i)); }
            if (mutate) { hand.removeAll(result); }
            returned = result;
            return returned;
        }
        private void fail() {
            if (failure instanceof RuntimeException r) { throw r; }
            if (failure instanceof Error e) { throw e; }
        }
    }

    private Game game(boolean free) {
        final Game game = free ? initAndCreateThreePlayerGame() : initAndCreateGame();
        game.setAge(GameStage.Mulligan);
        for (Player p : game.getPlayers()) {
            for (int i = 0; i < 7; i++) { addCardToZone("Forest", p, ZoneType.Hand); }
            fillLibrary(p, 40);
        }
        return game;
    }
    private List<Policy> install(Game game, List<String> order) {
        final List<Policy> policies = new ArrayList<>();
        for (Player p : game.getPlayers()) {
            final Policy policy = new Policy(game, p, order);
            p.dangerouslySetController(policy);
            policies.add(policy);
        }
        return policies;
    }
    private void perform(Game game, Player first, MulliganRule rule) {
        final MulliganRule previous = StaticData.instance().getMulliganRule();
        try {
            StaticData.instance().setMulliganRule(rule);
            new MulliganService(first).perform();
        } finally {
            StaticData.instance().setMulliganRule(previous);
        }
    }
    private static void run(MulliganService service) throws Throwable {
        final var method = MulliganService.class.getDeclaredMethod("runPlayerMulligans");
        method.setAccessible(true);
        try { method.invoke(service); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
    }

    @DataProvider public Object[][] rules() {
        final List<Object[]> cases = new ArrayList<>();
        for (MulliganRule rule : MulliganRule.values()) {
            for (boolean free : List.of(false, true)) { cases.add(new Object[] {rule, free}); }
        }
        return cases.toArray(Object[][]::new);
    }
    @Test(dataProvider = "rules", groups = {"UnitTest", "fast"})
    public void actualAllRuleServiceCarriesEffectiveRuleRolesAndFreeFlagWithoutChangingFinalization(
            MulliganRule rule, boolean free) {
        final Game game = game(free);
        final List<String> order = new ArrayList<>();
        final List<Policy> policies = install(game, order);
        final Player first = game.getPlayers().get(1);
        game.observeEventEmission(event -> {
            if (event instanceof GameEventStartingHandFinalized finalized) {
                order.add("final:" + finalized.player().getId());
                Assert.assertEquals(finalized.handSize(), 7);
            }
        });
        perform(game, first, rule);
        Assert.assertEquals(policies.stream().mapToInt(p -> p.requests.size()).sum(), policies.size());
        Assert.assertEquals(order.get(0), rule == MulliganRule.Houston ? "bottom:3" : "keep:0");
        for (Policy policy : policies) {
            final var request = policy.requests.get(0);
            Assert.assertEquals(request.procedure().rule(), rule);
            Assert.assertEquals(request.procedure().ruleInstance().getClass().getSimpleName(), rule.name() + "Mulligan");
            Assert.assertSame(request.procedure().firstPlayer(), first);
            Assert.assertEquals(request.procedure().firstMulliganFree(), free);
            Assert.assertEquals(request.procedure().timesMulliganed(), 0);
            Assert.assertEquals(request.kind(), rule == MulliganRule.Houston ? MulliganDecisionRequest.Kind.BOTTOM : MulliganDecisionRequest.Kind.KEEP);
            Assert.assertEquals(request.origin(), rule == MulliganRule.Houston ? MulliganDecisionRequest.Origin.HOUSTON_KEEP_BOTTOM : MulliganDecisionRequest.Origin.SERVICE_KEEP);
            Assert.assertEquals(policy.keepCalls, rule == MulliganRule.Houston ? 0 : 1);
            Assert.assertEquals(policy.bottomCalls, rule == MulliganRule.Houston ? 1 : 0);
            Assert.assertEquals(policy.entrySizes, List.of(rule == MulliganRule.Houston ? 10 : 7));
            Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), 7);
        }
        final List<String> finals = order.stream().filter(s -> s.startsWith("final:")).toList();
        final List<String> expected = new ArrayList<>();
        for (int i = 1; i <= policies.size(); i++) {
            expected.add("final:" + game.getPlayers().get(i % policies.size()).getId());
        }
        Assert.assertEquals(finals, expected);
        Assert.assertTrue(order.indexOf(finals.get(0)) >= policies.size());
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void londonTwoPaidRedrawsKeepRawTuckTotalAfterBottomAndSnapshotCounterDoesNotChange() {
        final Game game = game(false);
        final var policies = install(game, new ArrayList<>());
        final Policy policy = policies.get(1);
        policy.rejectKeeps = 2;
        perform(game, game.getPlayers().get(1), MulliganRule.London);
        Assert.assertEquals(policy.requests.stream().map(MulliganDecisionRequest::cardsToReturn).toList(), List.of(0, 1, 1, 2, 2));
        Assert.assertEquals(policy.requests.stream().map(r -> r.procedure().timesMulliganed()).toList(), List.of(0, 1, 1, 2, 2));
        Assert.assertEquals(policy.entrySizes, List.of(7, 7, 6, 7, 5));
        Assert.assertEquals(policy.keepCalls, 3);
        Assert.assertEquals(policy.bottomCalls, 2);
        Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), 5);
        final var first = policy.requests.get(0);
        final var last = policy.requests.get(4);
        Assert.assertSame(first.procedure().ruleInstance(), last.procedure().ruleInstance());
        Assert.assertNotSame(first, last);
        Assert.assertEquals(first.procedure().timesMulliganed(), 0, "Entry cannot read the later mutable rule counter");
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void londonFreeRedrawStillAsksActualZeroBottomAndKeepsSeparateQuestionIdentity() {
        final Game game = game(true);
        final var policy = install(game, new ArrayList<>()).get(1);
        policy.rejectKeeps = 1;
        perform(game, game.getPlayers().get(1), MulliganRule.London);
        Assert.assertEquals(policy.requests.stream().map(MulliganDecisionRequest::cardsToReturn).toList(), List.of(0, 0, 0));
        Assert.assertEquals(policy.requests.stream().map(r -> r.procedure().timesMulliganed()).toList(), List.of(0, 1, 1));
        Assert.assertEquals(policy.requests.get(1).kind(), MulliganDecisionRequest.Kind.BOTTOM);
        Assert.assertEquals(policy.requests.get(1).origin(), MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM);
        Assert.assertEquals(policy.entrySizes, List.of(7, 7, 7));
        Assert.assertEquals(policy.bottomCalls, 1);
        Assert.assertEquals(policy.returned.size(), 0);
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void questionMetadataUsesInstantiatedRuleRatherThanLaterGlobalConfiguration() {
        final Game game = game(false);
        final var policies = install(game, new ArrayList<>());
        policies.get(1).onKeep = () -> StaticData.instance().setMulliganRule(MulliganRule.Houston);
        perform(game, game.getPlayers().get(1), MulliganRule.London);
        for (Policy policy : policies) {
            Assert.assertEquals(policy.keepCalls, 1);
            Assert.assertEquals(policy.bottomCalls, 0);
            Assert.assertEquals(policy.requests.get(0).procedure().rule(), MulliganRule.London);
            Assert.assertEquals(policy.requests.get(0).procedure().ruleInstance().getClass(), LondonMulligan.class);
        }
        game.closeEventObservations();
    }

    private static final class CountingRule extends AbstractMulligan {
        final List<String> order;
        final boolean allowed;
        int checks, counts;
        CountingRule(Player player, List<String> order, boolean allowed) {
            super(player, false);
            this.order = order;
            this.allowed = allowed;
        }
        @Override public boolean canMulligan() { checks++; order.add("can"); return allowed; }
        @Override public int tuckCardsDuringMulligan() { counts++; order.add("count"); return -7; }
        @Override public int handSizeAfterNextMulligan() { throw new AssertionError("No redraw expected"); }
        @Override public void keep() { order.add("applied"); super.keep(); }
    }
    @DataProvider public Object[][] flags() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "flags", groups = {"UnitTest", "fast"})
    public void serviceShortCircuitKeepsExactReceiverAndCountOrderWithoutCustomRuleProvenance(boolean allowed) throws Throwable {
        final Game game = game(false);
        final Player original = game.getPlayers().get(1);
        final Player player = Mockito.spy(original);
        final List<String> order = new ArrayList<>();
        final Policy policy = new Policy(game, original, order);
        Mockito.doAnswer(call -> { order.add("controller"); return policy; }).when(player).getController();
        final var rule = new CountingRule(player, order, allowed);
        final var service = new MulliganService(original);
        service.mulligans.add(rule);
        run(service);
        Assert.assertEquals(rule.checks, 1);
        Assert.assertEquals(rule.counts, allowed ? 1 : 0);
        Assert.assertEquals(policy.keepCalls, allowed ? 1 : 0);
        Assert.assertEquals(order, allowed ? List.of("can", "controller", "count", "keep:-7", "applied") : List.of("can", "applied"));
        Assert.assertEquals(policy.requests, allowed ? java.util.Arrays.asList((MulliganDecisionRequest) null) : List.of());
        Assert.assertNull(rule.observationProcedure());
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void cancelledNativeKeepStillPrecedesOriginalPostMulliganFinalization() {
        final Game game = game(false);
        final List<String> order = new ArrayList<>();
        final var policies = install(game, order);
        policies.get(1).cancel = true;
        game.observeEventEmission(event -> {
            if (event instanceof GameEventStartingHandFinalized) { order.add("final"); }
        });
        perform(game, game.getPlayers().get(1), MulliganRule.London);
        Assert.assertTrue(game.isGameOver());
        Assert.assertEquals(policies.get(1).keepCalls, 1);
        Assert.assertEquals(policies.get(0).keepCalls, 0);
        Assert.assertFalse(policies.get(1).requests.get(0).procedure().ruleInstance().hasKept());
        Assert.assertEquals(order, List.of("keep:0", "final", "final"));
        game.closeEventObservations();
    }

    @DataProvider public Object[][] shrinkingRules() {
        return new Object[][] {{MulliganRule.Original}, {MulliganRule.Paris}, {MulliganRule.Vancouver}, {MulliganRule.London}};
    }
    @Test(dataProvider = "shrinkingRules", groups = {"UnitTest", "fast"})
    public void actualPaidRedrawRetainsOriginalForcedOrShrinkingProcedureAndLaterVancouverScry(MulliganRule rule) {
        final Game game = game(false);
        final List<String> order = new ArrayList<>();
        final Policy policy = install(game, order).get(1);
        policy.rejectKeeps = 1;
        game.observeEventEmission(event -> {
            if (event instanceof GameEventStartingHandFinalized finalized) { order.add("final:" + finalized.player().getId()); }
            if (event instanceof GameEventScry) { order.add("scry"); }
        });
        perform(game, game.getPlayers().get(1), rule);
        Assert.assertEquals(policy.keepCalls, rule == MulliganRule.Original ? 1 : 2);
        Assert.assertEquals(policy.bottomCalls, rule == MulliganRule.London ? 1 : 0);
        Assert.assertEquals(policy.subject.getCardsIn(ZoneType.Hand).size(), rule == MulliganRule.Original ? 7 : 6);
        if (rule == MulliganRule.Paris || rule == MulliganRule.Vancouver) {
            Assert.assertEquals(policy.requests.stream().map(MulliganDecisionRequest::cardsToReturn).toList(), List.of(0, 0));
            Assert.assertEquals(policy.entrySizes, List.of(7, 6));
        }
        Assert.assertEquals(order.stream().filter("scry"::equals).count(), rule == MulliganRule.Vancouver ? 1L : 0L);
        if (rule == MulliganRule.Vancouver) {
            Assert.assertTrue(order.indexOf("scry") > order.indexOf("final:" + policy.subject.getId()));
        }
        game.closeEventObservations();
    }

    @DataProvider public Object[][] nativeFailures() {
        return new Object[][] {{false, false}, {false, true}, {true, false}, {true, true}};
    }
    @Test(dataProvider = "nativeFailures", groups = {"UnitTest", "fast"})
    public void realServiceAndBottomRulePropagateOriginalNativeThrowableWithoutPostFinalization(boolean bottom, boolean error) {
        final Game game = game(false);
        final List<String> order = new ArrayList<>();
        final var policies = install(game, order);
        final var failure = error ? new AssertionError("native mulligan") : new IllegalStateException("native mulligan");
        policies.get(1).failure = failure;
        game.observeEventEmission(event -> {
            if (event instanceof GameEventStartingHandFinalized) { order.add("unexpected-final"); }
        });
        Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> perform(game, game.getPlayers().get(1),
                bottom ? MulliganRule.Houston : MulliganRule.London)), failure);
        Assert.assertEquals(order, List.of(bottom ? "bottom:3" : "keep:0"));
        Assert.assertEquals(policies.get(0).requests.size(), 0);
        Assert.assertEquals(policies.get(1).requests.size(), 1);
        Assert.assertNull(game.getEventObservationFailure());
        game.closeEventObservations();
    }

    private static class LegacyAi extends PlayerControllerAi {
        int keeps, bottoms;
        Throwable failure;
        CardCollectionView returned;
        LegacyAi(Game game, Player player) { super(game, player, player.getLobbyPlayer()); }
        @Override public boolean mulliganKeepHand(Player first, int count) {
            keeps++;
            fail();
            return false;
        }
        @Override public CardCollectionView tuckCardsViaMulligan(CardCollectionView hand, int count) {
            bottoms++;
            hand.removeAll(List.of(hand.getFirst()));
            fail();
            return returned;
        }
        private void fail() {
            if (failure instanceof RuntimeException r) { throw r; }
            if (failure instanceof Error e) { throw e; }
        }
    }
    @DataProvider public Object[][] dispatchCases() {
        final List<Object[]> cases = new ArrayList<>();
        for (boolean ai : List.of(false, true)) {
            for (String result : List.of("NULL", "EMPTY", "VIEW", "RUNTIME", "ERROR")) { cases.add(new Object[] {ai, result}); }
        }
        return cases.toArray(Object[][]::new);
    }
    @Test(dataProvider = "dispatchCases", groups = {"UnitTest", "fast"})
    public void inheritedContextEntriesPreserveBaseAndUnknownAiVirtualCallsMutationAliasesAndFailures(boolean ai, String kind) {
        final Game game = game(false);
        final Player player = game.getPlayers().get(1);
        final CardCollection hand = new CardCollection(player.getCardsIn(ZoneType.Hand));
        final Card removed = hand.getFirst();
        final CardCollectionView result = kind.equals("NULL") ? null : kind.equals("EMPTY") ? new CardCollection() : hand;
        final Throwable failure = kind.equals("RUNTIME") ? new IllegalArgumentException("native") : kind.equals("ERROR") ? new AssertionError("native") : null;
        final LegacyAi legacy = new LegacyAi(game, player);
        legacy.returned = result;
        legacy.failure = failure;
        final int[] base = new int[2];
        final var controller = new PlayerControllerForTests(game, player, player.getLobbyPlayer()) {
            @Override public boolean mulliganKeepHand(Player first, int count) {
                base[0]++;
                if (failure instanceof RuntimeException r) { throw r; }
                if (failure instanceof Error e) { throw e; }
                return false;
            }
            @Override public CardCollectionView tuckCardsViaMulligan(CardCollectionView offered, int count) {
                base[1]++;
                offered.removeAll(List.of(offered.getFirst()));
                if (failure instanceof RuntimeException r) { throw r; }
                if (failure instanceof Error e) { throw e; }
                return result;
            }
        };
        final var receiver = ai ? legacy : controller;
        final var foreignMetadata = new MulliganDecisionRequest(null, null, null, null, Integer.MIN_VALUE, null);
        if (failure == null) {
            Assert.assertFalse(receiver.mulliganKeepHandWithContext(player, -2, null));
            Assert.assertSame(receiver.tuckCardsViaMulliganWithContext(hand, 1, foreignMetadata), result);
        } else {
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> receiver.mulliganKeepHandWithContext(player, -2, null)), failure);
            Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> receiver.tuckCardsViaMulliganWithContext(hand, 1, foreignMetadata)), failure);
        }
        Assert.assertFalse(hand.contains(removed));
        Assert.assertEquals(ai ? legacy.keeps : base[0], 1);
        Assert.assertEquals(ai ? legacy.bottoms : base[1], 1);
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void plainRuleBottomCannotBorrowServiceMetadataAndCarrierConstructionDoesNotReadNativeObjects() {
        final Game game = game(false);
        final Player player = game.getPlayers().get(1);
        final var policy = install(game, new ArrayList<>()).get(1);
        final var london = new LondonMulligan(player, true);
        london.mulliganDraw();
        Assert.assertEquals(policy.bottomCalls, 1);
        Assert.assertNull(policy.requests.get(0));
        final Player unread = Mockito.mock(Player.class);
        final CardCollectionView unreadHand = Mockito.mock(CardCollectionView.class);
        final AbstractMulligan unreadRule = Mockito.mock(AbstractMulligan.class);
        final var procedure = new MulliganProcedure(null, unreadRule, unread, unread, true, Integer.MIN_VALUE);
        final var request = new MulliganDecisionRequest(null, null, procedure, unread, Integer.MAX_VALUE, unreadHand);
        Assert.assertSame(request.hand(), unreadHand);
        Assert.assertSame(request.procedure(), procedure);
        Assert.assertNotSame(request.identity(), new MulliganDecisionRequest(null, null, procedure, unread, Integer.MAX_VALUE, unreadHand).identity());
        Assert.assertEquals(request.identity().getClass().getDeclaredFields().length, 0);
        Assert.assertEquals(procedure.timesMulliganed(), Integer.MIN_VALUE);
        Mockito.verifyNoInteractions(unread, unreadHand, unreadRule);
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exactNativeInheritedIngressKeepsStandardPolicyAndDoesNotActivateMulliganRecords() throws Exception {
        final Game game = game(false);
        final Player player = game.getPlayers().get(1);
        final var owner = (PlayerControllerAi) player.getController();
        final AiController brain = Mockito.spy(owner.getAi());
        Mockito.doReturn(false).when(brain).useSmartMulligan();
        final var field = PlayerControllerAi.class.getDeclaredField("brains");
        field.setAccessible(true);
        field.set(owner, brain);
        final List<AiChoiceEvent> choices = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice) { choices.add(choice); } });
        game.setRecordAiDecisions(true);
        final var rule = new LondonMulligan(player, false);
        rule.initializeObservation(MulliganRule.London, game.getPlayers().get(0));
        final var keep = rule.observationRequest(MulliganDecisionRequest.Kind.KEEP, MulliganDecisionRequest.Origin.SERVICE_KEEP, 0, null);
        Assert.assertEquals(owner.mulliganKeepHandWithContext(game.getPlayers().get(0), 0, keep), owner.mulliganKeepHand(game.getPlayers().get(0), 0));
        final CardCollection plainHand = new CardCollection(player.getCardsIn(ZoneType.Hand));
        final CardCollection contextHand = new CardCollection(plainHand);
        final var bottom = rule.observationRequest(MulliganDecisionRequest.Kind.BOTTOM, MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM, 3, contextHand);
        final CardCollectionView plain = owner.tuckCardsViaMulligan(plainHand, 3);
        final CardCollectionView actual = owner.tuckCardsViaMulliganWithContext(contextHand, 3, bottom);
        Assert.assertEquals(new ArrayList<>(actual), new ArrayList<>(plain));
        Assert.assertEquals(new ArrayList<>(contextHand), new ArrayList<>(plainHand));
        Assert.assertEquals(actual.size(), 3);
        Assert.assertTrue(choices.stream().noneMatch(e -> Integer.valueOf(2).equals(e.data().get("choiceSchemaVersion"))));
        Assert.assertNull(game.getEventObservationFailure());
        game.closeEventObservations();
    }
}
