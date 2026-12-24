package forge.ai.simulation;

import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import forge.util.MyRandom;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

/** Standalone development fixture. See the adjacent README for the disposable picker build. */
public class DelayedPruningProbe extends FlatMcTestBase {
    @Test
    public void compareMatchedSearches() {
        Random saved = MyRandom.getRandom();
        boolean sensitive = Boolean.getBoolean("study.sensitive");
        SplittableRandom seeds = new SplittableRandom(sensitive ? 1039417L : 827191L);
        int[] positions = sensitive ? new int[]{5, 6} : new int[]{2, 5, 6, 10};
        int[] horizons = sensitive ? new int[]{20, 50} : new int[]{6, 20};
        try {
            for (int stream = 0; stream < 40; stream++) {
                for (int hits : positions) {
                    long seed = seeds.nextLong();
                    for (int i = 0; i < 6; i++) {
                        int condition = (i + stream + hits) % 6;
                        int rounds = horizons[condition / 3];
                        int first = new int[]{2, 4, 0}[condition % 3];
                        runPosition(hits, stream, seed, first, rounds);
                    }
                }
            }
        } finally {
            MyRandom.setRandom(saved);
        }
    }

    private void runPosition(int hits, int stream, long seed, int first, int rounds) {
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        brain().setUseSimulation(null);
        setTurn(5);
        at(PhaseType.MAIN2, ai);
        for (var player : game.getPlayers()) {
            put("Forest", 4, player, ZoneType.Battlefield);
            if (player == ai) { put("Leatherback Baloth", hits, ai, ZoneType.Library); }
            put("Forest", player == ai ? 32 - hits : 32, player, ZoneType.Library);
        }
        List<SpellAbility> options = List.of(
                put("Rumbling Baloth", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Collected Company", ai, ZoneType.Hand).getFirstSpellAbility());
        options.forEach(a -> a.setActivatingPlayer(ai));
        var cfg = new FlatMonteCarloPicker.Config();
        cfg.turnClock = FlatMonteCarloPicker.TurnClock.workload(2_000_000_000L, 2_000_000_000L);
        cfg.considerHolding = false;
        cfg.opponentLookaheadPercent = 0;
        cfg.targetVariants = 0;
        cfg.pruning = first != 0;
        cfg.studyFirstRound = first;
        cfg.rolloutsPerCandidate = rounds;
        cfg.extraRounds = 0;
        var timing = new PickerTiming(true, true, true);
        MyRandom.setRandom(new Random(seed));
        var token = AITimeoutTracker.arm(System.nanoTime() + 90_000_000_000L, true);
        FlatMonteCarloPicker.Result result;
        try {
            result = FlatMonteCarloPicker.choose(ai, options, List.of(), cfg, null,
                    FlatMonteCarloPicker.Mode.MAIN, timing);
            AITimeoutTracker.check();
        } finally {
            AITimeoutTracker.disarm(token);
        }
        timing.finish(result);
        Assert.assertTrue(result.decidedByRollouts, result.reason);
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), 2);
        Assert.assertEquals(ai.getCardsIn(ZoneType.Library).size(), 32);
        Assert.assertEquals(game.getCardsIn(ZoneType.Battlefield).size(), 16);
        var evidence = timing.evidence.snapshot();
        List<?> samples = (List<?>) evidence.get("attempts");
        Assert.assertEquals(samples.size(), result.rollouts);
        for (int i = 0; i < samples.size(); i++) {
            Map<?, ?> row = (Map<?, ?>) samples.get(i);
            Assert.assertEquals(row.get("candidate"), i % 2);
            Assert.assertEquals(row.get("round"), i / 2);
            Assert.assertEquals(row.get("scored"), true);
        }
        List<?> dropped = (List<?>) evidence.get("pruned");
        Assert.assertEquals(dropped.size(), result.pruned);
        Assert.assertTrue(dropped.size() <= 1);
        int choice = options.indexOf(result.choice);
        Assert.assertTrue(choice >= 0);
        Assert.assertEquals(evidence.get("selected"), choice);
        if (first == 0) { Assert.assertTrue(dropped.isEmpty()); }
        if (dropped.isEmpty()) { Assert.assertEquals(result.rollouts, 2 * rounds); }
        Assert.assertTrue(result.rollouts % 2 == 0 && result.rollouts >= 2 * first && result.rollouts <= 2 * rounds);
        System.out.printf("TRIAL %d,%d,%d,%d,%d,%d,%d,%d,%d%n", hits, stream, seed, rounds, first,
                choice, result.rollouts, dropped.isEmpty() ? -1 : dropped.get(0), cfg.chargeNanos(result));
    }
}
