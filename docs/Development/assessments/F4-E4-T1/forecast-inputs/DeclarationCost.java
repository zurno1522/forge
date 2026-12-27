package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.card.Card;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Random;

/** Time real phase advancement including the attack payment in fresh rollout copies. */
public class DeclarationCost extends FlatMcTestBase {
    enum Cost { FREE, SHORT, PAID }

    private static final boolean TRACE = Boolean.getBoolean("study.draws");

    @Test
    public void compareDeclarations() {
        var saved = MyRandom.getRandom();
        try {
            if (TRACE) {
                Assert.assertTrue(Boolean.getBoolean("forge.undo.debug"));
                for (int seed = 0; seed < 12; seed++) {
                    for (boolean changed : new boolean[] {false, true}) {
                        position(seed, Cost.FREE, changed, "baseline");
                        position(seed, Cost.FREE, changed, "clear");
                    }
                }
                return;
            }
            for (int seed = -4; seed < 12; seed++) {
                for (int i = 0; i < 3; i++) {
                    var cost = Cost.values()[Math.floorMod(seed + i, 3)];
                    for (int j = 0; j < 2; j++) {
                        position(seed, cost, (seed + j) % 2 == 0, System.getProperty("study.policy"));
                    }
                }
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }

    private void position(int seed, Cost cost, boolean changed, String policy) {
        AiCache.clear();
        MyRandom.setRandom(new Random(72500L + seed));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        brain().setUseSimulation(null);
        at(PhaseType.MAIN1, ai);
        setTurn(5);
        for (var p : game.getPlayers()) {
            put("Forest", 12, p, ZoneType.Library);
            if (p != ai) {
                put("Grizzly Bears", p, ZoneType.Battlefield).setSickness(false);
                if (cost != Cost.FREE) { put("Propaganda", p, ZoneType.Battlefield); }
            }
        }
        var previous = game.getPlayers().get(2);
        put("Forest", 2, previous, ZoneType.Hand);
        put("Forest", cost == Cost.SHORT ? 1 : 2, ai, ZoneType.Battlefield);
        var angel = put("Serra Angel", ai, ZoneType.Battlefield);
        angel.setSickness(false);
        game.getAction().checkStateEffects(true);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        try {
            var player = copy.getPlayer(ai.getId());
            var recipient = copy.getPlayer(opp.getId());
            var old = copy.getPlayer(previous.getId());
            var attacker = copy.findById(angel.getId());
            Assert.assertSame(AiAttackController.choosePreferredDefenderPlayer(player, true), old);
            if (changed) {
                for (int i = 0; i < 4; i++) { recipient.drawCard(); }
                Assert.assertEquals(recipient.getCardsIn(ZoneType.Hand).size(), 4);
            }
            Assert.assertTrue(player.getLandsInPlay().stream().noneMatch(Card::isTapped));
            for (var p : player.getOpponents()) {
                var tax = CombatUtil.getAttackCost(copy, attacker, p);
                Assert.assertEquals(tax == null ? 0 : tax.getCostMana().getMana().getCMC(), cost == Cost.FREE ? 0 : 2);
            }
            if ("clear".equals(policy)) { AiCache.clear(); }
            if (TRACE) { MyRandom.drainTrace(0); }
            long before = TRACE ? MyRandom.callCount() : 0;
            long start = System.nanoTime();
            boolean advanced = copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,
                    () -> GameSimulator.resolveStack(copy, player.getWeakestOpponent()));
            long nanos = System.nanoTime() - start;
            long calls = TRACE ? MyRandom.callCount() - before : 0;
            String sites = TRACE ? MyRandom.drainTrace(100).replace("\n", " | ") : "";
            long next = MyRandom.getRandom().nextLong();
            Assert.assertTrue(advanced);
            var combat = copy.getCombat();
            var defender = combat.getDefenderByAttacker(attacker);
            long tapped = player.getLandsInPlay().stream().filter(Card::isTapped).count();
            Assert.assertEquals(tapped, cost == Cost.PAID ? 2L : 0L, cost.name());
            Assert.assertEquals(combat.getAttackers().size(), cost == Cost.SHORT ? 0 : 1, cost.name());
            if (cost == Cost.SHORT) {
                Assert.assertNull(defender);
            } else {
                Assert.assertSame(defender, changed && !"baseline".equals(policy) ? recipient : old, cost.name());
            }
            if (TRACE) {
                // Same two equally rated defenders in each arm after sampling the next long.
                var trailing = changed ? old : recipient;
                trailing.drawCard();
                trailing.drawCard();
                AiCache.clear();
                Assert.assertEquals(ComputerUtil.evaluateBoardPosition(player, old),
                        ComputerUtil.evaluateBoardPosition(player, recipient));
                var tied = AiAttackController.choosePreferredDefenderPlayer(player, true);
                Assert.assertTrue(tied == old || tied == recipient);
                System.out.printf("DRAWS %s %d %b %s %d %d %s %d %d%s%n", policy, seed, changed,
                        defender == recipient ? "RECIPIENT" : "OLD", next, calls,
                        tied == recipient ? "RECIPIENT" : "OLD", old.getId(), recipient.getId(), sites);
            } else if (seed >= 0) {
                System.out.printf("DECLARATION %s %d %s %b %s %d %d %d%n", policy, seed, cost, changed,
                        defender == null ? "NONE" : defender == recipient ? "RECIPIENT" : "OLD", tapped, next, nanos);
            }
        } finally {
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }
}
