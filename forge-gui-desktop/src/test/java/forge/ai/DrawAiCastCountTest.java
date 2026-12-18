package forge.ai;

import forge.ai.ability.DrawAi;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.player.PlaySpellAbility;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class DrawAiCastCountTest extends AITest {
    private SpellAbility exileWithYasmin(Player ai, Card yasmin, String name) {
        final var game = ai.getGame();
        addCardToZone(name, ai, ZoneType.Library);
        game.getAction().checkStateEffects(true);
        final var dig = yasmin.getSpellAbilities().stream()
                .filter(sa -> sa.isActivatedAbility() && sa.hasParam("DigNum")).findFirst().orElseThrow();
        dig.setActivatingPlayer(ai);
        AbilityUtils.resolve(dig);
        game.getAction().checkStateEffects(true);
        final Card exiled = ai.getCardsIn(ZoneType.Exile).getFirst();
        Assert.assertEquals(exiled.getName(), name);
        final var spells = ComputerUtilAbility.getSpellAbilities(new CardCollection(exiled), ai);
        return ComputerUtilAbility.getOriginalAndAltCostAbilities(spells, ai).stream()
                .filter(sa -> sa.isSpell() && sa.getMayPlay() != null).findFirst().orElseThrow();
    }

    private void cast(Player ai, SpellAbility spell) {
        Assert.assertTrue(spell.canPlay());
        Assert.assertTrue(PlaySpellAbility.playSpellAbility(ai.getController(), ai, spell));
        ai.getGame().getStack().resolveStack();
    }

    @DataProvider
    public Object[][] surge() {
        return new Object[][] {
            // Cast from exile, previous non-hand spell, library size, actually drawn, willing to cast
            {true, false, 10, 1, true},
            {true, false, 5, 1, true},
            {false, false, 10, 0, false},
            {false, true, 10, 1, true},
            {true, true, 10, 2, true},
            {true, true, 5, 2, false}
        };
    }

    @Test(dataProvider = "surge", groups = {"UnitTest"})
    public void estimateSurgeBeforeCasting(boolean exile, boolean previous, int library, int draws, boolean willing) {
        final var game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        addCards("Island", 4, ai);
        fillLibrary(game.getPlayers().get(0), 10);
        final Card yasmin = addCard("Yasmin Khan", ai);
        if (previous) {
            cast(ai, exileWithYasmin(ai, yasmin, "Sol Ring"));
        }
        final SpellAbility spell;
        if (exile) {
            spell = exileWithYasmin(ai, yasmin, "Surge of Brilliance");
        } else {
            spell = addCardToZone("Surge of Brilliance", ai, ZoneType.Hand).getFirstSpellAbility();
            spell.setActivatingPlayer(ai);
        }
        fillLibrary(ai, library);
        moveToMain2(game, ai);
        final boolean decision = new DrawAi().canPlayWithSubs(ai, spell).willingToPlay();
        Assert.assertEquals(game.getStack().getSpellCardsCastThisTurn().size(), previous ? 1 : 0);
        Assert.assertTrue(spell.canPlay());
        Assert.assertTrue(PlaySpellAbility.playSpellAbility(ai.getController(), ai, spell));
        final SpellAbility onStack = game.getStack().peekAbility();
        Assert.assertTrue(onStack.getHostCard().isInZone(ZoneType.Stack));
        Assert.assertEquals(new DrawAi().chkDrawback(ai, onStack).willingToPlay(), willing);
        game.getStack().resolveStack();
        Assert.assertEquals(ai.getCardsIn(ZoneType.Library).size(), library - draws);
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), draws);
        Assert.assertEquals(decision, willing);
    }
}
