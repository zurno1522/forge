package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.spellability.LandAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;

/** Count actual answered questions only within one controller call. */
public class LandQuestions extends FlatMcTestBase {
    private static final ThreadLocal<LandQuestions> current = new ThreadLocal<>();
    private final IdentityHashMap<Card, Boolean> answers = new IdentityHashMap<>();
    private int planner, fallback;

    static boolean answer(Card land, boolean planning, boolean value) {
        var study = current.get();
        if (study != null) {
            var old = study.answers.put(land, value);
            if (old != null) { Assert.assertEquals(value, old.booleanValue(), "changed within choice"); }
            if (planning) { study.planner++; } else { study.fallback++; }
        }
        return value;
    }

    @Test
    public void actualLandChoiceBeforeAndAfterForest() throws Exception {
        boolean stock = Boolean.getBoolean("study.stock");
        Assert.assertEquals(AiController.class.getProtectionDomain().getCodeSource().getLocation().equals(
                LandQuestions.class.getProtectionDomain().getCodeSource().getLocation()), !stock);
        var saved = MyRandom.getRandom();
        try {
            for (int n = 2; n <= 4; n++) {
                AiCache.clear();
                MyRandom.setRandom(new Random(7300 + n));
                game = initAndCreateGame(false, 4);
                ai = game.getPlayers().get(1);
                opp = game.getPlayers().get(0);
                brain().setUseSimulation(null);
                at(PhaseType.MAIN1, ai);
                setTurn(5);
                for (var player : game.getPlayers()) { put("Forest", 12, player, ZoneType.Library); }
                put("Grizzly Bears", ai, ZoneType.Hand);
                var lands = new CardCollection();
                for (String name : List.of("Hinterland Harbor", "Forest", "Island", "Forest").subList(0, n)) {
                    lands.add(put(name, ai, ZoneType.Hand));
                }
                check(lands, false, stock);
                put("Forest", ai, ZoneType.Battlefield);
                check(lands, true, stock);
                game.closeEventObservations();
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }

    private void check(CardCollection lands, boolean forest, boolean stock) throws Exception {
        game.getAction().checkStateEffects(true);
        AiCache.clear();
        var choose = AiController.class.getDeclaredMethod("chooseBestLandToPlay", CardCollection.class);
        var tapped = AiController.class.getDeclaredMethod("landEntersTapped", Card.class);
        choose.setAccessible(true);
        tapped.setAccessible(true);
        answers.clear();
        planner = fallback = 0;
        Card result;
        current.set(this);
        try {
            result = (Card) choose.invoke(brain(), new CardCollection(lands));
        } finally {
            current.remove();
        }
        long next = MyRandom.getRandom().nextLong();
        Assert.assertTrue(lands.contains(result));
        int mask = 0;
        for (int i = 0; i < lands.size(); i++) {
            Card land = lands.get(i);
            Assert.assertTrue(land.isInZone(ZoneType.Hand));
            boolean value = (boolean) tapped.invoke(brain(), land);
            Assert.assertEquals(value, i == 0 && !forest, land.getName());
            if (!stock) { Assert.assertEquals(answers.get(land), Boolean.valueOf(value)); }
            if (value) { mask |= 1 << i; }
        }
        System.out.printf("LAND %d %b %d %d %d %d %d %d%n",
                lands.size(), forest, lands.indexOf(result), mask, next, planner, fallback, answers.size());
        if (!stock) { Assert.assertTrue(planner >= lands.size()); }
        if (Boolean.getBoolean("study.reuse")) { Assert.assertEquals(planner + fallback, lands.size()); }
    }

    @Test
    public void selectedLandActuallyEntersAndConsumesOnePlay() throws Exception {
        var saved = MyRandom.getRandom();
        try {
            for (int scenario = 0; scenario < 3; scenario++) {
                AiCache.clear();
                MyRandom.setRandom(new Random(7390 + scenario));
                game = initAndCreateGame(false, 4);
                ai = game.getPlayers().get(1);
                opp = game.getPlayers().get(0);
                brain().setUseSimulation(null);
                at(PhaseType.MAIN1, ai);
                setTurn(5);
                for (var p : game.getPlayers()) { put("Forest", 12, p, ZoneType.Library); }
                if (scenario == 1) { put("Forest", ai, ZoneType.Battlefield); }
                put(scenario == 2 ? "Raging Goblin" : "Grizzly Bears", ai, ZoneType.Hand);
                var names = scenario == 2 ? List.of("Island", "Mountain")
                        : List.of("Hinterland Harbor", "Forest", "Island", "Forest");
                var lands = new CardCollection();
                for (String name : names) { lands.add(put(name, ai, ZoneType.Hand)); }
                game.getAction().checkStateEffects(true);
                var choose = AiController.class.getDeclaredMethod("chooseBestLandToPlay", CardCollection.class);
                choose.setAccessible(true);
                for (Card card : lands) { Assert.assertTrue(ai.canPlayLand(card, false, null)); }
                var selected = (Card) choose.invoke(brain(), new CardCollection(lands));
                int index = lands.indexOf(selected);
                Assert.assertEquals(index, scenario == 2 ? 1 : 0, "land selection");
                var play = new LandAbility(selected, selected.getCurrentState());
                play.setActivatingPlayer(ai);
                Assert.assertTrue(play.canPlay());
                Assert.assertEquals(ai.getLandsPlayedThisTurn(), 0);
                play.resolve();
                var entered = game.findById(selected.getId());
                Assert.assertTrue(entered.isInZone(ZoneType.Battlefield));
                Assert.assertSame(entered.getController(), ai);
                Assert.assertEquals(entered.isTapped(), scenario == 0);
                Assert.assertEquals(ai.getLandsPlayedThisTurn(), 1);
                Assert.assertFalse(ai.canPlayLand(lands.get(1 - index), false, null));
                System.out.printf("ENTRY %d %d %b %d%n", scenario, index, entered.isTapped(),
                        MyRandom.getRandom().nextLong());
                game.closeEventObservations();
            }
        } finally {
            MyRandom.setRandom(saved);
            AiCache.clear();
        }
    }
}
