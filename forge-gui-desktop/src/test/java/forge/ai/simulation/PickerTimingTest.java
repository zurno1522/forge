package forge.ai.simulation;

import forge.ai.AiController;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

public class PickerTimingTest extends FlatMcTestBase {
    @Test
    public void interruptedRevalidationKeepsTheHeuristicAndDebitsTheUnfinishedAttempt() {
        setUpGame();
        at(PhaseType.MAIN1, ai);
        final var plays = List.of(put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Runeclaw Bear", ai, ZoneType.Hand).getFirstSpellAbility());
        plays.forEach(sa -> sa.setActivatingPlayer(ai));
        final var cfg = new FlatMonteCarloPicker.Config();
        cfg.considerHolding = false;
        cfg.targetVariants = 0;
        cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, cfg.turnBudgetNanos, true);
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, sa -> {
            final Object token = AITimeoutTracker.arm(System.nanoTime(), false);
            try {
                AITimeoutTracker.check();
                return true;
            } finally {
                AITimeoutTracker.disarm(token);
            }
        }, FlatMonteCarloPicker.Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertSame(result.choice, plays.get(0));
        Assert.assertEquals(result.reason, "deadline");
        Assert.assertEquals(result.rollouts, 0);
        Assert.assertEquals(timing.firstStatus, "AI_DEADLINE");
        Assert.assertTrue(cfg.chargeNanos(result) >= timing.buildNanos + timing.firstNanos);
        Assert.assertEquals(cfg.chargeNanos(result), cfg.turnClock.elapsed);
    }

    @Test
    public void exhaustedSetupStopsEveryReactiveModeAndAttackBeforeCopying() {
        setUpGame();
        final var instant = put("Lightning Bolt", ai, ZoneType.Hand).getFirstSpellAbility();
        instant.setActivatingPlayer(ai);
        put("Grizzly Bears", ai, ZoneType.Battlefield).setSickness(false);
        for (var mode : List.of(FlatMonteCarloPicker.Mode.RESPOND, FlatMonteCarloPicker.Mode.END_STEP,
                FlatMonteCarloPicker.Mode.BLOCKED, FlatMonteCarloPicker.Mode.ATTACK)) {
            final var cfg = new FlatMonteCarloPicker.Config();
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, 1, true);
            final var timing = new PickerTiming(true, true);
            final FlatMonteCarloPicker.Result result;
            if (mode == FlatMonteCarloPicker.Mode.ATTACK) {
                at(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
                result = FlatMonteCarloPicker.chooseAttack(ai, game.getPhaseHandler().getCombat(), cfg, timing);
            } else {
                result = FlatMonteCarloPicker.choose(ai, List.of(instant), List.of(), cfg, null, mode, timing);
            }
            timing.finish(result);
            Assert.assertEquals(result.reason, "no-time", mode.name());
            Assert.assertEquals(timing.limitNanos, Long.valueOf(1L));
            Assert.assertNull(timing.firstNanos);
            Assert.assertTrue(cfg.chargeNanos(result) >= timing.buildNanos);
        }
    }

