package forge.ai.simulation;

import forge.ai.simulation.FlatMonteCarloPicker.Mode;
import forge.ai.simulation.RolloutGuard.Site;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import jdk.jfr.*;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Path;
import java.util.*;

public class AdvanceProbe extends FlatMcTestBase {
    @Name("forge.AdvanceBoundary")
    @StackTrace(false)
    public static class Boundary extends Event {
        public boolean before;
        public long offset;
    }

    // Test-only hooks in a single-threaded, disposable build.
    static boolean markers;
    static final List<Long> scores = new ArrayList<>();

    @Test
    public void measure() throws Exception {
        Random saved = MyRandom.getRandom();
        try {
            final boolean mirror = Boolean.getBoolean("study.mirror");
            for (int step = mirror ? -8 : -2; step < 8; step++) {
                final int block = mirror ? (step ^ 1) : step;
                final boolean record = Math.floorMod(block, 4) == 1 || Math.floorMod(block, 4) == 2;
                try (Recording recording = record ? new Recording(Configuration.getConfiguration("profile")) : null) {
                    if (record) {
                        recording.enable(Boundary.class).withoutStackTrace();
                        recording.start();
                    }
                    for (int seed = 0; seed < 3; seed++) {
                        for (Mode mode : List.of(Mode.MAIN, Mode.RESPOND)) {
                            for (int i = 0; i < 2; i++) {
                                markers = ((block + seed + i) & 1) == 1;
                                run(block, seed, mode);
                            }
                        }
                    }
                    if (record) {
                        recording.stop();
                        recording.dump(Path.of(System.getProperty("study.dir"), block + ".jfr"));
                    }
                }
            }
        } finally {
            markers = false;
            MyRandom.setRandom(saved);
        }
    }

    private SpellAbility spell(String name) {
        var sa = put(name, ai, ZoneType.Hand).getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private void run(int block, int seed, Mode mode) {
        MyRandom.setRandom(new Random(7150L + seed));
        setUpGame();
        boolean main = mode == Mode.MAIN;
        at(PhaseType.MAIN1, main ? ai : opp);
        put("Forest", 12, ai, ZoneType.Library);
        put("Forest", 12, opp, ZoneType.Library);
        put("Grizzly Bears", main ? ai : opp, ZoneType.Battlefield).setSickness(false);
        List<SpellAbility> options;
        if (main) {
            put("Forest", 3, ai, ZoneType.Battlefield);
            options = List.of(spell("Grizzly Bears"), spell("Centaur Courser"));
        } else {
            put("Mountain", ai, ZoneType.Battlefield);
            var shock = put("Shock", opp, ZoneType.Hand).getFirstSpellAbility();
            shock.setActivatingPlayer(opp);
            shock.getTargets().add(ai);
            shock.setHostCard(game.getAction().moveToStack(shock.getHostCard(), shock));
            game.getStack().add(shock);
            var bolt = spell("Lightning Bolt");
            bolt.getTargets().add(opp);
            options = List.of(bolt);
        }
        var cfg = new FlatMonteCarloPicker.Config();
        cfg.budgetNanos = 5_000_000_000L;
        cfg.turnClock = new FlatMonteCarloPicker.TurnClock(10_000_000_000L, 10_000_000_000L, true);
        cfg.guardRollouts();
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = cfg.scaleToDevice = cfg.considerHolding = false;
        cfg.targetVariants = cfg.opponentLookaheadPercent = 0;
        var timing = new PickerTiming(true, true, true, true);
        scores.clear();
        var result = FlatMonteCarloPicker.choose(ai, options, List.of(), cfg, null, mode, timing);
        timing.finish(result);
        Assert.assertTrue(result.decidedByRollouts, result.reason);
        Assert.assertEquals(result.rollouts, 2);
        Assert.assertEquals(scores.size(), 2);
        Assert.assertEquals(game.getStack().isEmpty(), main);
        Assert.assertEquals(game.getPhaseHandler().getPhase(), PhaseType.MAIN1);
        var data = timing.evidence.snapshot();
        String key = block + " " + seed + " " + mode + " " + (markers ? 1 : 0);
        for (Object entry : (List<?>) data.get("attempts")) {
            Map<?, ?> row = (Map<?, ?>) entry;
            int candidate = (int) row.get("candidate");
            var work = (Map<?, ?>) row.get("work");
            Assert.assertNull(work.get("stopSite"));
            Assert.assertEquals(work.get("checksTruncated"), false);
            Assert.assertEquals(row.get("scored"), true);
            var sites = new StringJoiner(",");
            long before = -1, after = -1;
            for (Object reading : (List<?>) work.get("checks")) {
                Map<?, ?> check = (Map<?, ?>) reading;
                Site site = (Site) check.get("site");
                sites.add(site.name());
                if (site == Site.BEFORE_ADVANCE) { before = (long) check.get("offsetNanos"); }
                if (site == Site.AFTER_ADVANCE) { after = (long) check.get("offsetNanos"); }
                Assert.assertEquals(check.get("workerTimeouts"), 0L);
            }
            Assert.assertTrue(before >= 0 && after >= before);
            System.out.printf("SAMPLE %s %d %d %s %d %s %s %s %s %s %d %d %d %d%n", key, candidate,
                    scores.get(candidate), data.get("selected"), Thread.currentThread().getId(),
                    sites, work.get("loops"), work.get("choices"), work.get("passes"), work.get("submissions"),
                    before, after, cfg.chargeNanos(result), timing.firstNanos);
        }
    }
}
