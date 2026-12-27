package forge.view;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.event.GameEventGameRestarted;
import forge.game.event.GameEventTurnBegan;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class CaptureIsolation extends FlatMcTestBase {
    private static final Path ROOT = Path.of(System.getProperty("study.dir"));

    @Test
    public void originalTurnIgnoresOtherWritersCopiesAndThreads() throws Exception {
        setUpGame();
        for (var player : game.getPlayers()) { put("Forest", 3, player, ZoneType.Library); }
        at(PhaseType.MAIN1, ai);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        var folder = Files.createDirectory(ROOT.resolve("isolation"));
        var seats = Map.of(ai.getId(), 2);
        try (var progress = new CommanderBenchmarkProgress(folder.resolve("result"), "fixed", "test", Map.of(), true);
             var capture = new TurnCapture(game, progress, seats, 3)) {
            var start = System.nanoTime();
            progress.start(start);
            progress.turn(new GameEventTurnBegan(PlayerView.get(ai), 1), seats);
            at(PhaseType.MAIN1, ai);
            TurnCapture.finish(null, 19);
            TurnCapture.enter(copy, "attack", null);
            TurnCapture.leave(copy, "attack", false);
            CompletableFuture.runAsync(() -> {
                TurnCapture.enter(game, "state", null);
                TurnCapture.leave(game, "state", false);
            }).get(5, TimeUnit.SECONDS);
            progress.finish(System.nanoTime() - start);
            var path = folder.resolve("edges.txt");
            capture.write(path);
            var rows = Files.readAllLines(path);
            Assert.assertEquals(rows.size(), 4);
            Assert.assertTrue(rows.get(2).endsWith("phase MAIN1 0"));
        } finally {
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }

    @Test
    public void incompleteCaptureCannotPublishEvenWhenProgressFinishes() throws Exception {
        setUpGame();
        var seats = Map.of(ai.getId(), 2);
        try {
            for (var failure : new String[] {"overflow", "interrupted", "restart", "open"}) {
                var folder = Files.createDirectory(ROOT.resolve(failure));
                try (var progress = new CommanderBenchmarkProgress(folder.resolve("result"), "fixed", "test", Map.of(), true);
                     var capture = new TurnCapture(game, progress, seats, failure.equals("overflow") ? 2 : 16)) {
                    var start = System.nanoTime();
                    progress.start(start);
                    progress.turn(new GameEventTurnBegan(PlayerView.get(ai), 1), seats);
                    at(PhaseType.MAIN1, ai);
                    if (failure.equals("restart")) { game.fireEvent(new GameEventGameRestarted(PlayerView.get(ai))); }
                    if (failure.equals("open") || failure.equals("interrupted")) {
                        TurnCapture.enter(game, "priority", ai);
                        if (failure.equals("interrupted")) { TurnCapture.leave(game, "priority", false); }
                    }
                    progress.finish(System.nanoTime() - start);
                    var path = folder.resolve("edges.txt");
                    Assert.expectThrows(IllegalStateException.class, () -> capture.write(path));
                    Assert.assertFalse(Files.exists(path));
                    Assert.assertEquals(Files.readAllLines(folder.resolve("progress.jsonl")).size(), 2);
                }
            }
        } finally {
            game.closeEventObservations();
        }
    }
}
