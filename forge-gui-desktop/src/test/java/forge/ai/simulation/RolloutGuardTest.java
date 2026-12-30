package forge.ai.simulation;

import forge.ai.AiController.CopiedChoiceSignals;
import forge.ai.simulation.FlatMonteCarloPicker.Config;
import forge.ai.simulation.FlatMonteCarloPicker.Mode;
import forge.ai.simulation.RolloutGuard.Site;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class RolloutGuardTest extends FlatMcTestBase {
    private Config config() {
        Config cfg = new Config();
        cfg.budgetNanos = TimeUnit.SECONDS.toNanos(10);
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = false;
        cfg.scaleToDevice = false;
        cfg.opponentLookaheadPercent = 0;
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.guardRollouts();
        return cfg;
    }

    private SpellAbility spell(String name) {
        final SpellAbility sa = put(name, ai, ZoneType.Hand).getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private List<SpellAbility> bears() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        put("Forest", 2, ai, ZoneType.Battlefield);
        return List.of(spell("Grizzly Bears"), spell("Runeclaw Bear"));
    }

    private Map<?, ?> work(PickerTiming timing, int index) {
        final List<?> attempts = (List<?>) timing.evidence.snapshot().get("attempts");
        return (Map<?, ?>) ((Map<?, ?>) attempts.get(index)).get("work");
    }

    @Test
    public void workloadFinishesTheScheduledRoundsButStillHonorsAnEnclosingDeadline() {
        final var plays = bears();
        final Config cfg = new Config();
        cfg.pruning = false;
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        cfg.rolloutsPerCandidate = 3;
        cfg.budgetNanos = 1;
        cfg.turnClock = FlatMonteCarloPicker.TurnClock.workload(1, 0);
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertEquals(result.rollouts, 6);
        Assert.assertEquals(timing.gate, "ALLOWED");
        Assert.assertNull(timing.limitNanos);
        Assert.assertTrue(cfg.chargeNanos(result) > 1L);

        final Object token = AITimeoutTracker.arm(System.nanoTime(), false);
        try {
            final var interrupted = FlatMonteCarloPicker.choose(ai, plays, cfg, null);
            Assert.assertEquals(interrupted.reason, "deadline");
            Assert.assertFalse(interrupted.decidedByRollouts);
            Assert.assertSame(interrupted.choice, plays.get(0));
        } finally {
            AITimeoutTracker.disarm(token);
        }
    }

    @Test
    public void expiredCopyOrPlayPreventsFurtherStepsAndRestoresLiveRandomness() {
        final var plays = bears();
        for (Site stop : List.of(Site.AFTER_COPY, Site.AFTER_SHUFFLE, Site.AFTER_APPLY, Site.AFTER_CHOICE)) {
            final Config cfg = config();
            final List<Site> seen = new ArrayList<>();
            cfg.boundaryClock = site -> {
                seen.add(site);
                return site == stop ? Long.MAX_VALUE : System.nanoTime();
            };
            final var timing = new PickerTiming(true, true, true);
            final var random = MyRandom.getRandom();
            final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
            timing.finish(result);
            Assert.assertEquals(seen.get(seen.size() - 1), stop);
            Assert.assertEquals(work(timing, 0).get("stopSite"), stop);
            Assert.assertFalse(work(timing, 0).containsKey("checks"));
            Assert.assertEquals(timing.firstStatus, "BOUNDARY_LIMIT");
            Assert.assertEquals(timing.gate, "BOUNDARY");
            Assert.assertEquals(result.rollouts, 1);
            Assert.assertFalse(result.decidedByRollouts);
            Assert.assertSame(result.choice, plays.get(0));
            Assert.assertSame(MyRandom.getRandom(), random);
            Assert.assertEquals(ai.getCardsIn(ZoneType.Hand).size(), 2);
            Assert.assertEquals(ai.getCreaturesInPlay().size(), 0);
        }
    }

    @Test
    public void revalidationDoesNotLeakLiveRandomnessAcrossRoundCounts() {
        final List<Long> afterLiveDraw = new ArrayList<>();
        for (int rounds : new int[] {1, 4}) {
            final var plays = bears();
            final java.util.Random saved = MyRandom.getRandom();
            try {
                MyRandom.setRandom(new java.util.Random(12345L));
                final Config cfg = config();
                cfg.rolloutsPerCandidate = rounds;
                final AtomicInteger rechecks = new AtomicInteger();
                FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, sa -> {
                    rechecks.incrementAndGet();
                    MyRandom.getRandom().nextInt(100);
                    MyRandom.getRandom().nextLong();
                    return true;
                }, Mode.MAIN, null);
                Assert.assertTrue(rechecks.get() >= rounds * 2);
                afterLiveDraw.add(MyRandom.getRandom().nextLong());
            } finally {
                MyRandom.setRandom(saved);
            }
        }
        Assert.assertEquals(afterLiveDraw.get(1), afterLiveDraw.get(0),
                "Extra rollout rounds must not advance the live MyRandom stream during revalidation");

        final var plays = bears();
        final java.util.Random live = MyRandom.getRandom();
        final java.util.concurrent.atomic.AtomicReference<Object> token = new java.util.concurrent.atomic.AtomicReference<>();
        try {
            final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), config(), sa -> {
                MyRandom.getRandom().nextLong();
                token.compareAndSet(null, AITimeoutTracker.arm(System.nanoTime() - 1, false));
                AITimeoutTracker.check();
                return true;
            }, Mode.MAIN, null);
            Assert.assertEquals(result.reason, "deadline");
            Assert.assertSame(MyRandom.getRandom(), live);
        } finally {
            if (token.get() != null) {
                AITimeoutTracker.disarm(token.get());
            }
        }
    }

    @Test
    public void buildCandidatesRevalidationDoesNotScaleLiveRandomnessWithTargetVariants() {
        final List<Long> nextDraw = new ArrayList<>();
        for (int extraSpell : new int[] {0, 1}) {
            setUpGame();
            at(PhaseType.MAIN2, ai);
            put("Mountain", 3, ai, ZoneType.Battlefield);
            put("Grizzly Bears", ai, ZoneType.Battlefield);
            final List<SpellAbility> plays = new ArrayList<>();
            plays.add(spell("Lightning Bolt"));
            if (extraSpell == 1) {
                plays.add(spell("Shock"));
            } else {
                plays.add(spell("Raging Goblin"));
            }
            final java.util.Random saved = MyRandom.getRandom();
            try {
                MyRandom.setRandom(new java.util.Random(777L));
                final Config cfg = config();
                cfg.targetVariants = 2;
                cfg.rolloutsPerCandidate = 1;
                final AtomicInteger buildRechecks = new AtomicInteger();
                FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, sa -> {
                    buildRechecks.incrementAndGet();
                    MyRandom.getRandom().nextInt(100);
                    MyRandom.getRandom().nextLong();
                    MyRandom.getRandom().nextInt(50);
                    return true;
                }, Mode.MAIN, null);
                Assert.assertTrue(buildRechecks.get() >= 2);
                nextDraw.add(MyRandom.getRandom().nextLong());
            } finally {
                MyRandom.setRandom(saved);
            }
        }
        Assert.assertEquals(nextDraw.get(1), nextDraw.get(0),
                "Target-variant revalidation must consume only the single shared baseSeed draw");
    }

    @Test
    public void aChosenFollowUpCanExpireBeforeSubmission() {
        final var plays = bears();
        put("Forest", 2, ai, ZoneType.Battlefield);
        final Config cfg = config();
        cfg.boundaryClock = site -> site == Site.AFTER_CHOICE ? Long.MAX_VALUE : System.nanoTime();
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
        timing.finish(result);
        final var counts = work(timing, 0);
        Assert.assertEquals(counts.get("stopSite"), Site.AFTER_CHOICE);
        Assert.assertEquals(counts.get("choices"), 1);
        Assert.assertEquals(counts.get("passes"), 0);
        Assert.assertEquals(counts.get("submissions"), 0);
        Assert.assertFalse(result.decidedByRollouts);
    }

    @Test
    public void attackDeclarationExpiresInTheCopyWithoutAdvancingLiveCombat() {
        setUpGame();
        at(PhaseType.COMBAT_DECLARE_ATTACKERS, ai);
        put("Grizzly Bears", ai, ZoneType.Battlefield).setSickness(false);
        final var combat = game.getPhaseHandler().getCombat();
        final Config cfg = config();
        cfg.boundaryClock = site -> site == Site.AFTER_APPLY ? Long.MAX_VALUE : System.nanoTime();
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.chooseAttack(ai, combat, cfg, timing);
        timing.finish(result);
        Assert.assertEquals(work(timing, 0).get("stopSite"), Site.AFTER_APPLY);
        Assert.assertFalse(result.decidedByRollouts);
        Assert.assertTrue(combat.getAttackers().isEmpty());
        Assert.assertTrue(game.getPhaseHandler().is(PhaseType.COMBAT_DECLARE_ATTACKERS));
    }

    @Test
    public void lateChallengerScoreCannotDecideTheComparison() {
        final var plays = bears();
        final Config cfg = config();
        final AtomicInteger scores = new AtomicInteger();
        cfg.boundaryClock = site -> site == Site.AFTER_SCORE && scores.incrementAndGet() == 2
                ? Long.MAX_VALUE : System.nanoTime();
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertEquals(scores.get(), 2);
        Assert.assertEquals(timing.firstStatus, "SCORED");
        Assert.assertNull(work(timing, 0).get("stopSite"));
        Assert.assertEquals(work(timing, 1).get("stopSite"), Site.AFTER_SCORE);
        Assert.assertEquals(result.reason, "no-time");
        Assert.assertFalse(result.decidedByRollouts);
        Assert.assertSame(result.choice, plays.get(0));
    }

    @Test
    public void passingInFirstMainCanExpireAtCombatWithoutMakingAChoice() {
        setUpGame();
        at(PhaseType.MAIN1, ai);
        put("Forest", 2, ai, ZoneType.Battlefield);
        final Config cfg = config();
        cfg.extraCandidates = 1;
        cfg.boundaryClock = site -> site == Site.AFTER_ADVANCE ? Long.MAX_VALUE : System.nanoTime();
        final var timing = new PickerTiming(true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, List.of(), List.of(spell("Grizzly Bears")),
                cfg, null, Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertTrue(result.hold);
        Assert.assertFalse(result.decidedByRollouts);
        Assert.assertEquals(work(timing, 0).get("stopSite"), Site.AFTER_ADVANCE);
        Assert.assertEquals(work(timing, 0).get("choices"), 0);
        Assert.assertTrue(game.getPhaseHandler().is(PhaseType.MAIN1));
    }

    @Test
    public void expiryWithoutProfilingRestoresTargetsAndAnOnTimeLethalStillWins() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        put("Mountain", ai, ZoneType.Battlefield);
        opp.setLife(3, null);
        final var bolt = spell("Lightning Bolt");
        bolt.getTargets().add(ai);
        final var plays = List.of(bolt, spell("Shock"));
        final Config cfg = config();
        cfg.boundaryClock = site -> site == Site.AFTER_REVALIDATE ? Long.MAX_VALUE : System.nanoTime();
        final var stopped = FlatMonteCarloPicker.choose(ai, plays, cfg, sa -> {
            sa.resetTargets();
            return sa.getTargets().add(opp);
        });
        Assert.assertFalse(stopped.decidedByRollouts);
        Assert.assertSame(bolt.getTargets().get(0), ai);
        cfg.guardRollouts();
        final var win = FlatMonteCarloPicker.choose(ai, plays, cfg, sa -> {
            sa.resetTargets();
            return sa.getTargets().add(opp);
        });
        Assert.assertEquals(win.reason, "wins");
        Assert.assertEquals(win.rollouts, 1);
        Assert.assertSame(bolt.getTargets().get(0), ai);
        Assert.assertEquals(opp.getLife(), 3);
    }

    private Config trial(FlatMonteCarloPicker.PairPolicy policy) {
        Config cfg = config();
        cfg.rolloutsPerCandidate = 3;
        cfg.turnClock = new FlatMonteCarloPicker.TurnClock(20_000_000_000L, 20_000_000_000L, true);
        cfg.compareFirstPair(policy);
        return cfg;
    }

    @Test
    public void reservationUsesOnlyPostSetupTimeAndPreservesExactFit() {
        var policy = FlatMonteCarloPicker.PairPolicy.CARRYOVER;
        Assert.assertEquals(policy.firstLimit(3, 14), 8L);
        Assert.assertEquals(policy.firstLimit(13, 14), 13L);
        Assert.assertEquals(policy.firstLimit(14, 14), 14L);
        var guard = new RolloutGuard(policy.firstLimit(3, 14), site -> 8L, null);
        guard.check(Site.AFTER_SCORE);
        Assert.assertFalse(guard.finish(8));
        Assert.assertTrue(guard.finish(9));
    }

    @Test
    public void bothTrialArmsStopAtOnePairAndNeverRecommendAgainstAFailedChallenger() {
        var plays = bears();
        for (var policy : FlatMonteCarloPicker.PairPolicy.values()) {
            var cfg = trial(policy);
            var timing = new PickerTiming(true, true, true);
            var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
            timing.finish(result);
            Assert.assertEquals(result.rollouts, 2);
            Assert.assertTrue(result.decidedByRollouts);
            long setup = (long) work(timing, 0).get("startOffsetNanos");
            long expected = policy == FlatMonteCarloPicker.PairPolicy.PROJECTED
                    ? timing.limitNanos : setup + (timing.limitNanos - setup) / 2;
            Assert.assertEquals(timing.firstLimitNanos.longValue(), expected);
            var failed = FlatMonteCarloPicker.choose(ai, plays, cfg, sa -> sa == plays.get(0));
            Assert.assertEquals(failed.reason, "challenger-unsimulatable");
            Assert.assertFalse(failed.decidedByRollouts);
            Assert.assertSame(failed.choice, plays.get(0));
        }
    }

    @Test
    public void carryoverAppliesOnlyToTwoOptionsAndRejectsALateChallenger() {
        var plays = bears();
        var cfg = trial(FlatMonteCarloPicker.PairPolicy.CARRYOVER);
        var wider = List.of(plays.get(0), plays.get(1), spell("Bear Cub"));
        var wideResult = FlatMonteCarloPicker.choose(ai, wider, cfg, null);
        Assert.assertEquals(wideResult.rollouts, 9);
        final AtomicInteger scores = new AtomicInteger();
        cfg.boundaryClock = site -> site == Site.AFTER_SCORE && scores.incrementAndGet() == 2
                ? Long.MAX_VALUE : System.nanoTime();
        var interrupted = FlatMonteCarloPicker.choose(ai, plays, cfg, null);
        Assert.assertEquals(interrupted.reason, "no-time");
        Assert.assertFalse(interrupted.decidedByRollouts);
        Assert.assertSame(interrupted.choice, plays.get(0));
    }

    @Test
    public void shortPairSharesOneChoiceAcrossBothMainPhasesAndResetsForEachOption() {
        var plays = bears();
        at(PhaseType.MAIN1, ai);
        for (var policy : List.of(FlatMonteCarloPicker.PairPolicy.CARRYOVER,
                FlatMonteCarloPicker.PairPolicy.SHORTPAIR)) {
            var cfg = trial(policy);
            var timing = new PickerTiming(true, true, true);
            var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
            Assert.assertTrue(result.decidedByRollouts);
            for (int i = 0; i < 2; i++) {
                var attempt = work(timing, i);
                // Both spells spend the two Forests. Passing before combat consumes the short horizon.
                Assert.assertEquals(attempt.get("loops"), 2);
                int expected = policy == FlatMonteCarloPicker.PairPolicy.SHORTPAIR ? 1 : 2;
                Assert.assertEquals(attempt.get("choices"), expected);
                Assert.assertEquals(attempt.get("passes"), expected);
            }
            Assert.assertTrue(game.getPhaseHandler().is(PhaseType.MAIN1));
        }
    }

    @Test
    public void shortPairPreservesZeroDepthAndLimitsActualSubmissionsWithoutDiagnostics() {
        var plays = bears();
        put("Forest", 2, ai, ZoneType.Battlefield);
        var cfg = trial(FlatMonteCarloPicker.PairPolicy.SHORTPAIR);
        final AtomicInteger submitted = new AtomicInteger();
        cfg.boundaryClock = site -> {
            if (site == Site.AFTER_PLAY) { submitted.incrementAndGet(); }
            return System.nanoTime();
        };
        var result = FlatMonteCarloPicker.choose(ai, plays, cfg, null);
        Assert.assertTrue(result.decidedByRollouts);
        Assert.assertEquals(submitted.get(), 2);
        cfg.maxPlayoutPlays = cfg.comboPlayoutPlays = 0;
        var timing = new PickerTiming(true, true, true);
        result = FlatMonteCarloPicker.choose(ai, plays, List.of(), cfg, null, Mode.MAIN, timing);
        Assert.assertTrue(result.decidedByRollouts);
        Assert.assertEquals(work(timing, 0).get("choices"), 0);
        Assert.assertEquals(work(timing, 1).get("choices"), 0);
        Assert.assertEquals(submitted.get(), 2);
    }

    @Test
    public void operationChecksFollowBothRealCandidatesThroughCleanup() {
        final var plays = bears();
        final var timing = new PickerTiming(true, true, true, true);
        final var result = FlatMonteCarloPicker.choose(ai, plays, List.of(), config(), null, Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertEquals(result.rollouts, 2);
        final List<?> attempts = (List<?>) timing.evidence.snapshot().get("attempts");
        for (int i = 0; i < 2; i++) {
            final var data = work(timing, i);
            Assert.assertEquals(data.get("checksTruncated"), false);
            final List<?> checks = (List<?>) data.get("checks");
            long last = 0;
            final List<Site> sites = new ArrayList<>();
            for (Object item : checks) {
                final Map<?, ?> check = (Map<?, ?>) item;
                final long elapsed = (long) check.get("offsetNanos");
                Assert.assertTrue(elapsed >= last);
                last = elapsed;
                sites.add((Site) check.get("site"));
                Assert.assertEquals(check.get("workerTimeouts"), 0L);
            }
            Assert.assertEquals(sites.get(0), Site.BEFORE_REVALIDATE);
            Assert.assertTrue(sites.contains(Site.AFTER_COPY));
            Assert.assertTrue(sites.contains(Site.AFTER_CHOICE));
            Assert.assertEquals(sites.stream().filter(site -> site == Site.PRIORITY).count(), (long) (int) data.get("choices"));
            Assert.assertEquals(sites.get(sites.size() - 1), Site.CLEANUP);
            Assert.assertEquals((Object) last, ((Map<?, ?>) attempts.get(i)).get("nanos"));
        }
    }

    @Test
    public void onlyTimeoutsDuringTheCurrentChoiceReachItsNextReading() {
        final var work = new SearchEvidence(true, true).begin(10, 100);
        final var guard = new RolloutGuard(130, site -> site == Site.AFTER_ADVANCE ? 131 : 130, work);
        final AtomicInteger timeouts = new AtomicInteger(3);
        guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> {
            timeouts.incrementAndGet();
            return List.of();
        });
        guard.check(Site.AFTER_CHOICE);
        guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), List::of);
        guard.check(Site.AFTER_CHOICE);
        guard.check(Site.BEFORE_ADVANCE);
        Assert.expectThrows(RolloutGuard.Expired.class, () -> guard.check(Site.AFTER_ADVANCE));
        Assert.assertTrue(guard.finish(150));
        final List<?> checks = (List<?>) work.snapshot().get("checks");
        Assert.assertEquals(checks.size(), 4);
        Assert.assertEquals(((Map<?, ?>) checks.get(0)).get("workerTimeouts"), 1L);
        Assert.assertEquals(((Map<?, ?>) checks.get(1)).get("workerTimeouts"), 0L);
        Assert.assertEquals(((Map<?, ?>) checks.get(2)).get("offsetNanos"), 30L);
        Assert.assertEquals(((Map<?, ?>) checks.get(3)).get("offsetNanos"), 31L);
        Assert.assertEquals(work.stopSite, Site.AFTER_ADVANCE);
    }

    @Test
    public void researchKeepsInterruptedChooserTimeAndOnlyItsOwnWorkerTimeouts() {
        final var work = PickerTiming.research().evidence.begin(0, 0);
        final var guard = new RolloutGuard(Long.MAX_VALUE, null, work);
        final AtomicInteger timeouts = new AtomicInteger(3);
        Assert.expectThrows(IllegalStateException.class, () -> guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> {
            timeouts.incrementAndGet();
            throw new IllegalStateException("interrupted choice");
        }));
        guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), List::of);
        Assert.assertEquals(work.copiedChoices.size(), 2);
        Assert.assertEquals(work.copiedChoices.get(0).get("workerTimeouts").longValue(), 1L);
        Assert.assertEquals(work.copiedChoices.get(1).get("workerTimeouts").longValue(), 0L);
        Assert.assertTrue(work.copiedChoices.get(0).get("elapsedNanos") >= 0);
        Assert.assertFalse(work.snapshot().containsKey("stopSite"));
    }

    @Test
    public void researchRejectsAWorkerTimeoutBeforePassOrPlayEvenWithoutRecording() {
        final var work = PickerTiming.research().evidence.begin(0, 0);
        final AtomicInteger timeouts = new AtomicInteger(3);
        final var plays = bears();
        for (final var trace : new SearchEvidence.Work[] {work, null}) {
            final var guard = new RolloutGuard(Long.MAX_VALUE, null, trace, 4, true);
            Assert.assertTrue(guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), List::of).isEmpty());
            Assert.expectThrows(RolloutGuard.CopiedFailure.class, () ->
                    guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> {
                        timeouts.incrementAndGet();
                        return List.of();
                    }));
            Assert.expectThrows(RolloutGuard.CopiedFailure.class, () ->
                    guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> {
                        timeouts.incrementAndGet();
                        return plays;
                    }));
            Assert.assertSame(guard.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> plays), plays);
        }
        Assert.assertEquals(work.copiedChoices.stream().map(s -> s.get("workerTimeouts")).toList(),
                List.of(0L, 1L, 1L, 0L));
        final var ordinary = new RolloutGuard(Long.MAX_VALUE, null, null);
        Assert.assertTrue(ordinary.observeChoice(() -> new CopiedChoiceSignals(timeouts.get(), 0, 0, 0, 0), () -> {
            timeouts.incrementAndGet();
            return List.of();
        }).isEmpty());
    }

    @Test
    public void researchDiscardsPartialApprovalsAndExpiredPassesButAcceptsTheNextChoice() {
        final var work = PickerTiming.research().evidence.begin(0, 0);
        final var workers = new AtomicInteger(2);
        final var priorities = new AtomicInteger(3);
        final var plays = bears();
        for (final var trace : new SearchEvidence.Work[] {work, null}) {
            final var guard = new RolloutGuard(Long.MAX_VALUE, null, trace, 4, true);
            final var worker = Assert.expectThrows(RolloutGuard.CopiedFailure.class, () ->
                    guard.observeChoice(() -> new CopiedChoiceSignals(0, workers.get(), priorities.get(), 0, 0), () -> {
                        workers.incrementAndGet();
                        return plays;
                    }));
            Assert.assertEquals(worker.reason, "COPIED_WORKER_EXPIRED");
            final var priority = Assert.expectThrows(RolloutGuard.CopiedFailure.class, () ->
                    guard.observeChoice(() -> new CopiedChoiceSignals(0, workers.get(), priorities.get(), 0, 0), () -> {
                        priorities.incrementAndGet();
                        return null;
                    }));
            Assert.assertEquals(priority.reason, "COPIED_PRIORITY_EXPIRED");
            Assert.assertSame(guard.observeChoice(() -> new CopiedChoiceSignals(0, workers.get(), priorities.get(), 0, 0), () -> plays), plays);
        }
        Assert.assertEquals(work.copiedChoices.stream().map(s -> s.get("workerExpiries")).toList(), List.of(1L, 0L, 0L));
        Assert.assertEquals(work.copiedChoices.stream().map(s -> s.get("priorityExpiries")).toList(), List.of(0L, 1L, 0L));
    }

    @Test
    public void failedEvaluationAndInterruptedWaitCannotReturnAnEmptyPass() {
        final var work = PickerTiming.research().evidence.begin(0, 0);
        final var errors = new AtomicInteger();
        final var interruptions = new AtomicInteger();
        final java.util.function.Supplier<CopiedChoiceSignals> signals =
                () -> new CopiedChoiceSignals(0, 0, 0, errors.get(), interruptions.get());
        for (var trace : new SearchEvidence.Work[] {work, null}) {
            final var guard = new RolloutGuard(Long.MAX_VALUE, null, trace, 4, true);
            var error = Assert.expectThrows(RolloutGuard.CopiedFailure.class, () -> guard.observeChoice(signals, () -> {
                errors.incrementAndGet();
                return List.of();
            }));
            Assert.assertEquals(error.reason, "COPIED_WORKER_ERROR");
            var interrupted = Assert.expectThrows(RolloutGuard.CopiedFailure.class, () -> guard.observeChoice(signals, () -> {
                interruptions.incrementAndGet();
                return List.of();
            }));
            Assert.assertEquals(interrupted.reason, "COPIED_WAIT_INTERRUPTED");
            Assert.assertTrue(guard.observeChoice(signals, List::of).isEmpty());
        }
        Assert.assertEquals(work.copiedChoices.stream().map(s -> s.get("workerErrors")).toList(), List.of(1L, 0L, 0L));
        Assert.assertEquals(work.copiedChoices.stream().map(s -> s.get("interruptedWaits")).toList(), List.of(0L, 1L, 0L));
    }

    @Test
    public void copyLookupAndRevalidationFailuresRemainLocalToTheAttempt() {
        final var plays = bears();
        final var unmatched = plays.get(0).copy(plays.get(0).getHostCard(), ai, false, true);
        unmatched.setDescription("An ability that is absent from the copied card");
        final var options = List.of(unmatched, plays.get(1));
        for (boolean allowed : new boolean[] {false, true}) {
            final var cfg = new Config();
            cfg.turnClock = FlatMonteCarloPicker.TurnClock.workload(1, 0);
            cfg.pruning = false;
            cfg.rolloutsPerCandidate = 1;
            cfg.targetVariants = 0;
            cfg.considerHolding = false;
            final var timing = PickerTiming.research();
            final var result = FlatMonteCarloPicker.choose(ai, options, List.of(), cfg,
                    candidate -> allowed || candidate != unmatched, Mode.MAIN, timing);
            timing.finish(result);
            Assert.assertEquals(result.reason, "heuristic-unsimulatable");
            Assert.assertEquals(timing.firstStatus, allowed ? "NO_SCORE" : "REVALIDATION_FAILED");
            Assert.assertEquals(work(timing, 0).get("failure"), allowed ? "ABILITY_NOT_FOUND" : "REVALIDATION_FAILED");
            Assert.assertFalse(work(timing, 1).containsKey("failure"));
            Assert.assertTrue(plays.get(1).getHostCard().isInZone(ZoneType.Hand));
            Assert.assertTrue(ai.getCreaturesInPlay().isEmpty());
        }
    }
}
