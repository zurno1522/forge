package forge.view;

import forge.ai.AiCache;
import forge.ai.AiController;
import forge.ai.PlayerControllerAi;
import forge.ai.simulation.FlatMcTestBase;
import forge.game.card.Card;
import forge.game.event.*;
import forge.game.phase.PhaseHandler;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** One or two fixed four-seat turns plus the next opening, never a campaign result. */
public class TurnFixture extends FlatMcTestBase {
    private static final Path ROOT = Path.of(System.getProperty("study.dir"));
    private static final boolean STOCK = Boolean.getBoolean("study.stock");

    private static final boolean SEARCH = Boolean.getBoolean("study.search");
    private static final boolean OPERATIONS = SEARCH || Boolean.getBoolean("study.operations");
    private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();

    @Test
    public void fixedTurn() throws Exception {
        for (var type : new Class<?>[] {PhaseHandler.class, AiController.class, CommanderBenchmarkProgress.class}) {
            boolean local = type.getProtectionDomain().getCodeSource().getLocation().equals(
                    TurnFixture.class.getProtectionDomain().getCodeSource().getLocation());
            Assert.assertEquals(local, !STOCK, type.getName());
        }
        if (OPERATIONS) {
            Assert.assertFalse(Boolean.getBoolean("study.repeat"),
                    "Operations requires a single fixture");
        }
        var saved = MyRandom.getRandom();
        try {
            Assert.assertTrue(CPU.isCurrentThreadCpuTimeSupported() && CPU.isThreadCpuTimeEnabled());
            if (Boolean.getBoolean("study.repeat")) {
                boolean reverse = Boolean.getBoolean("study.reverse");
                for (int seed = -3; seed < 12; seed++) {
                    for (int order = 0; order < 2; order++) {
                        boolean active = !STOCK && ((((seed + order) & 1) == 1) != reverse);
                        run(seed, active, ROOT.resolve(seed + "_" + order));
                    }
                }
            } else {
                run(0, !STOCK, ROOT.resolve(SEARCH ? "mixed" : "single"));
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }

    private void run(int seed, boolean enabled, Path folder) throws Exception {
        Files.createDirectory(folder);
        AiCache.clear();
        MyRandom.setRandom(new Random(73300L + seed));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        Map<Long, Integer> seats = new LinkedHashMap<>();
        Map<Integer, AiController.BenchmarkSearchActivity> counters = new LinkedHashMap<>();
        for (var player : game.getPlayers()) {
            int seat = seats.size() + 1;
            seats.put(player.getId(), seat);
            var brain = ((PlayerControllerAi) player.getController()).getAi();
            brain.setUseSimulation(null);
            brain.setFlatMonteCarloOverride(SEARCH && player == ai);
            brain.setFlatMonteCarloMaxOverride(false);
            Assert.assertEquals(brain.flatMonteCarloActive(), SEARCH && player == ai);
            brain.setFlatMonteCarloAttackOverride(false);
            counters.put(seat, brain.observeBenchmarkSearch());
            put("Forest", 16, player, ZoneType.Library);
            if (player != ai) { put("Propaganda", player, ZoneType.Battlefield); }
        }
        put("Forest", 3, ai, ZoneType.Battlefield);
        put("Serra Angel", ai, ZoneType.Battlefield).setSickness(false);
        put("Hinterland Harbor", ai, ZoneType.Hand);
        put("Elvish Visionary", ai, ZoneType.Hand);
        game.getAction().checkStateEffects(true);
        Path output = folder.resolve("fixture");
        var events = new ArrayList<String>();
        var handler = game.getPhaseHandler();
        try (var progress = new CommanderBenchmarkProgress(output, "fixed",
                     folder.getFileName() + "/" + game.getId() + "/" + Thread.currentThread().getId(),
                     counters, OPERATIONS ? CommanderBenchmarkProgress.Detail.CLOCK_OPERATIONS
                             : CommanderBenchmarkProgress.Detail.TURN);
             var capture = !enabled ? null : OPERATIONS ? TurnCapture.operations(game, progress, seats)
                     : new TurnCapture(game, progress, seats, 8192);
             var subscription = game.observeEventEmission(event -> {
                 if (event instanceof GameEventTurnBegan turn) {
                     progress.turn(turn, seats);
                 } else if (event instanceof GameEventTurnPhase phase) {
                     events.add(phase.phase().name());
                 } else if (event instanceof GameEventLandPlayed land) {
                     events.add("LAND " + land.land().getName());
                 } else if (event instanceof GameEventCardTapped tap && tap.tapped()) {
                     events.add("TAP " + tap.card().getName());
                 } else if (event instanceof GameEventSpellAbilityCast cast) {
                     events.add((cast.si().isTrigger() ? "TRIGGER " : "CAST ") + cast.sa().getHostCard().getName());
                 } else if (event instanceof GameEventSpellResolved resolved) {
                     events.add((resolved.spell().isSpell() ? "RESOLVE " : "ABILITY ") + resolved.spell().getHostCard().getName() + " " + resolved.hasFizzled());
                 } else if (event instanceof GameEventPlayerDamaged damage) {
                     events.add("DAMAGE " + damage.source().getName() + " " + damage.amount() + " "
                             + seats.get(damage.target().getId()));
                 }
             })) {
            long wall = System.nanoTime();
            long cpu = CPU.getCurrentThreadCpuTime();
            long start = System.nanoTime();
            progress.start(start);
            handler.setupFirstTurn(ai, null);
            int stop = OPERATIONS ? 3 : 2;
            for (int step = 0; step < 160 && handler.getTurn() < stop && !game.isGameOver(); step++) {
                handler.mainLoopStep();
            }
            if (OPERATIONS) { handler.mainLoopStep(); }
            long elapsed = System.nanoTime() - start;
            progress.finish(elapsed);
            cpu = CPU.getCurrentThreadCpuTime() - cpu;
            wall = System.nanoTime() - wall;
            Assert.assertNull(game.getEventObservationFailure());
            Assert.assertEquals(handler.getTurn(), stop);
            if (OPERATIONS) {
                var activity = new ArrayList<Map<String, Object>>();
                counters.forEach((seat, count) -> activity.add(Map.of("seat", seat, "search", count.snapshot())));
                try (var out = Files.newBufferedWriter(output)) {
                    SimulationTraceWriter.appendJson(out, Map.of("kind", "FIXTURE_END", "startingSeat", 2,
                            "nativeMatchNanos", elapsed, "activity", activity));
                    out.newLine();
                }
                if (SEARCH) {
                    var search = counters.get(2).snapshot();
                    Assert.assertTrue(((Number) search.get("started")).longValue() > 0, search.toString());
                    Assert.assertEquals(search.get("started"), search.get("returned"));
                }
                if (enabled) { capture.writeBound(output); }
                events.add("NEXT " + MyRandom.getRandom().nextLong());
                Files.write(folder.resolve("outcome.txt"), events);
                return;
            }
            if (enabled) { capture.write(folder.resolve("edges.txt")); }
            events.add("NEXT " + MyRandom.getRandom().nextLong());
            Files.write(folder.resolve("outcome.txt"), events);
            String mode = STOCK ? "stock" : enabled ? "active" : "dormant";
            Files.writeString(folder.resolve("cost.txt"), mode + " " + cpu + " " + wall + "\n");
            Assert.assertEquals(ai.getLandsInPlay().size(), 4);
            Assert.assertEquals(ai.getLandsInPlay().stream().filter(Card::isTapped).count(), 4L);
            Assert.assertTrue(events.contains("RESOLVE Elvish Visionary false"), events.toString());
            Assert.assertTrue(events.stream().anyMatch(e -> e.startsWith("DAMAGE Serra Angel 4 ")), events.toString());
        } finally {
            game.closeEventObservations();
        }
    }
}
