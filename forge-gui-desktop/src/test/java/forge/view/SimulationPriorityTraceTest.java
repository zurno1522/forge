package forge.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.ai.AiDecisionEvent;
import forge.ai.AiPriorityObservationAccounting;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventPlayerControl;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Real producer -> collector -> run headers/closed accounting; no manufactured reactive parent. */
public class SimulationPriorityTraceTest extends AITest {
    private List<JsonObject> read(Path file) throws Exception {
        return Files.readAllLines(file).stream().map(line -> JsonParser.parseString(line).getAsJsonObject()).toList();
    }
    private PriorityDecisionRequest request(Game game, PlayerControllerAi ai) {
        final var phase = game.getPhaseHandler();
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, phase,
                ai.getPlayer(), phase.getPlayerTurn(), phase.getPhase());
    }
    private PlayerControllerAi waiting(Game game) {
        final var p = game.getPlayers().get(1); final var ai = (PlayerControllerAi) p.getController();
        for (final var player : game.getPlayers()) { fillLibrary(player, 20); }
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, p); game.getPhaseHandler().setPriority(p);
        ai.getAi().setFlatMonteCarloOverride(true); return ai;
    }
    private AiPriorityObservationAccounting.Snapshot counts(SimulationTraceCollector collector) {
        final var aggregate = new AiPriorityObservationAccounting();
        for (final var snapshot : collector.priorityAccountingSnapshots()) { aggregate.merge(snapshot); }
        aggregate.close(); return aggregate.snapshot();
    }

    @DataProvider public Object[][] modes() { return new Object[][] {{true}, {false}}; }
    @Test(dataProvider = "modes", groups = {"UnitTest", "fast"})
    public void nativeReactiveAndLegacyParentsShareOutputsButKeepRootCountersAndShuffleOrderSeparate(boolean full) throws Exception {
        final Path dir = Files.createTempDirectory("reactive-pair-"); final Path trace = dir.resolve("full.jsonl"), decisions = dir.resolve("decisions.jsonl");
        final Game game = initAndCreateGame(); final var ai = waiting(game); final var player = ai.getPlayer();
        try {
            try (var run = SimulationTraceRun.open(full ? trace.toString() : null, decisions.toString(), game.getRules(), game.getMatch().getPlayers(),
                    "GAMES", 1, null, null, null, 37L, "FLAT_MC")) {
                final var collector = run.beginGame(game, null, null, null);
                game.fireEvent(new GameEventShuffle(player.getView()));
                game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(), player, game.getPlayers()));
                Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
                // A second actual native question stays the existing own-main empty-stack V1 family.
                ai.getAi().setFlatMonteCarloOverride(false); game.getPhaseHandler().devModeSet(PhaseType.MAIN1, player);
                addCardToZone("Island", player, forge.game.zone.ZoneType.Hand);
                Assert.assertNotNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
                player.clearController(); // Benign original-controller cleanup is not replacement.
                run.finishGame(collector, "TIMEOUT", null); run.finishNormal(); collector.checkHealthy();
                Assert.assertTrue(collector.priorityAccountingSnapshots().stream().allMatch(AiPriorityObservationAccounting.Snapshot::closed));
            }
            final var rows = read(decisions); final var header = rows.get(0);
            Assert.assertEquals(header.get("decisionEventSchemaVersion").getAsInt(), 2);
            Assert.assertEquals(header.get("reactivePrioritySchemaVersion").getAsInt(), 1);
            Assert.assertEquals(header.get("priorityObservationAccountingSchemaVersion").getAsInt(), 1);
            final var parents = rows.stream().filter(row -> row.get("type").getAsString().equals("AI_DECISION")).toList();
            Assert.assertEquals(parents.size(), 2);
            Assert.assertEquals(parents.get(0).getAsJsonObject("decision").get("decisionSchemaVersion").getAsInt(), 2);
            Assert.assertEquals(parents.get(1).getAsJsonObject("decision").get("decisionSchemaVersion").getAsInt(), 1);
            final var end = rows.get(rows.size() - 1); Assert.assertEquals(end.get("status").getAsString(), "TIMEOUT");
            final var accounting = end.getAsJsonObject("priorityObservationAccounting");
            Assert.assertEquals(accounting.keySet(), java.util.Set.of("schemaVersion", "scope", "cutoff", "gamesAccounted", "counts"));
            Assert.assertEquals(accounting.get("gamesAccounted").getAsInt(), 1);
            final var values = accounting.getAsJsonObject("counts");
            for (final String key : List.of("entered", "prepared", "finished", "callbackStarted", "callbackReturned", "publicationAttempts", "publicationReturned", "collectorReceived")) {
                Assert.assertEquals(values.get(key).getAsLong(), 1L, key);
            }
            Assert.assertTrue(values.get("scopeComplete").getAsBoolean()); Assert.assertFalse(values.has("closed"));
            if (full) {
                final var raw = read(trace); Assert.assertEquals(raw.get(1).get("type").getAsString(), "SHUFFLE");
                Assert.assertEquals(raw.get(2).get("type").getAsString(), "GAME_STARTED");
                Assert.assertEquals(raw.stream().filter(row -> row.get("type").getAsString().equals("AI_DECISION")).toList(), parents);
                Assert.assertEquals(raw.get(raw.size() - 1).getAsJsonObject("priorityObservationAccounting"), accounting);
            } else { Assert.assertFalse(Files.exists(trace)); }
        } finally { game.closeEventObservations(); Files.deleteIfExists(trace); Files.deleteIfExists(decisions); Files.deleteIfExists(dir); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedGameFinalizationRetainsAlreadyWrittenParentReceiptsAndReportsFailure() throws Exception {
        final Path file = Files.createTempFile("reactive-subscriber-", ".jsonl"); final Game game = initAndCreateGame(); final var ai = waiting(game);
        final var failure = new IllegalStateException("subscriber");
        try {
            try (var run = SimulationTraceRun.open(null, file.toString(), game.getRules(), game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 37L, "FLAT_MC")) {
                final var collector = run.beginGame(game, null, null, null);
                game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(), ai.getPlayer(), game.getPlayers()));
                game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { throw failure; } });
                Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
                final var thrown = Assert.expectThrows(SimulationTraceRun.TraceFailure.class, () -> run.finishGame(collector, "NORMAL", null));
                Assert.assertSame(thrown.getCause().getCause(), failure); run.finishAborted();
            }
            final var rows = read(file); final var end = rows.get(rows.size() - 1);
            Assert.assertEquals(end.get("status").getAsString(), "ABORTED"); Assert.assertEquals(end.get("gamesFailed").getAsInt(), 1);
            final var accounting = end.getAsJsonObject("priorityObservationAccounting");
            Assert.assertEquals(accounting.get("gamesAccounted").getAsInt(), 1);
            final var values = accounting.getAsJsonObject("counts");
            Assert.assertEquals(values.get("collectorReceived").getAsLong(), rows.stream().filter(row -> row.get("type").getAsString().equals("AI_DECISION")).count());
            Assert.assertEquals(values.get("collectorReceived").getAsLong(), 1);
            Assert.assertEquals(values.get("publicationReturned").getAsLong(), 1); Assert.assertFalse(values.get("scopeComplete").getAsBoolean());
        } finally { game.closeEventObservations(); Files.deleteIfExists(file); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedCollectorWriteCannotInventAReceiptOrChangeTheNativeReturn() throws Exception {
        final Path file = Files.createTempFile("reactive-write-", ".jsonl"); final Game game = initAndCreateGame(); final var ai = waiting(game);
        final var writer = SimulationTraceWriter.open(file.toString());
        try {
            final var collector = new SimulationTraceCollector(game, writer, 1, Map.of(), null, null, null); collector.attach();
            game.setRecordAiDecisions(true); writer.close(); Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
            Assert.expectThrows(java.io.IOException.class, collector::checkHealthy);
            Assert.expectThrows(java.io.IOException.class, () -> collector.executionFinished("NORMAL", null));
            final var values = counts(collector).counts(); Assert.assertEquals(values.get("entered"), 1L);
            Assert.assertEquals(values.get("publicationAttempts"), 1L); Assert.assertEquals(values.get("publicationReturned"), 1L);
            Assert.assertEquals(values.get("collectorReceived"), 0L); Assert.assertEquals(values.get("scopeComplete"), false);
        } finally { writer.close(); game.closeEventObservations(); Files.deleteIfExists(file); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void realControlReplacementMarksRootScopeIncompleteAndRetiresTheOriginalSource() throws Exception {
        final Path file = Files.createTempFile("reactive-control-", ".jsonl"); final Game game = initAndCreateGame(); final var ai = waiting(game);
        try (var writer = SimulationTraceWriter.open(file.toString())) {
            final var collector = new SimulationTraceCollector(game, writer, 1, Map.of(), null, null, null); collector.attach();
            game.setRecordAiDecisions(true); Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
            final var player = ai.getPlayer(); player.dangerouslySetController(new PlayerControllerAi(game, player, player.getLobbyPlayer()));
            game.fireEvent(new GameEventPlayerControl(player.getView(), "replacement", false));
            Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game, ai)));
            collector.executionFinished("TIMEOUT", null);
            Assert.assertEquals(counts(collector).counts().get("entered"), 1L);
            Assert.assertEquals(counts(collector).counts().get("scopeComplete"), false);
        } finally { game.closeEventObservations(); Files.deleteIfExists(file); }
    }
}
