package forge.view;

import com.google.gson.JsonParser;
import forge.ai.AiController;
import forge.game.event.GameEventTurnBegan;
import forge.game.player.PlayerView;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class CommanderBenchmarkProgressTest {
    @Test(groups = {"UnitTest", "fast"})
    public void turnIsReadableBeforeExitAndUsesRegisteredSeatEvenOnExtraTurn() throws Exception {
        final Path dir = Files.createTempDirectory("benchmark-turn");
        final Path file = dir.resolve("progress.jsonl");
        final var owner = new PlayerView(73L, null);
        final var seats = Map.of(73L, 3);
        final var counters = Map.of(3, new AiController.BenchmarkSearchActivity());
        try {
            try (var progress = new CommanderBenchmarkProgress(dir.resolve("child.jsonl"), "plan",
                    "0/2/control", counters, true)) {
                progress.start(System.nanoTime());
                progress.turn(new GameEventTurnBegan(owner, 1), seats);
                final var first = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                Assert.assertEquals(first.get("seat").getAsInt(), 3);
                Assert.assertEquals(first.get("kind").getAsString(), "TURN_BEGAN");
                Assert.assertEquals(first.get("turn").getAsInt(), 1);
                Assert.assertEquals(first.get("id").getAsString(), "0/2/control");
                progress.turn(new GameEventTurnBegan(owner, 2), seats);
                progress.finish(5_000_000_000L);
            }
            final var records = Files.readAllLines(file);
            Assert.assertEquals(records.size(), 3);
            final var extra = JsonParser.parseString(records.get(1)).getAsJsonObject();
            Assert.assertEquals(extra.get("seat").getAsInt(), 3);
            Assert.assertEquals(extra.get("turn").getAsInt(), 2);
            final var end = JsonParser.parseString(records.get(2)).getAsJsonObject();
            Assert.assertEquals(end.get("kind").getAsString(), "MATCH_END");
            Assert.assertEquals(end.get("elapsedNanos").getAsLong(), 5_000_000_000L);
            Assert.assertEquals(end.get("activity"), extra.get("activity"));
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void disabledOrUnavailableProgressLeavesExistingEvidenceAlone() throws Exception {
        final Path dir = Files.createTempDirectory("benchmark-disabled");
        final Path file = dir.resolve("progress.jsonl");
        final Path child = dir.resolve("child.jsonl");
        try {
            Files.writeString(child, "primary");
            try (var disabled = new CommanderBenchmarkProgress(child, "plan", "0/0/control", Map.of(), false)) {
                disabled.finish(1);
                Assert.assertFalse(Files.exists(file));
            }
            Files.writeString(file, "existing");
            try (var blocked = new CommanderBenchmarkProgress(child, "plan", "0/0/control", Map.of(), true)) {
                blocked.finish(1);
            }
            Assert.assertEquals(Files.readString(file), "existing");
            Assert.assertEquals(Files.readString(child), "primary");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(child);
            Files.delete(dir);
        }
    }
}
