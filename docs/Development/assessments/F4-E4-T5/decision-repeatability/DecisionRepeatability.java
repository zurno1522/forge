package forge.ai.simulation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;

/** Standalone four-player fixture, never placed on the game classpath. */
public class DecisionRepeatability extends FlatMcTestBase {
    private static final Gson JSON = new GsonBuilder().serializeNulls().create();
    private static final List<String> OPTIONS = List.of("Rumbling Baloth", "Collected Company");

    @Test
    public void compare() throws Exception {
        int run = Integer.getInteger("study.run", -1);
        Assert.assertTrue(run >= 0 && run <= 8);
        int size = switch (run) {
            case 3, 4 -> 2;
            case 5, 6 -> 9;
            case 7, 8 -> 4;
            default -> 8;
        };
        Random saved = MyRandom.getRandom();
        // Revisit the exact streams from runs 5 and 6, including the startup-sensitive pair.
        boolean baseTrial = run >= 7;
        SplittableRandom seeds = new SplittableRandom(8290471L + (baseTrial ? run - 2 : run));
        SplittableRandom warmup = new SplittableRandom(8290471L + run);
        try (var out = Files.newBufferedWriter(Path.of(System.getProperty("study.file")),
                StandardOpenOption.CREATE_NEW)) {
            int[] boards = run == 8 ? new int[]{10, 6} : new int[]{6, 10};
            for (int stream = baseTrial ? -1 : 0; stream < (run == 0 ? 1 : 8); stream++) {
                SplittableRandom source = stream < 0 ? warmup : seeds;
                long sixSeed = source.nextLong();
                long tenSeed = source.nextLong();
                for (int hits : boards) {
                    long seed = hits == 6 ? sixSeed : tenSeed;
                    for (int i = 0; i < size; i++) {
                        int order = run > 0 && run % 2 == 0 ? size - 1 - i : i;
                        int condition = (Math.max(0, stream) + order) % size;
                        out.write(JSON.toJson(search(run, stream, seed, hits, condition)));
                        out.newLine();
                        out.flush();
                    }
                }
            }
        } finally {
            MyRandom.setRandom(saved);
        }
    }

    private Map<String, Object> search(int run, int stream, long seed, int hits, int condition) {
        MyRandom.setRandom(new Random(180071L));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        brain().setUseSimulation(null);
        setTurn(5);
        at(PhaseType.MAIN2, ai);
        for (var player : game.getPlayers()) {
            put("Forest", player == ai ? 6 : 4, player, ZoneType.Battlefield);
            if (player == ai) { put("Leatherback Baloth", hits, ai, ZoneType.Library); }
            put("Forest", player == ai ? 32 - hits : 32, player, ZoneType.Library);
        }
        List<SpellAbility> spells = OPTIONS.stream().map(name ->
                put(name, ai, ZoneType.Hand).getFirstSpellAbility()).toList();
        put("Grizzly Bears", ai, ZoneType.Hand);
        for (var spell : spells) {
            spell.setActivatingPlayer(ai);
            Assert.assertTrue(spell.canPlay());
        }
        List<String> names = spells.stream().map(s -> s.getHostCard().getName()).toList();
        Assert.assertEquals(names, OPTIONS);
        var library = ai.getCardsIn(ZoneType.Library).stream().map(Card::getId).toList();
        var hand = ai.getCardsIn(ZoneType.Hand).stream().map(Card::getId).toList();
        var board = game.getCardsIn(ZoneType.Battlefield).stream().map(Card::getId).toList();

        var cfg = new FlatMonteCarloPicker.Config();
        cfg.considerHolding = false;
        cfg.discovery = false;
        cfg.targetVariants = 0;
        cfg.opponentLookaheadPercent = 0;
        boolean fixedRounds = run == 3 || run == 4;
        if (fixedRounds) {
            cfg.turnClock = FlatMonteCarloPicker.TurnClock.workload(2_000_000_000L, 2_000_000_000L);
            cfg.pruning = false;
            cfg.rolloutsPerCandidate = condition == 0 ? 1 : 6;
            cfg.extraRounds = 0;
        } else if (run >= 7) {
            cfg.turnBudgetNanos = 4_000_000_000L;
            long remaining = condition < 2 ? cfg.turnBudgetNanos : 2_500_000_000L;
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, remaining, true);
            cfg.budgetNanos = condition % 2 == 0 ? 750_000_000L : 1_500_000_000L;
            cfg.guardRollouts();
            cfg.pruning = true;
            cfg.rolloutsPerCandidate = 4;
            cfg.extraRounds = 2;
        } else if (run >= 5) {
            // Sweep only funded cells. The controller skips entry at zero balance.
            int priorStep = condition < 4 ? 0 : condition < 7 ? 1 : 2;
            int first = priorStep == 0 ? 0 : priorStep == 1 ? 4 : 7;
            long allowance = (2 + priorStep + condition - first) * 1_000_000_000L;
            long remaining = allowance - (1_500_000_000L + priorStep * 1_000_000_000L);
            cfg.turnBudgetNanos = allowance;
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(allowance, remaining, true);
            cfg.budgetNanos = Math.min(750_000_000L, remaining);
            cfg.guardRollouts();
            cfg.pruning = true;
            cfg.rolloutsPerCandidate = 4;
            cfg.extraRounds = 2;
        } else {
            long remaining = (condition & 2) == 0 ? 2_000_000_000L : 1_000_000_000L;
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(2_000_000_000L, remaining, true);
            cfg.budgetNanos = (condition % 2 == 0 ? 450 : 750) * 1_000_000L;
            cfg.guardRollouts();
            cfg.pruning = condition < 4;
            cfg.rolloutsPerCandidate = cfg.pruning ? 4 : 6;
            cfg.extraRounds = cfg.pruning ? 2 : 0;
        }
        var timing = new PickerTiming(true, true, true, !fixedRounds);
        MyRandom.setRandom(new Random(seed));
        var live = MyRandom.getRandom();
        var token = AITimeoutTracker.arm(System.nanoTime() + 5_000_000_000L, true);
        FlatMonteCarloPicker.Result result;
        try {
            result = FlatMonteCarloPicker.choose(ai, spells, List.of(), cfg, null,
                    FlatMonteCarloPicker.Mode.MAIN, timing);
        } finally {
            AITimeoutTracker.disarm(token);
        }
        timing.finish(result);
        Assert.assertSame(MyRandom.getRandom(), live);
        var expected = new Random(seed);
        expected.nextLong();
        Assert.assertEquals(live.nextLong(), expected.nextLong());
        Assert.assertEquals(ai.getCardsIn(ZoneType.Library).stream().map(Card::getId).toList(), library);
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).stream().map(Card::getId).toList(), hand);
        Assert.assertEquals(game.getCardsIn(ZoneType.Battlefield).stream().map(Card::getId).toList(), board);
        Assert.assertFalse(ai.getCardsIn(ZoneType.Battlefield).stream().anyMatch(Card::isTapped));
        Assert.assertEquals(timing.evidence.snapshot().get("candidates"), 2);
        int returned = result.choice == spells.get(0) ? 0 : 1;
        Assert.assertSame(result.choice, spells.get(returned));
        if (result.decidedByRollouts) {
            Assert.assertEquals(timing.evidence.snapshot().get("selected"), returned);
        } else {
            Assert.assertEquals(returned, 0);
        }
        return Map.of("run", run, "stream", stream, "seed", seed, "hits", hits, "condition", condition,
                "options", names, "returned", returned, "call", timing.snapshot());
    }
}
