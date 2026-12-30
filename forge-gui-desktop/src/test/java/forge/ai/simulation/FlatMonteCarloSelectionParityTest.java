package forge.ai.simulation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;

import forge.ai.simulation.FlatMonteCarloPicker.Config;
import forge.ai.simulation.FlatMonteCarloPicker.Mode;
import forge.ai.simulation.FlatMonteCarloPicker.Result;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;

/**
 * Native fixed-position selection parity checks for {@link FlatMonteCarloPicker#choose} (ST5e.5d.4c).
 *
 * <p>Exercises the real picker, game copier, simulator, evaluator, and evidence trace across all
 * selection/return paths without duplicating selection logic or mocking game evaluations.
 */
public class FlatMonteCarloSelectionParityTest extends FlatMcTestBase {
    private Config baseConfig(final int rounds, final boolean pruning) {
        final Config cfg = new Config();
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(15);
        cfg.rolloutsPerCandidate = rounds;
        cfg.extraRounds = pruning ? 2 : 0;
        cfg.pruning = pruning;
        cfg.scaleToDevice = false;
        cfg.opponentLookaheadPercent = 0;
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.maxPlayoutPlays = 0;
        cfg.adaptivePlayout = false;
        cfg.guardRollouts();
        return cfg;
    }

    private SpellAbility handSpell(final String name) {
        final SpellAbility sa = put(name, ai, ZoneType.Hand).getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private void addLibraries() {
        put("Plains", 15, ai, ZoneType.Library);
        put("Plains", 15, opp, ZoneType.Library);
    }

    private static List<List<Integer>> attemptOrder(final PickerTiming timing) {
        final List<?> attempts = (List<?>) timing.evidence.snapshot().get("attempts");
        final List<List<Integer>> out = new ArrayList<>(attempts.size());
        for (final Object raw : attempts) {
            final Map<?, ?> row = (Map<?, ?>) raw;
            out.add(List.of((Integer) row.get("round"), (Integer) row.get("candidate")));
        }
        return out;
    }

    private static List<Integer> prunedList(final PickerTiming timing) {
        final List<?> raw = (List<?>) timing.evidence.snapshot().get("pruned");
        final List<Integer> out = new ArrayList<>(raw.size());
        for (final Object value : raw) {
            out.add((Integer) value);
        }
        return out;
    }

    @Test(timeOut = 240_000)
    public void holdAtIndexZeroAndIndexOneReturnHoldWithMatchingEvidence() {
        // Hold at index 0: empty approved list, inferior untargeted extra spell (Wrath of God wiping own Craw Wurm).
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Plains", 4, ai, ZoneType.Battlefield);
        put("Craw Wurm", ai, ZoneType.Battlefield);
        final SpellAbility wrath = handSpell("Wrath of God");

        final PickerTiming zeroTiming = new PickerTiming(true, true, true);
        final Result zeroResult = FlatMonteCarloPicker.choose(
                ai, List.of(), List.of(wrath), baseConfig(1, false), null, Mode.MAIN, zeroTiming);
        zeroTiming.finish(zeroResult);
        Assert.assertTrue(zeroResult.hold, zeroResult.toString());
        Assert.assertNull(zeroResult.choice);
        Assert.assertTrue(zeroResult.decidedByRollouts);
        Assert.assertEquals(zeroResult.reason, "hold");
        Assert.assertNull(zeroResult.target);
        Assert.assertEquals(zeroTiming.evidence.snapshot().get("candidates"), 2);
        Assert.assertEquals(zeroTiming.evidence.snapshot().get("selected"), 0);
        Assert.assertEquals(attemptOrder(zeroTiming), List.of(List.of(0, 0), List.of(0, 1)));

        // Hold at index 1: approved list contains Wrath of God wiping own Craw Wurm, hold is possible via Lightning Bolt.
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Plains", 4, ai, ZoneType.Battlefield);
        put("Mountain", 1, ai, ZoneType.Battlefield);
        put("Craw Wurm", ai, ZoneType.Battlefield);
        final SpellAbility approvedWrath = handSpell("Wrath of God");
        handSpell("Lightning Bolt");
        Assert.assertTrue(FlatMonteCarloPicker.isHoldPossible(ai));

        final Config holdCfg = baseConfig(2, false);
        holdCfg.considerHolding = true;
        final PickerTiming oneTiming = new PickerTiming(true, true, true);
        final Result oneResult = FlatMonteCarloPicker.choose(
                ai, List.of(approvedWrath), List.of(), holdCfg, null, Mode.MAIN, oneTiming);
        oneTiming.finish(oneResult);
        Assert.assertTrue(oneResult.hold, oneResult.toString());
        Assert.assertNull(oneResult.choice);
        Assert.assertTrue(oneResult.decidedByRollouts);
        Assert.assertEquals(oneResult.reason, "hold");
        Assert.assertNull(oneResult.target);
        Assert.assertEquals(oneTiming.evidence.snapshot().get("candidates"), 2);
        Assert.assertEquals(oneTiming.evidence.snapshot().get("selected"), 1);
        Assert.assertEquals(attemptOrder(oneTiming),
                List.of(List.of(0, 0), List.of(0, 1), List.of(1, 0), List.of(1, 1)));
    }

    @Test(timeOut = 240_000)
    public void targetOnlyChangeReturnsTargetOverrideAndPreservesOriginalTargetsWhenGuarded() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Mountain", 1, ai, ZoneType.Battlefield);
        final Card weak = put("Llanowar Elves", opp, ZoneType.Battlefield);
        final Card strong = put("Mantis Rider", opp, ZoneType.Battlefield);
        opp.setLife(20, null);
        final SpellAbility bolt = handSpell("Lightning Bolt");
        Assert.assertTrue(FlatMonteCarloPicker.applyTarget(bolt, weak));

        final Config cfg = baseConfig(2, false);
        cfg.targetVariants = 3;
        cfg.heuristicBonus = 40;
        final PickerTiming timing = new PickerTiming(true, true, true);
        final Result result = FlatMonteCarloPicker.choose(
                ai, List.of(bolt), List.of(), cfg, sa -> FlatMonteCarloPicker.applyTarget(sa, weak), Mode.MAIN, timing);
        timing.finish(result);

        Assert.assertFalse(result.hold, result.toString());
        Assert.assertSame(result.choice, bolt);
        Assert.assertTrue(result.decidedByRollouts);
        Assert.assertEquals(result.reason, "target-override", result.toString());
        Assert.assertSame(result.target, strong, "Bolt should prefer killing Mantis Rider over Llanowar Elves");
        Assert.assertEquals(bolt.getTargets().getTargetCards().size(), 1);
        Assert.assertSame(bolt.getTargets().getTargetCards().get(0), weak,
                "Guarded choose must restore approved targets on exit");
        final int selected = (Integer) timing.evidence.snapshot().get("selected");
        Assert.assertTrue(selected >= 1, "selected index should point to a target variant: " + selected);
        Assert.assertEquals(timing.evidence.snapshot().get("truncated"), false);
    }

