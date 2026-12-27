package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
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
    }
}
