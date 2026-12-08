package forge.ai;

import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.game.Game;
import forge.game.GameStage;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.mulligan.AbstractMulligan;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;
import forge.game.mulligan.MulliganService;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Actual standard controller selection, including its existing mutable input-view contract. */
public class AiMulliganStandardBottomTest extends AITest {
    private record Fixture(Game game, Player player, PlayerControllerAi ai, AiController brain,
                           CardCollection original, CardCollection input) { }

    private Fixture fixture(int lands, int spells, int starting) throws Exception {
        final Game game = initAndCreateGame();
        game.setAge(GameStage.Mulligan);
        game.setStartingPlayer(game.getPlayers().get(0));
        final Player player = game.getPlayers().get(1);
        player.setStartingHandSize(starting);
        for (int i = 0; i < lands; i++) { addCardToZone("Forest", player, ZoneType.Hand); }
        for (int i = 0; i < spells; i++) {
            addCardToZone(i % 2 == 0 ? "Llanowar Elves" : "Grizzly Bears", player, ZoneType.Hand);
        }
        final PlayerControllerAi ai = (PlayerControllerAi) player.getController();
        final AiController brain = Mockito.spy(ai.getAi());
        final var brains = PlayerControllerAi.class.getDeclaredField("brains");
        brains.setAccessible(true);
        brains.set(ai, brain);
        Mockito.doReturn(false).when(brain).useSmartMulligan();
        final CardCollection original = new CardCollection(player.getCardsIn(ZoneType.Hand));
        return new Fixture(game, player, ai, brain, original, new CardCollection(original));
    }

    @DataProvider
    public Object[][] hands() {
        // Explicit expected compositions: the flooded cases must discard lands until the
        // existing kept-hand preference is met, without subtracting earlier picks twice.
        return new Object[][] {
                {5, 2, 7, 3, 3}, {5, 2, 7, 4, 4}, {4, 3, 7, 2, 2},
                {6, 1, 7, 4, 4}, {15, 5, 20, 10, 10},
                {5, 2, 7, 0, 0}, {5, 2, 7, 1, 1},
                {4, 2, 7, 1, 1}, {4, 1, 7, 1, 1}, {5, 2, 7, 7, 5},
                {0, 7, 7, 3, 0}, {7, 0, 7, 3, 3}, {0, 0, 7, 0, 0}
        };
    }

    private void assertBatch(Fixture f, CardCollectionView selected, int count, int expectedLands) {
        Assert.assertEquals(selected.size(), count);
        final Set<Card> unique = Collections.newSetFromMap(new IdentityHashMap<>());
        int lands = 0;
        for (Card card : selected) {
            Assert.assertTrue(unique.add(card), "Repeated native card reference");
            Assert.assertTrue(f.original.stream().anyMatch(original -> original == card), "Foreign card reference");
            if (card.isLand()) { lands++; }
        }
        Assert.assertEquals(lands, expectedLands, "Actual selected land composition");
        final CardCollection kept = new CardCollection(f.original);
        kept.removeAll(selected);
        Assert.assertEquals(kept.size(), f.original.size() - count);
        Assert.assertEquals(kept.stream().filter(Card::isLand).count(),
                f.original.stream().filter(Card::isLand).count() - expectedLands);
        Assert.assertEquals(f.player.getCardsIn(ZoneType.Hand).size(), f.original.size());
        for (Card card : f.original) {
            Assert.assertTrue(f.player.getCardsIn(ZoneType.Hand).stream().anyMatch(actual -> actual == card));
            final boolean remains = !unique.contains(card) || card == selected.getLast();
            Assert.assertEquals(f.input.stream().anyMatch(actual -> actual == card), remains,
                    "The input view removes preceding picks on the next iteration");
        }
        Assert.assertEquals(f.input.size(), f.original.size() - Math.max(0, count - 1));
        Mockito.verify(f.brain, Mockito.times(1)).useSmartMulligan();
    }

    @Test(dataProvider = "hands", groups = {"UnitTest", "fast"})
    public void standardBottomCountsTheRemainingLandsAndReturnsOriginalDistinctCards(
            int lands, int spells, int starting, int count, int expectedLands) throws Exception {
        final Fixture f = fixture(lands, spells, starting);
        try { assertBatch(f, f.ai.tuckCardsViaMulligan(f.input, count), count, expectedLands); }
        finally { f.game.closeEventObservations(); }
    }

    private List<?> refs(Map<?, ?> field) {
        Assert.assertEquals(field.get("coverage"), "COMPLETE");
        return (List<?>) field.get("value");
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeBatchTraceFreezesTheOriginalHandBeforeMutationAndRecordsTheActualSelection() throws Exception {
        final Fixture f = fixture(5, 2, 7);
        final MulliganService service = new MulliganService(f.game.getPlayers().get(0));
        final var initialize = MulliganService.class.getDeclaredMethod("initializeMulligans");
        initialize.setAccessible(true);
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(MulliganRule.London); initialize.invoke(service); }
        finally { StaticData.instance().setMulliganRule(previous); }
        final var rules = MulliganService.class.getDeclaredField("mulligans");
        rules.setAccessible(true);
        final AbstractMulligan rule = ((List<AbstractMulligan>) rules.get(service)).stream()
                .filter(r -> r.getPlayer() == f.player).findFirst().orElseThrow();
        final var counter = AbstractMulligan.class.getDeclaredField("timesMulliganed");
        counter.setAccessible(true);
        counter.set(rule, 3);
        final var snapshot = AbstractMulligan.class.getDeclaredMethod("observationProcedure");
        snapshot.setAccessible(true);
        final var request = new MulliganDecisionRequest(MulliganDecisionRequest.Kind.BOTTOM,
                MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM,
                (MulliganProcedure) snapshot.invoke(rule), f.player, 3, f.input);
        final List<Map<String, Object>> events = new ArrayList<>();
        f.ai.configureMulliganCapture();
        f.game.observeEventEmission(event -> {
            if (event instanceof AiChoiceEvent choice) { events.add(choice.data()); }
        });
        f.game.setRecordAiDecisions(true);
        try {
            final var selected = f.ai.tuckCardsViaMulliganWithContext(f.input, 3, request);
            assertBatch(f, selected, 3, 3);
            Assert.assertEquals(events.stream().map(e -> e.get("status")).toList(),
                    List.of("STARTED", "EVIDENCE", "COMPLETED"));
            final var start = events.get(0);
            final var terminal = events.get(2);
            Assert.assertEquals(terminal.get("choiceId"), start.get("choiceId"));
            final List<?> hand = refs((Map<?, ?>) ((Map<?, ?>) start.get("request")).get("hand"));
            Assert.assertEquals(hand, f.original.stream()
                    .map(c -> Map.of("type", "CARD", "id", c.getId())).toList());
            final var result = (Map<?, ?>) terminal.get("result");
            Assert.assertEquals(result.get("kind"), "BATCH");
            Assert.assertEquals(refs((Map<?, ?>) result.get("items")), selected.stream()
                    .map(c -> Map.of("type", "CARD", "id", c.getId())).toList());
            Assert.assertEquals(terminal.get("policyPath"), "STANDARD");
            Assert.assertNull(f.game.getEventObservationFailure());
        } finally { f.ai.retireMulliganCapture(); f.game.closeEventObservations(); }
    }
}
