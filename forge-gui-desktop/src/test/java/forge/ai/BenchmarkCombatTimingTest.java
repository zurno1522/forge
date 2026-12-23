package forge.ai;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.concurrent.atomic.AtomicLong;

public class BenchmarkCombatTimingTest {
    @Test(groups = {"UnitTest", "fast"})
    public void nestedPredictionsChargeOnlyTheOuterIntervalAndClearWorkerState() {
        final AtomicLong clock = new AtomicLong(100);
        final BenchmarkCombatTiming timing = new BenchmarkCombatTiming(clock::get);
        timing.begin();
        try {
            clock.set(110);
            final var outer = BenchmarkCombatTiming.enterPrediction();
            clock.set(115);
            final var nested = BenchmarkCombatTiming.enterPrediction();
            clock.set(120);
            nested.leavePrediction(true, true);
            clock.set(130);
            outer.leavePrediction(true, false);

            clock.set(145);
            final var empty = BenchmarkCombatTiming.enterPrediction();
            clock.set(148);
            empty.leavePrediction(true, true);
            clock.set(150);
            final var aborted = BenchmarkCombatTiming.enterPrediction();
            clock.set(155);
            aborted.leavePrediction(false, true);
        } finally {
            clock.set(160);
            timing.finish(2);
        }
        Assert.assertNull(BenchmarkCombatTiming.enterPrediction());
        Assert.assertEquals(timing.line(true, 33, AiPriorityWorkers.GetOutcome.RETURNED),
                "COMBAT_WORKER_V1 COPY 33 RETURNED EXPIRED 60 3 1 1 28");
    }
}
