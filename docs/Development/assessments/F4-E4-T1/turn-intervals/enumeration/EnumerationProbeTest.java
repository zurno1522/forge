package forge.view;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.event.GameEventTurnBegan;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class EnumerationProbeTest extends FlatMcTestBase {
    private static final Path ROOT = Path.of(System.getProperty("study.dir"));

    @Test
    public void onlyTheOriginalControllerCanRecordDuringPriority() throws Exception {
        setUpGame();
        for (var player : game.getPlayers()) { put("Forest", 3, player, ZoneType.Library); }
        at(PhaseType.MAIN1, ai);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        var seats = Map.of(ai.getId(), 2);
        try (var progress = new CommanderBenchmarkProgress(ROOT.resolve("result"), "fixed", "test", Map.of(), true);
             var capture = new TurnCapture(game, progress, seats, 16)) {
            long start = System.nanoTime();
            progress.start(start);
            progress.turn(new GameEventTurnBegan(PlayerView.get(ai), 1), seats);
            Assert.assertNull(TurnCapture.selection(game, ai));
            TurnCapture.enter(game, "priority", ai);
            Assert.assertNull(TurnCapture.selection(copy, ai));
            Assert.assertNull(CompletableFuture.supplyAsync(() -> TurnCapture.selection(game, ai))
                    .get(5, TimeUnit.SECONDS));
            Assert.assertNotNull(TurnCapture.selection(game, ai));
            TurnCapture.leave(game, "priority", true);
            Assert.assertNull(TurnCapture.selection(game, ai));
            progress.finish(System.nanoTime() - start);
            capture.write(ROOT.resolve("edges.txt"));
            var lines = Files.readAllLines(ROOT.resolve("enumeration.txt"));
            Assert.assertEquals(lines.size(), 3);
            Assert.assertEquals(lines.get(2), "S 0 false");
        } finally {
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }

    @Test
    public void snapshotBeforeFilteringAndPreserveEmptyListAndPass() throws Exception {
        var capture = new EnumerationCapture();
        capture.open(5, 42, 3);
        var abilities = new ArrayList<>(List.of("first", "second"));
        var selection = capture.select(System.nanoTime(), 3);
        selection.begin("MAIN", 4);
        selection.finish(abilities);
        abilities.clear();
        var again = capture.select(System.nanoTime(), 3);
        again.begin("OWN", 2);
        again.finish(abilities);
        again.ownStackPass();
        capture.close();
        var file = ROOT.resolve("repeat.txt");
        capture.write(file, "test");
        var lines = Files.readAllLines(file);
        Assert.assertEquals(lines.get(1), "P 5 42 3 2");
        Assert.assertTrue(lines.get(3).endsWith(" 4 2"));
        Assert.assertEquals(lines.get(4), "S 1 true");
        Assert.assertTrue(lines.get(5).endsWith(" 2 0"));
    }

    @Test
    public void wrongSeatAndFailedEnumerationPreventPublication() {
        for (int seat : List.of(1, 2)) {
            var capture = new EnumerationCapture();
            capture.open(5, 42, 1);
            var selection = capture.select(System.nanoTime(), seat);
            if (seat == 1) { selection.begin("MAIN", 4); }
            capture.close();
            var path = ROOT.resolve("failed-" + seat);
            Assert.expectThrows(IllegalStateException.class, () -> capture.write(path, "test"));
            Assert.assertFalse(Files.exists(path));
        }
    }
}
