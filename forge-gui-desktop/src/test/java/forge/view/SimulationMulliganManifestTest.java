package forge.view;

import forge.ai.AITest;
import forge.game.GameStage;
import forge.game.event.GameEventGameFinished;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Actual pre-start output/closure, supplementing strict consumer fixtures without invented choice packets. */
public class SimulationMulliganManifestTest extends AITest {
    private final SimulationMulliganTraceTest setup = new SimulationMulliganTraceTest();
    @DataProvider public Object[][] modes() { return new Object[][] {{"BOTH"}, {"FULL_ONLY"}, {"FILTERED_ONLY"}}; }
    @Test(dataProvider = "modes", groups = {"UnitTest", "fast"})
    public void actualAdministrativeTimeoutBeforeStartHasNoQuestionFactAdmissionOrInventedMapping(String mode) throws Exception {
        final var f = setup.fixture(); f.game().setAge(GameStage.BeforeMulligan);
        final var dir = Files.createTempDirectory("mulligan-no-start-"); final var full = dir.resolve("full.jsonl"); final var decisions = dir.resolve("decisions.jsonl");
        try {
            try (var run = SimulationTraceRun.open(mode.equals("FILTERED_ONLY") ? null : full.toString(), mode.equals("FULL_ONLY") ? null : decisions.toString(), f.game().getRules(), f.game().getMatch().getPlayers(), "GAMES", 1, null, null, null, 12129L, "HEURISTIC")) {
                final var collector = run.beginGame(f.game(), null, null, null);
                Assert.assertNull(setup.field(f.ai(), "inputContextState"));
                // Real administrative cancellation in pre-start scope; no claim of a natural wall-clock timeout.
                SimulateMatch.finishAsDraw(f.game()); f.game().fireEvent(new GameEventGameFinished()); run.finishGame(collector, "TIMEOUT", null); run.finishNormal();
                Assert.assertNull(setup.field(f.ai(), "inputContextState")); Assert.assertNull(setup.field(setup.field(f.ai(), "mulliganObservation"), "pending"));
            }
            for (var file : List.of(full, decisions)) {
                if (!Files.exists(file)) { continue; }
                final var rows = setup.read(file); Assert.assertFalse(rows.stream().anyMatch(r -> r.get("type").getAsString().equals("GAME_STARTED") || r.get("type").getAsString().startsWith("AI_")));
                final var end = rows.get(rows.size() - 1); Assert.assertEquals(end.get("status").getAsString(), "TIMEOUT"); Assert.assertEquals(end.get("gamesTimedOut").getAsInt(), 1); Assert.assertEquals(end.get("gamesNormal").getAsInt(), 0);
                final var counts = end.getAsJsonObject("observationAccounting").getAsJsonObject("counts"); Assert.assertEquals(counts.getAsJsonObject("boundaries").size(), 0);
                Assert.assertEquals(counts.get("collectorStarts").getAsLong(), 0L); Assert.assertEquals(counts.get("collectorTerminals").getAsLong(), 0L); Assert.assertTrue(counts.get("scopeComplete").getAsBoolean());
                for (String key : List.of("attempts", "returned", "collectorReceived")) { Assert.assertEquals(counts.getAsJsonObject("choiceEvidence").get(key).getAsLong(), 0L); }
                final var executions = rows.stream().filter(r -> r.get("type").getAsString().equals("GAME_EXECUTION_FINISHED")).toList(); Assert.assertEquals(executions.size(), 1); Assert.assertEquals(executions.get(0).get("status").getAsString(), "TIMEOUT");
            }
            if (Files.exists(full) && Files.exists(decisions)) { Assert.assertEquals(setup.read(full).subList(1, setup.read(full).size()), setup.read(decisions).subList(1, setup.read(decisions).size())); }
            final String root = System.getProperty("forge.mulligan.manifestArtifacts");
            if (root != null) {
                final var out = Path.of(root, "timeout-before-start-" + mode.toLowerCase()); Files.createDirectories(out);
                for (var file : List.of(full, decisions)) { if (Files.exists(file)) { Files.copy(file, out.resolve(file.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } }
            }
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(full); Files.deleteIfExists(decisions); Files.deleteIfExists(dir); }
    }
}
