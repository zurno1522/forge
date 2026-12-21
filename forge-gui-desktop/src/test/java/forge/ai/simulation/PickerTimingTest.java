package forge.ai.simulation;

import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

public class PickerTimingTest extends FlatMcTestBase {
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
}
