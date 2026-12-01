package forge.ai;

import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Native numeric policy regressions, independent of decision recording or a learned pilot. */
public class OptionalDrawNumberTest extends AITest {
    private record Fixture(Player ai, AiController controller, SpellAbility ability) { }
    private Fixture fixture(int library, int hand) {
        final Game game = initAndCreateGame(); final Player ai = game.getPlayers().get(1);
        for (int i = 0; i < library; i++) { addCardToZone("Island", ai, ZoneType.Library); }
        for (int i = 0; i < hand; i++) { addCardToZone("Island", ai, ZoneType.Hand); }
        final var host = addCardToZone("Indentured Djinn", ai, ZoneType.Battlefield);
        final var ability = AbilityFactory.getAbility("AB$ Draw | Cost$ 0 | Defined$ You | NumCards$ 20 | Upto$ True | AILogic$ OptionalDraw", host);
        ability.setActivatingPlayer(ai);
        return new Fixture(ai, ((PlayerControllerAi) ai.getController()).getAi(), ability);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unlimitedHandSizeIgnoresTheInactiveStoredMaximumAndCurrentHandCount() {
        final var f = fixture(24, 10); f.ai.setUnlimitedHandSize(true);
        for (int inactive : new int[] {7, 19, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            f.ai.setMaxHandSize(inactive);
            Assert.assertEquals(f.controller.chooseNumber(f.ability, "draw", 0, 20), 20);
        }
        Assert.assertEquals(f.ai.getCardsIn(ZoneType.Library).size(), 24);
        Assert.assertEquals(f.ai.getCardsIn(ZoneType.Hand).size(), 10);
    }

    @DataProvider public Object[][] finite() {
        return new Object[][] {{7,5,24,0,20,4}, {7,0,24,0,3,3}, {-2,0,24,0,20,0},
                {Integer.MAX_VALUE,5,24,0,20,20}, {Integer.MAX_VALUE-1,0,24,0,20,20},
                {Integer.MIN_VALUE,5,24,0,20,0}, {7,0,3,0,20,3}, {7,0,0,2,20,2}};
    }
    @Test(dataProvider = "finite", groups = {"UnitTest", "fast"})
    public void finiteHeadroomUsesWideArithmeticAndRetainsRequestAndLibraryLimits(int maximum, int hand, int library,
            int minimum, int requested, int expected) {
        final var f = fixture(library, hand); f.ai.setMaxHandSize(maximum);
        Assert.assertFalse(f.ai.isUnlimitedHandSize());
        Assert.assertEquals(f.controller.chooseNumber(f.ability, "draw", minimum, requested), expected);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unlimitedDrawsStillRespectTheLibraryHeuristicAndTheRequestMinimum() {
        final var f = fixture(3, 10); f.ai.setUnlimitedHandSize(true); f.ai.setMaxHandSize(-2);
        Assert.assertEquals(f.controller.chooseNumber(f.ability, "draw", 0, 20), 3);
        Assert.assertEquals(f.controller.chooseNumber(f.ability, "draw", 5, 20), 5);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void theExistingLaboratoryManiacBranchStillBypassesFiniteHeadroom() {
        final var f = fixture(20, 10); f.ai.setMaxHandSize(-2);
        addCardToZone("Laboratory Maniac", f.ai, ZoneType.Battlefield);
        Assert.assertEquals(f.controller.chooseNumber(f.ability, "draw", 0, 20), 20);
    }
}
