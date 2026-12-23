package forge.ai.simulation;

import forge.ai.simulation.RolloutTiming.Stage;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class RolloutTimingTest extends FlatMcTestBase {
    @Test
    public void repeatedStagesAccumulateAndOnlyRealChecksHaveGaps() {
        final var stages = new RolloutTiming();
        stages.begin(110, 100);
        stages.transition(Stage.COPY, 115);
        stages.transition(Stage.FOLLOW_UP, 140);
        stages.check("PLAY_OUT", 145, 145);
        Assert.assertNull(stages.snapshot().get("previousGapNanos"));
        Assert.assertEquals(stages.snapshot().get("lateByNanos"), 0L);
        stages.transition(Stage.SCORE, 148);
        stages.transition(Stage.FOLLOW_UP, 153);
        stages.check("PLAY_OUT", 165, 145);
        stages.transition(null, 167);

        final var row = stages.snapshot();
        final var times = (Map<?, ?>) row.get("nanos");
        Assert.assertEquals(times.get("COPY"), 25L);
        Assert.assertEquals(times.get("FOLLOW_UP"), 22L);
        Assert.assertEquals(times.get("SCORE"), 5L);
        Assert.assertEquals(row.get("startOffsetNanos"), 10L);
        Assert.assertEquals(row.get("lastCheckNanos"), 55L);
        Assert.assertEquals(row.get("previousGapNanos"), 20L);
        Assert.assertEquals(row.get("lateByNanos"), 20L);
    }

    @Test
    public void sessionExpiryDuringRevalidationKeepsThePartialAttemptSeparateFromRolloutExpiry() {
        setUpGame();
        at(PhaseType.MAIN1, ai);
        final var plays = List.of(put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Llanowar Elves", ai, ZoneType.Hand).getFirstSpellAbility());
        plays.forEach(sa -> sa.setActivatingPlayer(ai));
        final var cfg = new FlatMonteCarloPicker.Config();
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        final var timing = new PickerTiming(true, true);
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
        Assert.assertEquals(timing.evidence.snapshot().get("attempts"), List.of());
        Assert.assertNull(timing.evidence.snapshot().get("selected"));
        Assert.assertEquals(result.reason, "deadline");
        Assert.assertEquals(result.rollouts, 0);
        Assert.assertEquals(timing.firstStatus, "AI_DEADLINE");
        final var row = timing.stages.snapshot();
        Assert.assertEquals(row.get("interruptedStage"), Stage.REVALIDATE);
        Assert.assertEquals(row.get("checks"), 0);
        Assert.assertNull(row.get("lastCheckSite"));
        Assert.assertEquals(((Map<?, ?>) row.get("nanos")).get("REVALIDATE"), timing.firstNanos);
    }

    @Test
    public void fullFirstAttemptExcludesSecondCandidateAndPreservesOriginalBoard() {
        setUpGame();
        ai.setTeam(0);
        opp.setTeam(1);
        at(PhaseType.MAIN1, ai);
        put("Forest", 8, ai, ZoneType.Library);
        put("Island", 8, opp, ZoneType.Library);
        put("Forest", 2, ai, ZoneType.Battlefield);
        final var plays = List.of(put("Grizzly Bears", ai, ZoneType.Hand).getFirstSpellAbility(),
                put("Runeclaw Bear", ai, ZoneType.Hand).getFirstSpellAbility());
        plays.forEach(sa -> sa.setActivatingPlayer(ai));
        final var cfg = new FlatMonteCarloPicker.Config();
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = false;
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(30);
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null,
                FlatMonteCarloPicker.Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertEquals(result.rollouts, 2);
        final var evidence = timing.evidence.snapshot();
        final var attempts = (List<?>) evidence.get("attempts");
        Assert.assertEquals(attempts.size(), 2);
        for (int i = 0; i < attempts.size(); i++) {
            final var attempt = (Map<?, ?>) attempts.get(i);
            Assert.assertEquals(attempt.get("round"), 0);
            Assert.assertEquals(attempt.get("candidate"), i);
            Assert.assertEquals(attempt.get("scored"), true);
            Assert.assertTrue((long) attempt.get("nanos") > 0);
            // Each Bear uses all the mana in its own copy. Both main phases pass.
            final var work = (Map<?, ?>) attempt.get("work");
            Assert.assertEquals(work.get("loops"), 2);
            Assert.assertEquals(work.get("choices"), 2);
            Assert.assertEquals(work.get("passes"), 2);
            Assert.assertEquals(work.get("submissions"), 0);
            if (i == 0) {
                Assert.assertEquals(work.get("startOffsetNanos"), timing.stages.snapshot().get("startOffsetNanos"));
            } else {
                Assert.assertTrue((long) work.get("startOffsetNanos") >= timing.checkNanos);
            }
        }
        Assert.assertEquals(((Map<?, ?>) attempts.get(0)).get("nanos"), timing.firstNanos);
        Assert.assertSame(plays.get((int) evidence.get("selected")), result.choice);
        Assert.assertEquals(timing.firstStatus, "SCORED");
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), 2);
        final var times = (Map<?, ?>) timing.stages.snapshot().get("nanos");
        Assert.assertEquals(times.values().stream().mapToLong(n -> (long) n).sum(), timing.firstNanos.longValue());
        for (String key : List.of("COPY", "SHUFFLE", "APPLY", "FOLLOW_UP", "SCORE")) {
            Assert.assertTrue((long) times.get(key) > 0, key);
        }
        Assert.assertTrue(timing.firstNanos <= timing.checkNanos);

        // With two more Forests the other Bear can now be played after either candidate.
        put("Forest", 2, ai, ZoneType.Battlefield);
        final var affordable = new PickerTiming(true, true, true);
        final var second = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null,
                FlatMonteCarloPicker.Mode.MAIN, affordable);
        affordable.finish(second);
        Assert.assertEquals(second.rollouts, 2);
        for (Object attempt : (List<?>) affordable.evidence.snapshot().get("attempts")) {
            final var work = (Map<?, ?>) ((Map<?, ?>) attempt).get("work");
            Assert.assertEquals(work.get("submissions"), 1);
            Assert.assertEquals(work.get("passes"), 2);
            Assert.assertEquals(work.get("choices"), 3);
        }
        Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), 2);
    }
}