    @Test(timeOut = 240_000)
    public void targetVariantsWithoutGuardStillPreserveApprovedTargetsOnExit() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Mountain", 1, ai, ZoneType.Battlefield);
        final Card weak = put("Llanowar Elves", opp, ZoneType.Battlefield);
        put("Hill Giant", opp, ZoneType.Battlefield);
        opp.setLife(20, null);
        final SpellAbility bolt = handSpell("Lightning Bolt");
        Assert.assertTrue(FlatMonteCarloPicker.applyTarget(bolt, weak));

        final Config unguarded = new Config();
        unguarded.budgetNanos = TimeUnit.SECONDS.toNanos(15);
        unguarded.rolloutsPerCandidate = 1;
        unguarded.pruning = false;
        unguarded.scaleToDevice = false;
        unguarded.opponentLookaheadPercent = 0;
        unguarded.targetVariants = 3;
        unguarded.considerHolding = false;
        FlatMonteCarloPicker.choose(ai, List.of(bolt), List.of(), unguarded, null, Mode.MAIN, null);
        Assert.assertSame(bolt.getTargets().getTargetEntities().iterator().next(), weak,
                "Unguarded choose with targetVariants > 0 must restore approved targets on exit");
    }

    @Test(timeOut = 240_000)
    public void twoDifferentNonzeroWinnersReturnOverrideWithMatchingSelectedIndex() {
        // Winner at index 1.
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Forest", 7, ai, ZoneType.Battlefield);
        final SpellAbility goblin1 = handSpell("Grizzly Bears");
        final SpellAbility wurm1 = handSpell("Pelakka Wurm");
        final SpellAbility bear1 = handSpell("Runeclaw Bear");
        final PickerTiming t1 = new PickerTiming(true, true, true);
        final Result r1 = FlatMonteCarloPicker.choose(
                ai, List.of(goblin1, wurm1, bear1), List.of(), baseConfig(2, false), null, Mode.MAIN, t1);
        t1.finish(r1);
        Assert.assertFalse(r1.hold, r1.toString());
        Assert.assertSame(r1.choice, wurm1);
        Assert.assertTrue(r1.decidedByRollouts);
        Assert.assertEquals(r1.reason, "override");
        Assert.assertNull(r1.target);
        Assert.assertEquals(t1.evidence.snapshot().get("selected"), 1);

        // Winner at index 2.
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Forest", 7, ai, ZoneType.Battlefield);
        final SpellAbility goblin2 = handSpell("Grizzly Bears");
        final SpellAbility bear2 = handSpell("Runeclaw Bear");
        final SpellAbility wurm2 = handSpell("Pelakka Wurm");
        final PickerTiming t2 = new PickerTiming(true, true, true);
        final Result r2 = FlatMonteCarloPicker.choose(
                ai, List.of(goblin2, bear2, wurm2), List.of(), baseConfig(2, false), null, Mode.MAIN, t2);
        t2.finish(r2);
        Assert.assertFalse(r2.hold, r2.toString());
        Assert.assertSame(r2.choice, wurm2);
        Assert.assertTrue(r2.decidedByRollouts);
        Assert.assertEquals(r2.reason, "override");
        Assert.assertNull(r2.target);
        Assert.assertEquals(t2.evidence.snapshot().get("selected"), 2);
    }

    @Test(timeOut = 240_000)
    public void earlyWinStopsImmediatelyBeforeRemainingCandidatesAndRounds() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Mountain", 2, ai, ZoneType.Battlefield);
        put("Forest", 2, ai, ZoneType.Battlefield);
        opp.setLife(3, null);
        final SpellAbility bears = handSpell("Grizzly Bears");
        final SpellAbility lethalBolt = handSpell("Lightning Bolt");
        Assert.assertTrue(FlatMonteCarloPicker.applyTarget(lethalBolt, opp));
        final SpellAbility extraBear = handSpell("Runeclaw Bear");

        final PickerTiming timing = new PickerTiming(true, true, true);
        final Result result = FlatMonteCarloPicker.choose(
                ai, List.of(bears, lethalBolt, extraBear), List.of(), baseConfig(3, false), null, Mode.MAIN, timing);
        timing.finish(result);

        Assert.assertFalse(result.hold, result.toString());
        Assert.assertSame(result.choice, lethalBolt);
        Assert.assertTrue(result.decidedByRollouts);
        Assert.assertEquals(result.reason, "wins");
        Assert.assertEquals(result.candidatesEvaluated, 2);
        Assert.assertEquals(result.rollouts, 2);
        Assert.assertEquals(timing.evidence.snapshot().get("selected"), 1);
        Assert.assertEquals(attemptOrder(timing), List.of(List.of(0, 0), List.of(0, 1)));
    }

    @Test(timeOut = 240_000)
    public void failedChallengerIsSkippedWhileFailedBaselineFallsBack() {
        // Non-baseline failure (index 1).
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Forest", 6, ai, ZoneType.Battlefield);
        final SpellAbility bears = handSpell("Grizzly Bears");
        final SpellAbility badWurm = Mockito.spy(handSpell("Craw Wurm"));
        Mockito.doReturn("Unmatched simulation description").when(badWurm).getDescription();

        final PickerTiming challengerTiming = new PickerTiming(true, true, true);
        final Result challengerResult = FlatMonteCarloPicker.choose(
                ai, List.of(bears, badWurm), List.of(), baseConfig(2, false), null, Mode.MAIN, challengerTiming);
        challengerTiming.finish(challengerResult);
        Assert.assertFalse(challengerResult.hold);
        Assert.assertSame(challengerResult.choice, bears);
        Assert.assertTrue(challengerResult.decidedByRollouts);
        Assert.assertEquals(challengerResult.reason, "kept-heuristic");
        Assert.assertEquals(challengerTiming.evidence.snapshot().get("selected"), 0);
        final List<?> attempts = (List<?>) challengerTiming.evidence.snapshot().get("attempts");
        Assert.assertEquals(((Map<?, ?>) attempts.get(0)).get("scored"), true);
        Assert.assertEquals(((Map<?, ?>) attempts.get(1)).get("scored"), false);
        Assert.assertEquals(attemptOrder(challengerTiming), List.of(List.of(0, 0), List.of(0, 1)));

        // Baseline failure (index 0).
        setUpGame();
        at(PhaseType.MAIN2, ai);
        addLibraries();
        put("Forest", 6, ai, ZoneType.Battlefield);
        final SpellAbility badBaseline = Mockito.spy(handSpell("Grizzly Bears"));
        Mockito.doReturn("Unmatched baseline description").when(badBaseline).getDescription();
        final SpellAbility wurm = handSpell("Craw Wurm");

        final PickerTiming baseTiming = new PickerTiming(true, true, true);
        final Result baseResult = FlatMonteCarloPicker.choose(
                ai, List.of(badBaseline, wurm), List.of(), baseConfig(2, false), null, Mode.MAIN, baseTiming);
        baseTiming.finish(baseResult);
        Assert.assertFalse(baseResult.hold);
        Assert.assertSame(baseResult.choice, badBaseline);
        Assert.assertFalse(baseResult.decidedByRollouts);
        Assert.assertEquals(baseResult.reason, "heuristic-unsimulatable");
        Assert.assertNull(baseTiming.evidence.snapshot().get("selected"));
    }

    @Test(timeOut = 240_000)
    public void prunedChallengerMatchesUnprunedChoiceAndNextLiveDraw() {
        final List<Long> nextDraws = new ArrayList<>();
        final List<String> reasons = new ArrayList<>();
        for (final boolean pruning : new boolean[] {true, false}) {
            setUpGame();
            at(PhaseType.MAIN2, ai);
            addLibraries();
            put("Forest", 6, ai, ZoneType.Battlefield);
            final SpellAbility wurm = handSpell("Craw Wurm");
            final SpellAbility bears = handSpell("Grizzly Bears");
            final Random saved = MyRandom.getRandom();
            try {
                MyRandom.setRandom(new Random(2026L));
                final PickerTiming timing = new PickerTiming(true, true, true);
                final Result result = FlatMonteCarloPicker.choose(
                        ai, List.of(wurm, bears), List.of(), baseConfig(3, pruning), null, Mode.MAIN, timing);
                timing.finish(result);
                reasons.add(result.reason);
                Assert.assertSame(result.choice, wurm);
                Assert.assertTrue(result.decidedByRollouts);
                Assert.assertEquals(timing.evidence.snapshot().get("selected"), 0);
                if (pruning) {
                    Assert.assertEquals(result.pruned, 1, "Weak Grizzly Bears challenger must be pruned");
                    Assert.assertEquals(prunedList(timing), List.of(1));
                    Assert.assertEquals(attemptOrder(timing),
                            List.of(List.of(0, 0), List.of(0, 1), List.of(1, 0), List.of(1, 1)));
                } else {
                    Assert.assertEquals(result.pruned, 0);
                    Assert.assertEquals(prunedList(timing), List.of());
                    Assert.assertEquals(result.rollouts, 6);
                }
                nextDraws.add(MyRandom.getRandom().nextLong());
            } finally {
                MyRandom.setRandom(saved);
            }
        }
        Assert.assertEquals(reasons, List.of("kept-heuristic", "kept-heuristic"));
        Assert.assertEquals(nextDraws.get(0), nextDraws.get(1),
                "Pruning ON vs OFF must leave the live MyRandom stream at the exact same next draw");
    }

    @Test(timeOut = 240_000)
    public void majorityVetoRetainsHeuristicDespiteHigherMeanAndSameScoresOverrideWhenLowered() {
        // Transmogrify targeting an own 1/1 either hits Craw Wurm (large win) or Fugitive Wizard (small loss)
        // from a shuffled library containing one of each. With maxPlayoutPlays=0, a split 2-round seed yields
        // mean(Transmogrify) > mean(Grizzly Bears) + bonus yet wins only 1 of 2 paired rounds (50% <= 50%).
        Long vetoSeed = null;
        for (long candidateSeed = 1; candidateSeed <= 50 && vetoSeed == null; candidateSeed++) {
            final Result probe = runTransmogrifyVsBears(candidateSeed, 50);
            final Result relaxed = runTransmogrifyVsBears(candidateSeed, 40);
            if ("kept-heuristic".equals(probe.reason) && "override".equals(relaxed.reason)) {
                vetoSeed = candidateSeed;
            }
        }
        Assert.assertNotNull(vetoSeed, "Expected to find a deterministic 2-round split-draw seed within 1..50");

        final Result vetoed = runTransmogrifyVsBears(vetoSeed, 50);
        final Result allowed = runTransmogrifyVsBears(vetoSeed, 40);
        Assert.assertTrue(vetoed.decidedByRollouts);
        Assert.assertEquals(vetoed.reason, "kept-heuristic");
        Assert.assertEquals(vetoed.choice.getHostCard().getName(), "Grizzly Bears");
        Assert.assertTrue(allowed.decidedByRollouts);
        Assert.assertEquals(allowed.reason, "override");
        Assert.assertEquals(allowed.choice.getHostCard().getName(), "Transmogrify");
    }

    private Result runTransmogrifyVsBears(final long seed, final int majorityPercent) {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        put("Plains", 8, ai, ZoneType.Library);
        put("Fugitive Wizard", 1, ai, ZoneType.Library);
        put("Emrakul, the Aeons Torn", 1, ai, ZoneType.Library);
        put("Plains", 15, opp, ZoneType.Library);
        put("Mountain", 4, ai, ZoneType.Battlefield);
        put("Forest", 2, ai, ZoneType.Battlefield);
        final Card fodder = put("Fugitive Wizard", ai, ZoneType.Battlefield);
        final SpellAbility bears = handSpell("Grizzly Bears");
        final SpellAbility transmogrify = handSpell("Transmogrify");
        Assert.assertTrue(FlatMonteCarloPicker.applyTarget(transmogrify, fodder));
        final Config cfg = baseConfig(2, false);
        cfg.heuristicBonus = 40;
        cfg.overrideMajorityPercent = majorityPercent;
        final Random saved = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(seed));
            return FlatMonteCarloPicker.choose(ai, List.of(bears, transmogrify), List.of(), cfg, null, Mode.MAIN, null);
        } finally {
            MyRandom.setRandom(saved);
        }
    }
}
