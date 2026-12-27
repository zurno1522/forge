package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.card.CounterEnumType;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Random;

/** Last permitted follow-up before advancing a copied game to combat. */
public class NativeForecast extends FlatMcTestBase {
    @Test
    public void nativeChoiceAndResolutionBeforeCombat() {
        var saved = MyRandom.getRandom();
        try {
            for (boolean clear : new boolean[] {false, true}) {
                AiCache.clear();
                MyRandom.setRandom(new Random(7203));
                game = initAndCreateGame(false, 4);
                ai = game.getPlayers().get(1);
                opp = game.getPlayers().get(0);
                var second = game.getPlayers().get(2);
                brain().setUseSimulation(null);
                setTurn(5);
                at(PhaseType.MAIN1, ai);
                for (var player : game.getPlayers()) {
                    put("Forest", 20, player, ZoneType.Library);
                }
                put("Sol Ring", opp, ZoneType.Battlefield);
                put("Forest", 8, opp, ZoneType.Battlefield);
                put("Forest", 10, second, ZoneType.Battlefield);
                var attacker = put("Serra Angel", ai, ZoneType.Battlefield);
                attacker.setSickness(false);
                var walker = put("Liliana of the Veil", ai, ZoneType.Battlefield);
                walker.setCounters(CounterEnumType.LOYALTY, 7);
                var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
                var player = copy.getPlayer(ai.getId());
                var target = copy.getPlayer(opp.getId());
                var other = copy.getPlayer(second.getId());
                var angel = copy.findById(attacker.getId());
                var liliana = copy.findById(walker.getId());
                var pc = (PlayerControllerAi) player.getController();
                pc.getAi().setUseSimulation(null);
                var actions = pc.chooseSpellAbilityToPlay();
                Assert.assertNotNull(actions);
                Assert.assertFalse(actions.isEmpty());
                var chosen = actions.get(0);
                Assert.assertTrue(chosen.hasParam("Ultimate"), chosen.toString());
                Assert.assertSame(chosen.getTargets().getFirstTargetedPlayer(), target);
                pc.playChosenSpellAbility(chosen);
                GameSimulator.resolveStack(copy, player.getWeakestOpponent());
                Assert.assertEquals(liliana.getCounters(CounterEnumType.LOYALTY), 1);
                int lands = target.getLandsInPlay().size();
                Assert.assertEquals(lands, 7);
                Assert.assertFalse(target.isCardInPlay("Sol Ring"));
                Assert.assertEquals(other.getLandsInPlay().size(), 10);
                if (clear) { AiCache.clear(); }
                Assert.assertTrue(copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,
                        () -> GameSimulator.resolveStack(copy, player.getWeakestOpponent())));
                var defender = copy.getCombat().getDefenderByAttacker(angel);
                Assert.assertNotNull(defender);
                System.out.printf("NATIVE_FORECAST %s %d %s%n", clear ? "CLEAR" : "NORMAL", lands,
                        defender == target ? "PREVIOUS" : defender == other ? "CURRENT" : "OTHER");
                if (clear || Boolean.getBoolean("study.refresh")) { Assert.assertSame(defender, other); }
                copy.closeEventObservations();
                game.closeEventObservations();
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }
}
