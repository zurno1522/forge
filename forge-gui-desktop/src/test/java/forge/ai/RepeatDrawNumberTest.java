package forge.ai;

import forge.game.Game;
import forge.game.ability.effects.ChooseNumberEffect;
import forge.game.ability.effects.RepeatEffect;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Random;

/** Actual Trade Secrets repeat-count policy; two cards per repeat, never an OptionalDraw amount. */
public class RepeatDrawNumberTest extends AITest {
    private record Fixture(Game game, Player chooser, PlayerControllerAi controller, SpellAbility number) { }
    private Fixture fixture(int library, int hand) {
        final Game game = initAndCreateGame(); final Player chooser = game.getPlayers().get(1), caster = game.getPlayers().get(0);
        for (int i = 0; i < library; i++) { addCardToZone("Island", chooser, ZoneType.Library); }
        for (int i = 0; i < hand; i++) { addCardToZone("Forest", chooser, ZoneType.Hand); }
        final var card = addCardToZone("Trade Secrets", caster, ZoneType.Hand); final var root = card.getFirstSpellAbility(); root.setActivatingPlayer(caster); root.getTargets().add(chooser);
        SpellAbility number = root;
        while (number != null && !"RepeatDraw".equals(number.getParam("AILogic"))) { number = number.getSubAbility(); }
        Assert.assertNotNull(number); Assert.assertEquals(number.getSubAbility().getApi(), forge.game.ability.ApiType.Repeat);
        return new Fixture(game, chooser, (PlayerControllerAi) chooser.getController(), number);
    }
    private static class Jitter extends Random {
        final int value; int calls;
        Jitter(int value) { this.value = value; }
        // MyRandom's existing counting wrapper takes the top 31 bits before nextInt(3).
        @Override public int nextInt() { calls++; return value * 2; }
    }
    private int choose(Fixture f, int min, int max, int jitter) {
        final var previous = MyRandom.getRandom(); final var rng = new Jitter(jitter);
        try {
            MyRandom.setRandom(rng); final long before = MyRandom.callCount();
            final int chosen = f.controller.chooseNumber(f.number, "repeat", min, max);
            Assert.assertEquals(rng.calls, 1); Assert.assertEquals(MyRandom.callCount() - before, 1L); return chosen;
        } finally { MyRandom.setRandom(previous); }
    }
    @DataProvider public Object[][] finite() {
        return new Object[][] {
            {7,1,40,0,99,0,3}, {7,1,40,0,99,1,3}, {7,1,40,0,99,2,4},
            {7,0,40,0,2,0,2}, {7,10,40,3,5,0,3}, {7,0,4,0,99,2,2},
            {7,0,3,0,99,2,1}, {7,0,1,0,99,2,0}, {7,0,0,0,99,0,0},
            {Integer.MAX_VALUE,0,20,0,99,2,10}, {Integer.MIN_VALUE,1,20,0,99,0,0},
            {-2,4,40,0,99,2,0}, {7,0,1,3,5,0,3}, {7,0,40,2,2,0,2}
        };
    }
    @Test(dataProvider = "finite", groups = {"UnitTest", "fast"})
    public void finiteTwoCardJitterPreservesSafeChoicesButHonorsRangeLibraryAndWideArithmetic(int maximum, int hand, int library, int min, int max, int jitter, int expected) {
        final var f = fixture(library, hand); f.chooser.setMaxHandSize(maximum);
        Assert.assertFalse(f.game.isRecordingAiDecisions()); Assert.assertEquals(choose(f, min, max, jitter), expected);
        Assert.assertEquals(f.chooser.getCardsIn(ZoneType.Hand).size(), hand); Assert.assertEquals(f.chooser.getCardsIn(ZoneType.Library).size(), library);
    }
    @DataProvider public Object[][] unlimited() { return new Object[][] {{0}, {1}, {2}}; }
    @Test(dataProvider = "unlimited", groups = {"UnitTest", "fast"})
    public void unlimitedHandIgnoresInactiveMaximumAndHandCountWithoutExtraRng(int jitter) {
        final var f = fixture(21, 10); f.chooser.setUnlimitedHandSize(true);
        for (int inactive : new int[] {7, -2, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            f.chooser.setMaxHandSize(inactive); Assert.assertEquals(choose(f, 0, 99, jitter), 10);
            Assert.assertEquals(choose(f, 0, 3, jitter), 3);
        }
    }
    @Test(groups = {"UnitTest", "fast"})
    public void actualChooseNumberAndRepeatEffectsStoreRepetitionsAndDrawTwoCardsEach() {
        final var f = fixture(7, 3); f.chooser.setUnlimitedHandSize(true); f.chooser.setMaxHandSize(-2);
        final var previous = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(41231)); new ChooseNumberEffect().resolve(f.number);
            Assert.assertEquals(f.number.getHostCard().getChosenNumber(), 3);
            new RepeatEffect().resolve(f.number.getSubAbility());
            Assert.assertEquals(f.chooser.getCardsIn(ZoneType.Hand).size(), 9); Assert.assertEquals(f.chooser.getCardsIn(ZoneType.Library).size(), 1); Assert.assertFalse(f.game.isGameOver());
        } finally { MyRandom.setRandom(previous); }
    }
}
