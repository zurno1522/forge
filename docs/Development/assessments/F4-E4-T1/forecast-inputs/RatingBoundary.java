package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Random;

/** Controller boundary comparison runnable on the stock and study classpaths. */
public class RatingBoundary extends FlatMcTestBase {
    enum Boundary { DIRECT, PRIORITY, CLEARED, ADVANCE, ADVANCE_CLEARED }

    @Test
    public void compareDeclarationAfterOpponentDraws() {
        var saved = MyRandom.getRandom();
        try {
            for (Boundary boundary : Boundary.values()) {
                AiCache.clear();
                MyRandom.setRandom(new Random(7202));
                game = initAndCreateGame(false, 4);
                ai = game.getPlayers().get(1);
                opp = game.getPlayers().get(0);
                var previous = game.getPlayers().get(2);
                brain().setUseSimulation(null);
                setTurn(5);
                at(PhaseType.MAIN1, ai);
                for (var player : game.getPlayers()) {
                    put("Forest", 20, player, ZoneType.Library);
                }
                put("Forest", 2, previous, ZoneType.Hand);
                var attacker = put("Serra Angel", ai, ZoneType.Battlefield);
                attacker.setSickness(false);
                if (boundary == Boundary.ADVANCE || boundary == Boundary.ADVANCE_CLEARED) {
                    var copy = new GameSimulator(game, ai).getSimulatedGameState();
                    var player = copy.getPlayer(ai.getId());
                    var recipient = copy.getPlayer(opp.getId());
                    var old = copy.getPlayer(previous.getId());
                    var angel = copy.findById(attacker.getId());
                    var spell = addCardToZone("Opportunity", recipient, ZoneType.Hand).getFirstSpellAbility();
                    spell.setActivatingPlayer(recipient);
                    spell.getTargets().add(recipient);
                    spell.setHostCard(copy.getAction().moveToStack(spell.getHostCard(), spell));
                    copy.getStack().add(spell);
                    Assert.assertSame(AiAttackController.choosePreferredDefenderPlayer(player, true), old);
                    boolean advanced = copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS, () -> {
                        GameSimulator.resolveStack(copy, recipient);
                        if (boundary == Boundary.ADVANCE_CLEARED) { AiCache.clear(); }
                    });
                    Assert.assertTrue(advanced);
                    Assert.assertEquals(recipient.getCardsIn(ZoneType.Hand).size(), 4);
                    var target = copy.getCombat().getDefenderByAttacker(angel);
                    Assert.assertNotNull(target);
                    System.out.printf("RATING_BOUNDARY %s %s%n", boundary,
                            target == old ? "PREVIOUS" : target == recipient ? "CURRENT" : "OTHER");
                    if (boundary == Boundary.ADVANCE_CLEARED || Boolean.getBoolean("study.refresh")) {
                        Assert.assertSame(target, recipient);
                    }
                    copy.closeEventObservations();
                    game.closeEventObservations();
                    continue;
                }
                Assert.assertSame(AiAttackController.choosePreferredDefenderPlayer(ai, true), previous);
                for (int i = 0; i < 4; i++) { opp.drawCard(); }
                Assert.assertEquals(opp.getCardsIn(ZoneType.Hand).size(), 4);
                if (boundary == Boundary.PRIORITY) {
                    var actions = ai.getController().chooseSpellAbilityToPlay();
                    Assert.assertTrue(actions == null || actions.isEmpty());
                } else if (boundary == Boundary.CLEARED) {
                    AiCache.clear();
                }
                at(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
                Combat combat = game.getCombat();
                ai.getController().declareAttackers(ai, combat);
                var defender = combat.getDefenderByAttacker(attacker);
                Assert.assertNotNull(defender);
                System.out.printf("RATING_BOUNDARY %s %s%n", boundary,
                        defender == previous ? "PREVIOUS" : defender == opp ? "CURRENT" : "OTHER");
                if (boundary != Boundary.DIRECT) { Assert.assertSame(defender, opp); }
                game.closeEventObservations();
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }
}
