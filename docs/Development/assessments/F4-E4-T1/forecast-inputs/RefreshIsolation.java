package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

public class RefreshIsolation extends FlatMcTestBase {
    @Test
    public void copiedDeclarationPreservesUnrelatedRatings() {
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        setTurn(5);
        at(PhaseType.MAIN1, ai);
        for (var p : game.getPlayers()) {
            put("Forest", 12, p, ZoneType.Library);
        }
        var angel = put("Serra Angel", ai, ZoneType.Battlefield);
        angel.setSickness(false);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        var other = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        var player = copy.getPlayer(ai.getId());
        var target = copy.getPlayer(opp.getId());
        var second = copy.getPlayers().get(2);
        var sibling = other.getPlayer(ai.getId());
        var siblingTarget = other.getPlayer(opp.getId());
        AiCache.clear();
        try {
            ComputerUtil.evaluateBoardPosition(ai, opp);
            ComputerUtil.evaluateBoardPosition(sibling, siblingTarget);
            ComputerUtil.evaluateBoardPosition(second, target);
            int oldRating = ComputerUtil.evaluateBoardPosition(player, target);
            AiCache.getCached("control", () -> 17, List.of(AiCache::identity), player);
            target.drawCard();
            Assert.assertTrue(copy.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,
                    () -> GameSimulator.resolveStack(copy, player.getWeakestOpponent())));
            Assert.assertNotNull(copy.getCombat().getDefenderByAttacker(copy.findById(angel.getId())));
            try (var scope = new ForecastStudy(copy)) {
                Assert.assertEquals(ComputerUtil.evaluateBoardPosition(player, target), oldRating + (Boolean.getBoolean("study.bypass") ? 0 : 15));
                ComputerUtil.evaluateBoardPosition(second, target);
                Assert.assertTrue(scope.computations().isEmpty(), "both copied ratings must still be warm");
                Assert.assertEquals(scope.lookups().get(target.getId()).intValue(), 2);
            }
            try (var scope = new ForecastStudy(game)) {
                ComputerUtil.evaluateBoardPosition(ai, opp);
                Assert.assertTrue(scope.computations().isEmpty(), "original game was evicted");
            }
            try (var scope = new ForecastStudy(other)) {
                ComputerUtil.evaluateBoardPosition(sibling, siblingTarget);
                Assert.assertTrue(scope.computations().isEmpty(), "sibling copy was evicted");
            }
            int value = AiCache.getCached("control", () -> 42, List.of(AiCache::identity), player);
            Assert.assertEquals(value, 17, "unrelated cache key was evicted");
        } finally {
            AiCache.clear();
            copy.closeEventObservations();
            other.closeEventObservations();
            game.closeEventObservations();
        }
    }
}
