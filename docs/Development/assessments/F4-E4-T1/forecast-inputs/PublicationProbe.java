package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Order one real cache publication without simultaneous reads and writes of the game. */
public class PublicationProbe extends FlatMcTestBase {
    private static final ThreadLocal<PublicationProbe> producer = new ThreadLocal<>();
    private static final ThreadLocal<PublicationProbe> consumer = new ThreadLocal<>();
    private final CountDownLatch scored = new CountDownLatch(1);
    private final CountDownLatch publish = new CountDownLatch(1);
    private Future<Integer> result;
    private Player attacker;
    private boolean observed;

    static int hold(int rating) {
        var probe = producer.get();
        if (probe != null) {
            probe.scored.countDown();
            try {
                Assert.assertTrue(probe.publish.await(10, TimeUnit.SECONDS), "no declaration");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
        return rating;
    }

    static void beforeLookup(Player player) {
        var probe = consumer.get();
        if (probe == null) { return; }
        Assert.assertSame(player, probe.attacker);
        Assert.assertFalse(probe.observed);
        probe.publish.countDown();
        try {
            Assert.assertEquals(probe.result.get(10, TimeUnit.SECONDS).intValue(), 0);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        probe.observed = true;
    }

    @Test
    public void lateRatingDoesNotRedirectAttack() throws Exception {
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        setTurn(5);
        at(PhaseType.MAIN1, ai);
        for (var p : game.getPlayers()) { put("Forest", 12, p, ZoneType.Library); }
        put("Forest", 2, game.getPlayers().get(2), ZoneType.Hand);
        var angel = put("Serra Angel", ai, ZoneType.Battlefield);
        angel.setSickness(false);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        attacker = copy.getPlayer(ai.getId());
        var recipient = copy.getPlayer(opp.getId());
        var worker = Executors.newSingleThreadExecutor();
        AiCache.clear();
        try {
            result = worker.submit(() -> {
                producer.set(this);
                try {
                    return ComputerUtil.evaluateBoardPosition(attacker, recipient);
                } finally {
                    producer.remove();
                }
            });
            Assert.assertTrue(scored.await(10, TimeUnit.SECONDS), "supplier did not score");
            for (int i = 0; i < 4; i++) { recipient.drawCard(); }
            Assert.assertEquals(recipient.getCardsIn(ZoneType.Hand).size(), 4);
            consumer.set(this);
            Assert.assertTrue(copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,
                    () -> GameSimulator.resolveStack(copy, attacker.getWeakestOpponent())));
            Assert.assertTrue(observed, "publication must precede declaration");
            var defender = copy.getCombat().getDefenderByAttacker(copy.findById(angel.getId()));
            Assert.assertNotNull(defender);
            System.out.println("PUBLICATION " + (defender == recipient ? "CURRENT"
                    : defender == copy.getPlayers().get(2) ? "PREVIOUS" : "OTHER"));
            Assert.assertSame(defender, recipient, "late score redirected the attack");
        } finally {
            consumer.remove();
            publish.countDown();
            worker.shutdownNow();
            Assert.assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
            AiCache.clear();
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }
}