    @Test
    public void clipAfterEndStepAndHardExtensionsAndRespectShorterAiAllowance() {
        final var cfg = new FlatMonteCarloPicker.Config();
        cfg.budgetNanos = 600_000_000L;
        cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, 300_000_000L, false);
        Assert.assertEquals(cfg.hardLimit(cfg.softBudget(Long.MAX_VALUE)), 1_200_000_000L);
        cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, 300_000_000L, true);
        Assert.assertEquals(cfg.softBudget(Long.MAX_VALUE), 300_000_000L);
        Assert.assertEquals(cfg.hardLimit(cfg.softBudget(Long.MAX_VALUE)), 300_000_000L);
        Assert.assertEquals(cfg.hardLimit(cfg.softBudget(299_999_999L)), 299_999_998L);
        cfg.budgetNanos = 150_000_000L;
        Assert.assertEquals(cfg.hardLimit(cfg.softBudget(Long.MAX_VALUE)), 300_000_000L);
    }

    @Test
    public void evenAnUncontestedAttackDebitsConstructionOnlyInTheBoundedArm() {
        setUpGame();
        at(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
        for (boolean bounded : List.of(false, true)) {
            final var cfg = new FlatMonteCarloPicker.Config();
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, cfg.turnBudgetNanos, bounded);
            final var timing = new PickerTiming();
            final var result = FlatMonteCarloPicker.chooseAttack(ai, game.getPhaseHandler().getCombat(), cfg, timing);
            timing.finish(result);
            Assert.assertEquals(result.reason, "single-candidate");
            Assert.assertTrue(cfg.turnClock.elapsed >= timing.buildNanos);
            Assert.assertTrue(cfg.turnClock.elapsed > 0);
            Assert.assertEquals(cfg.chargeNanos(result), bounded ? cfg.turnClock.elapsed : 0L);
        }
    }

    @Test
    public void deckPlanAffectsPlayoutLengthButSharesTheSameClockForAnIdenticalChoice() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        put("Forest", 2, ai, ZoneType.Battlefield);
        final var plays = List.of(put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Runeclaw Bear", ai, ZoneType.Hand).getFirstSpellAbility());
        plays.forEach(sa -> sa.setActivatingPlayer(ai));
        final var reference = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        for (var archetype : DeckPlan.Archetype.values()) {
            final var controller = new AiController(ai, game) {
                @Override
                public DeckPlan deckPlan(Player player) {
                    return DeckPlan.of(archetype);
                }
            };
            final var cfg = FlatMonteCarloPicker.Config.fromProfile(controller, ai);
            Assert.assertEquals(cfg.turnBudgetNanos, reference.turnBudgetNanos, archetype.name());
            cfg.considerHolding = false;
            cfg.rolloutsPerCandidate = 1;
            cfg.pruning = false;
            final var timing = new PickerTiming(true, true);
            final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null,
                    FlatMonteCarloPicker.Mode.MAIN, timing);
            timing.finish(result);
            // Verify the deadlines actually used, independent of host speed and who won the comparison.
            Assert.assertEquals(timing.budgetNanos, Long.valueOf(reference.budgetNanos), archetype.name());
            Assert.assertEquals(timing.limitNanos, Long.valueOf(2 * reference.budgetNanos), archetype.name());
            cfg.turnClock = new FlatMonteCarloPicker.TurnClock(cfg.turnBudgetNanos, 300_000_000L, true);
            final var bounded = new PickerTiming(true, true);
            bounded.finish(FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null,
                    FlatMonteCarloPicker.Mode.MAIN, bounded));
            Assert.assertEquals(bounded.limitNanos, Long.valueOf(300_000_000L), archetype.name());
            Assert.assertEquals(bounded.evidence.snapshot().get("playCap"), timing.evidence.snapshot().get("playCap"));
            final int cap = archetype == DeckPlan.Archetype.COMBO
                    ? Math.max(cfg.comboPlayoutPlays, cfg.maxPlayoutPlays) : cfg.maxPlayoutPlays;
            Assert.assertEquals(timing.evidence.snapshot().get("playCap"), cap, archetype.name());
        }
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), 2);
    }

    @Test
    public void secondCandidateChecksTimeBeforeMemoryAndAllowsExactFit() {
        final PickerTiming late = new PickerTiming();
        Assert.assertFalse(FlatMonteCarloPicker.canStartNext(111, 10, 120, () -> {
            throw new AssertionError("memory check after time rejection");
        }, 100, late));
        Assert.assertEquals(late.gate, "TIME");
        Assert.assertEquals(late.checkNanos.longValue(), 11L);

        final PickerTiming memory = new PickerTiming();
        Assert.assertFalse(FlatMonteCarloPicker.canStartNext(110, 10, 120, () -> true, 100, memory));
        Assert.assertEquals(memory.gate, "MEMORY");
        final PickerTiming fit = new PickerTiming();
        Assert.assertTrue(FlatMonteCarloPicker.canStartNext(110, 10, 120, () -> false, 100, fit));
        Assert.assertEquals(fit.gate, "ALLOWED");
    }

    @Test
    public void timedSearchPreservesRevalidationOrderChoiceAndRandomStream() {
        setUpGame();
        at(PhaseType.MAIN1, ai);
        final List<SpellAbility> plays = List.of(put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Llanowar Elves", ai, ZoneType.Hand).getFirstSpellAbility());
        plays.forEach(sa -> sa.setActivatingPlayer(ai));
        final FlatMonteCarloPicker.Config cfg = new FlatMonteCarloPicker.Config();
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(10);
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = false;
        final List<SpellAbility> order = new ArrayList<>();
        final Random original = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(73));
            final Random live = MyRandom.getRandom();
            final var plain = FlatMonteCarloPicker.choose(ai, plays, cfg, sa -> {
                order.add(sa);
                return false;
            });
            Assert.assertSame(MyRandom.getRandom(), live);
            final long next = live.nextLong();
            final Random expected = new Random(73);
            expected.nextLong(); // Only the base seed for the decision comes from the live game.
            Assert.assertEquals(next, expected.nextLong());
            Assert.assertEquals(order, plays);
            order.clear();
            MyRandom.setRandom(new Random(73));
            final Random timedLive = MyRandom.getRandom();
            final PickerTiming timing = new PickerTiming(true);
            final var timed = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, sa -> {
                order.add(sa);
                return false;
            }, FlatMonteCarloPicker.Mode.MAIN, timing);
            timing.finish(timed);
            Assert.assertSame(MyRandom.getRandom(), timedLive);
            Assert.assertEquals(MyRandom.getRandom().nextLong(), next);
            Assert.assertEquals(order, plays);
            Assert.assertSame(timed.choice, plays.get(0));
            Assert.assertSame(timed.choice, plain.choice);
            Assert.assertEquals(timed.reason, plain.reason);
            Assert.assertEquals(timed.reason, "heuristic-unsimulatable");
            Assert.assertEquals(timed.rollouts, 2);
            Assert.assertEquals(timing.firstStatus, "REVALIDATION_FAILED");
            Assert.assertEquals(timing.gate, "ALLOWED");
            Assert.assertTrue(timing.buildNanos + timing.firstNanos <= timing.checkNanos);
            Assert.assertTrue(timing.checkNanos + timing.firstNanos <= timing.limitNanos);
            Assert.assertEquals(timing.snapshot().get("reason"), timed.reason);
        } finally {
            MyRandom.setRandom(original);
        }
    }

    @Test
    public void unpayableFirstPlayKeepsTheHeuristicEvenWithAPayableAlternative() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        final var forest = put("Forest", ai, ZoneType.Battlefield);
        final SpellAbility bears = put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility();
        final SpellAbility elves = put("Llanowar Elves", ai, ZoneType.Hand).getFirstSpellAbility();
        bears.setActivatingPlayer(ai);
        elves.setActivatingPlayer(ai);

        // Both plays pass revalidation. Only the second can be paid for in a copy.
        Assert.assertFalse(GameSimulator.forRollout(game, ai, false).applySpellAbility(bears));
        final FlatMonteCarloPicker.Config cfg = new FlatMonteCarloPicker.Config();
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(10);
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = false;
        final PickerTiming timing = new PickerTiming(true);
        final var result = FlatMonteCarloPicker.choose(ai, List.of(bears, elves), List.of(),
                cfg, sa -> true, FlatMonteCarloPicker.Mode.MAIN, timing);
        timing.finish(result);

        Assert.assertEquals(timing.firstStatus, "NO_SCORE");
        Assert.assertEquals(timing.gate, "ALLOWED");
        Assert.assertEquals(result.rollouts, 2);
        Assert.assertEquals(result.reason, "heuristic-unsimulatable");
        Assert.assertFalse(result.decidedByRollouts);
        Assert.assertSame(result.choice, bears);

        // Reverse the order so the first-attempt diagnostic covers the affordable play.
        final PickerTiming reversed = PickerTiming.research();
        final var control = FlatMonteCarloPicker.choose(ai, List.of(elves, bears), List.of(),
                cfg, sa -> true, FlatMonteCarloPicker.Mode.MAIN, reversed);
        reversed.finish(control);
        Assert.assertEquals(reversed.firstStatus, "SCORED");
        Assert.assertSame(control.choice, elves);
        // Two attempts, only one usable score. The native flag alone cannot establish a comparison.
        Assert.assertTrue(control.decidedByRollouts);
        Assert.assertFalse(timing.snapshot().containsKey("evidence"));
        final var evidence = (Map<?, ?>) reversed.snapshot().get("evidence");
        Assert.assertEquals(evidence.get("candidates"), 2);
        Assert.assertEquals(evidence.get("selected"), 0);
        final var attempts = (List<?>) evidence.get("attempts");
        Assert.assertEquals(attempts.size(), 2);
        Assert.assertEquals(((Map<?, ?>) attempts.get(0)).get("scored"), true);
        Assert.assertEquals(((Map<?, ?>) attempts.get(1)).get("scored"), false);
        Assert.assertFalse(((Map<?, ?>) ((Map<?, ?>) attempts.get(0)).get("work")).containsKey("failure"));
        Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) attempts.get(1)).get("work")).get("failure"), "PAYMENT_FAILED");
        Assert.assertFalse(forest.isTapped());
        Assert.assertTrue(bears.getHostCard().isInZone(ZoneType.Hand));
        Assert.assertTrue(elves.getHostCard().isInZone(ZoneType.Hand));
    }
}
