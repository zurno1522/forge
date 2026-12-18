package forge.ai;

import forge.game.ability.effects.PumpEffect;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.trigger.TriggerType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class AttackTriggerForecastTest extends AITest {
    @DataProvider
    public Object[][] attackers() {
        return new Object[][] {
            {"Thrakkus the Butcher", null, 3, 0},
            {"Thrakkus the Butcher", "Shivan Dragon", 8, 0},
            {"Thrakkus the Butcher", "Grizzly Bears", 0, 0},
            {"Grunn, the Lonely King", null, 5, 5}
        };
    }

    @Test(dataProvider = "attackers", groups = {"UnitTest"})
    public void forecastMatchesResolvedAttackTrigger(String sourceName, String companion, int powerGain, int toughnessGain) {
        final var game = initAndCreateGame();
        final var ai = game.getPlayers().get(1);
        final var opponent = game.getPlayers().get(0);
        fillLibrary(ai, 20);
        fillLibrary(opponent, 20);
        final Card source = addCard(sourceName, ai);
        final Card attacker = companion == null ? source : addCard(companion, ai);
        source.setSickness(false);
        attacker.setSickness(false);
        final Combat combat = new Combat(ai);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
        game.getPhaseHandler().setCombat(combat);
        if (companion != null) {
            addCard("Crucible of Fire", ai);
            combat.addAttacker(source, opponent);
        }
        game.getAction().checkStateEffects(true);

        final int power = attacker.getNetPower();
        final int toughness = attacker.getNetToughness();
        final int predictedPower = ComputerUtilCombat.predictPowerBonusOfAttacker(attacker, null, combat, true);
        final int predictedToughness = ComputerUtilCombat.predictToughnessBonusOfAttacker(attacker, null, combat, true);
        Assert.assertEquals(attacker.getNetPower(), power);
        Assert.assertEquals(attacker.getNetToughness(), toughness);

        combat.addAttacker(attacker, opponent);
        final var pump = source.getTriggers().stream().filter(t -> t.getMode() == TriggerType.Attacks)
                .findFirst().orElseThrow().ensureAbility();
        pump.setActivatingPlayer(ai);
        new PumpEffect().resolve(pump);
        Assert.assertEquals(attacker.getNetPower() - power, powerGain);
        Assert.assertEquals(attacker.getNetToughness() - toughness, toughnessGain);
        Assert.assertEquals(predictedPower, powerGain);
        Assert.assertEquals(predictedToughness, toughnessGain);
        // Already declared attackers must not receive a second forecast of the same trigger.
        Assert.assertEquals(ComputerUtilCombat.predictPowerBonusOfAttacker(attacker, null, combat, true), 0);
        Assert.assertEquals(ComputerUtilCombat.predictToughnessBonusOfAttacker(attacker, null, combat, true), 0);
    }
}
