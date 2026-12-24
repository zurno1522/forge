package forge.ai.simulation;

import forge.ai.AiController;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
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
        final PickerTiming reversed = new PickerTiming(true, true);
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
        Assert.assertFalse(forest.isTapped());
        Assert.assertTrue(bears.getHostCard().isInZone(ZoneType.Hand));
        Assert.assertTrue(elves.getHostCard().isInZone(ZoneType.Hand));
    }
}
