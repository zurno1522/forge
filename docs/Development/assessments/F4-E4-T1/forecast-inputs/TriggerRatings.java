package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Follow the defender query made by DetainAi during a real attack trigger. */
public class TriggerRatings extends FlatMcTestBase {
    private record Score(long opponent, int rating) {}
    private static final ThreadLocal<List<Score>> trigger = new ThreadLocal<>();

    static void record(Player opponent, int score) {
        var entries = trigger.get();
        if (entries != null && StackWalker.getInstance().walk(frames ->
                frames.anyMatch(f -> f.getClassName().equals("forge.ai.ability.DetainAi")))) {
            entries.add(new Score(opponent.getId(), score));
        }
    }

    @Test
    public void copiedAttackAndDetain() {
        var saved = MyRandom.getRandom();
        try {
            for (boolean changed : new boolean[] {false, true}) { declare(changed); }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }

    private void declare(boolean changed) {
        AiCache.clear();
        MyRandom.setRandom(new Random(72501L));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        brain().setUseSimulation(null);
        at(PhaseType.MAIN1, ai);
        setTurn(5);
        for (var p : game.getPlayers()) {
            put("Forest", 12, p, ZoneType.Library);
            if (p != ai) { put("Grizzly Bears", p, ZoneType.Battlefield).setSickness(false); }
        }
        var previous = game.getPlayers().get(2);
        put("Forest", 2, previous, ZoneType.Hand);
        var archon = put("Archon of the Triumvirate", ai, ZoneType.Battlefield);
        archon.setSickness(false);
        game.getAction().checkStateEffects(true);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        try {
            var player = copy.getPlayer(ai.getId());
            var recipient = copy.getPlayer(opp.getId());
            var old = copy.getPlayer(previous.getId());
            Assert.assertSame(AiAttackController.choosePreferredDefenderPlayer(player, true), old);
            int before = ComputerUtil.evaluateBoardPosition(player, recipient);
            if (changed) {
                for (int i = 0; i < 4; i++) { recipient.drawCard(); }
                Assert.assertEquals(recipient.getCardsIn(ZoneType.Hand).size(), 4);
            }
            var scores = new ArrayList<Score>();
            trigger.set(scores);
            Assert.assertTrue(copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,
                    () -> GameSimulator.resolveStack(copy, player.getWeakestOpponent())));
            var defender = copy.getCombat().getDefenderByAttacker(copy.findById(archon.getId()));
            GameSimulator.resolveStack(copy, player.getWeakestOpponent());
            trigger.remove();
            var detained = player.getOpponents().stream().filter(p ->
                    p.getCreaturesInPlay().get(0).isDetained()).map(Player::getId).toList();
            var seen = scores.stream().filter(s -> s.opponent() == recipient.getId()).map(Score::rating).toList();
            System.out.printf("DETAIN %b defender=%s before=%d scores=%s detained=%s%n",
                    changed, defender == recipient ? "RECIPIENT" : defender == old ? "OLD" : "OTHER",
                    before, seen, detained);
            Assert.assertEquals(detained.size(), 2, "the detain trigger must resolve");
            Assert.assertFalse(seen.isEmpty(), "missing rating for recipient in DetainAi");
            Assert.assertSame(defender, changed ? recipient : old);
            for (int rating : seen) {
                Assert.assertEquals(rating, before + (changed ? 60 : 0), "stale detain input");
            }
        } finally {
            trigger.remove();
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }
}
