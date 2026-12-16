package forge.ai;

import forge.ai.ability.PumpAi;
import forge.game.ability.effects.PumpEffect;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class PumpAiDoubleTest extends AITest {
    @DataProvider
    public Object[][] attacks() {
        return new Object[][] {
            {"Grizzly Bears", "Double", null, false, true},
            {"Craw Wurm", "Double", null, false, true},
            {"Grizzly Bears", "2", null, false, true},
            {"Grizzly Bears", "0", null, false, false},
            {"Grizzly Bears", "0", "Double", true, true}
        };
    }

    @Test(dataProvider = "attacks", groups = {"UnitTest"})
    public void evaluatePumpAfterBlocks(String creature, String attack, String defense, boolean blocked, boolean expected) {
        final var game = initAndCreateGame();
        final var ai = game.getPlayers().get(1);
        final var opponent = game.getPlayers().get(0);
        fillLibrary(ai, 20);
        fillLibrary(opponent, 20);
        addCards("Mountain", 2, ai);
        final var spell = addCardToZone("Unleash Fury", ai, ZoneType.Hand);
        final Card attacker = addCard(creature, ai);
        attacker.setSickness(false);
        final int power = attacker.getNetPower();
        final int toughness = attacker.getNetToughness();
        final Combat combat = new Combat(ai);
        combat.addAttacker(attacker, opponent);
        combat.setBlocked(attacker, blocked);
        if (blocked) {
            // Extra toughness saves our attacker from a trade.
            combat.addBlocker(attacker, addCard("Grizzly Bears", opponent));
        } else {
            opponent.setLife(2 * power, null);
        }
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS, ai);
        game.getPhaseHandler().setCombat(combat);
        game.getAction().checkStateEffects(true);

        final var ability = spell.getFirstSpellAbility();
        ability.setActivatingPlayer(ai);
        if (!"Double".equals(attack)) {
            ability.putParam("NumAtt", attack);
        }
        if (defense != null) {
            ability.putParam("NumDef", defense);
        }
        Assert.assertTrue(ability.canPlay() && ability.canTarget(attacker));
        Assert.assertEquals(new PumpAi().canPlayWithSubs(ai, ability).willingToPlay(), expected);
        if (expected) {
            Assert.assertSame(ability.getTargetCard(), attacker);
            new PumpEffect().resolve(ability);
            if (blocked) {
                Assert.assertEquals(attacker.getNetToughness(), 2 * toughness);
            } else {
                Assert.assertEquals(attacker.getNetPower(), opponent.getLife());
            }
        }
    }
}
