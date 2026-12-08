package forge.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.AITest;
import forge.ai.AiChoiceEvent;
import forge.ai.PlayerControllerAi;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventGameFinished;
import forge.game.event.GameEventPlayerControl;
import forge.game.event.GameEventShuffle;
import forge.game.mulligan.AbstractMulligan;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;
import forge.game.mulligan.MulliganService;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Actual contextual controller -> collector -> writer, with paired headers, receipts and cutoff. */
public class SimulationMulliganTraceTest extends AITest {
    private record Fixture(Game game, Player player, Player first, PlayerControllerAi ai, MulliganProcedure procedure) { }
    private Object field(Object object, String name) throws Exception {
        final var field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }
    private Fixture fixture() throws Exception {
        final var players = List.of(new RegisteredPlayer(new Deck("Mulligan first")).setPlayer(new forge.ai.LobbyPlayerAi("first", null)),
                new RegisteredPlayer(new Deck("Mulligan chooser")).setPlayer(new forge.ai.LobbyPlayerAi("chooser", null)));
        final var rules = new GameRules(GameType.Constructed); final var game = new Game(players, rules, new Match(rules, players, "Mulligan trace"));
        game.setAge(GameStage.Mulligan); final var player = game.getPlayers().get(1); final var first = game.getPlayers().get(0); game.setStartingPlayer(first);
        for (int i = 0; i < 3; i++) { addCardToZone("Forest", player, ZoneType.Hand); }
        for (Player p : game.getPlayers()) { fillLibrary(p, 20); }
        final var service = new MulliganService(first); final var initialize = MulliganService.class.getDeclaredMethod("initializeMulligans"); initialize.setAccessible(true);
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(MulliganRule.London); initialize.invoke(service); }
        finally { StaticData.instance().setMulliganRule(previous); }
        final var rule = ((List<AbstractMulligan>) field(service, "mulligans")).stream().filter(r -> r.getPlayer() == player).findFirst().orElseThrow();
        final var snapshot = AbstractMulligan.class.getDeclaredMethod("observationProcedure"); snapshot.setAccessible(true);
        return new Fixture(game, player, first, (PlayerControllerAi) player.getController(), (MulliganProcedure) snapshot.invoke(rule));
    }
    private MulliganDecisionRequest keep(Fixture f) { return new MulliganDecisionRequest(MulliganDecisionRequest.Kind.KEEP, MulliganDecisionRequest.Origin.SERVICE_KEEP, f.procedure, f.player, 0, null); }
    private List<JsonObject> read(Path path) throws Exception { return Files.readAllLines(path).stream().map(s -> JsonParser.parseString(s).getAsJsonObject()).toList(); }
    private List<JsonObject> choices(List<JsonObject> rows) { return rows.stream().filter(r -> r.get("type").getAsString().equals("AI_SUBORDINATE_CHOICE")).toList(); }
    private void save(String name, Path full, Path decisions) throws Exception {
        final String root = System.getProperty("forge.mulligan.testArtifacts"); if (root == null) { return; }
        final Path directory = Path.of(root, name); Files.createDirectories(directory);
        if (Files.exists(full)) { Files.copy(full, directory.resolve("full.jsonl"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        if (Files.exists(decisions)) { Files.copy(decisions, directory.resolve("decisions.jsonl"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
    }
    private void assertRetired(Object observer) throws Exception {
        Assert.assertNull(field(observer, "pending")); Assert.assertNull(field(observer, "preparing"));
        Assert.assertNull(field(observer, "owner")); Assert.assertNull(field(observer, "game"));
    }

    @DataProvider public Object[][] modes() { return new Object[][] {{"BOTH"}, {"FULL_ONLY"}, {"FILTERED_ONLY"}}; }
    @Test(dataProvider = "modes", groups = {"UnitTest", "fast"})
    public void nativeKeepAndBottomHavePairedHeadersRealWriteReceiptsAndOriginalPreStartShuffleOrdering(String mode) throws Exception {
        final var f = fixture(); final Path directory = Files.createTempDirectory("mulligan-paired-"); final Path full = directory.resolve("full.jsonl"), decisions = directory.resolve("decisions.jsonl");
        try {
            try (var run = SimulationTraceRun.open(mode.equals("FILTERED_ONLY") ? null : full.toString(), mode.equals("FULL_ONLY") ? null : decisions.toString(),
                    f.game.getRules(), f.game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 12125L, "HEURISTIC")) {
                final var collector = run.beginGame(f.game, null, null, null);
                f.game.fireEvent(new GameEventShuffle(f.player.getView()));
                f.game.fireEvent(new GameEventGameStarted(GameType.Constructed, f.first, f.game.getPlayers()));
                final boolean returned = f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f));
                final var hand = new CardCollection(f.player.getCardsIn(ZoneType.Hand));
                final var request = new MulliganDecisionRequest(MulliganDecisionRequest.Kind.BOTTOM, MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM, f.procedure, f.player, 2, hand);
                final var result = f.ai.tuckCardsViaMulliganWithContext(hand, 2, request); Assert.assertNotNull(result);
                // Exercise actual administrative timeout finalization; this is not a natural game draw.
                SimulateMatch.finishAsDraw(f.game); f.game.fireEvent(new GameEventGameFinished());
                run.finishGame(collector, "TIMEOUT", null); run.finishNormal(); assertRetired(field(f.ai, "mulliganObservation"));
                final var rows = read(Files.exists(decisions) ? decisions : full); final var header = rows.get(0);
                for (String key : List.of("mulliganChoiceSchemaVersion", "mulliganProcedureSchemaVersion")) { Assert.assertEquals(header.get(key).getAsInt(), 1); }
                Assert.assertEquals(header.get("choiceEventSchemaVersion").getAsInt(), 2); Assert.assertEquals(header.get("observationAccountingSchemaVersion").getAsInt(), 2);
                final var choiceRows = choices(rows);
                final var choices = choiceRows.stream().filter(r -> !r.getAsJsonObject("choice").get("status").getAsString().equals("EVIDENCE")).toList(); Assert.assertEquals(choices.size(), 4);
                Assert.assertEquals(choices.get(1).getAsJsonObject("choice").getAsJsonObject("result").get("keep").getAsBoolean(), returned);
                Assert.assertEquals(choices.get(2).getAsJsonObject("choice").getAsJsonObject("admission").get("ordinal").getAsLong(), 2L);
                for (int i : List.of(1, 3)) {
                    final var terminal = choices.get(i).getAsJsonObject("choice");
                    final var stages = choiceRows.stream().map(r -> r.getAsJsonObject("choice")).filter(c -> c.get("choiceId").equals(terminal.get("choiceId")) && c.get("status").getAsString().equals("EVIDENCE")).toList();
                    Assert.assertFalse(stages.isEmpty()); Assert.assertEquals(terminal.get("policyPath"), stages.get(stages.size() - 1).getAsJsonObject("body").get("path"));
                }
                Assert.assertFalse(choices.get(0).has("turn")); Assert.assertFalse(choices.get(0).has("phase"));
                final var finished = rows.get(rows.size() - 1); Assert.assertEquals(finished.get("status").getAsString(), "TIMEOUT");
                final var counts = finished.getAsJsonObject("observationAccounting").getAsJsonObject("counts");
                Assert.assertEquals(counts.get("collectorStarts").getAsLong(), 2L); Assert.assertEquals(counts.get("collectorTerminals").getAsLong(), 2L);
                final long stageCount = choiceRows.size() - choices.size();
                for (String key : List.of("attempts", "returned", "collectorReceived")) { Assert.assertEquals(counts.getAsJsonObject("choiceEvidence").get(key).getAsLong(), stageCount); }
                Assert.assertTrue(counts.get("closed").getAsBoolean()); Assert.assertTrue(counts.get("scopeComplete").getAsBoolean());
                for (String boundary : List.of("MULLIGAN_KEEP_HAND", "MULLIGAN_BOTTOM_BATCH")) {
                    final var cell = counts.getAsJsonObject("boundaries").getAsJsonObject(boundary);
                    for (String key : List.of("entered", "prepared", "callbackStarted", "callbackReturned", "finished", "startReturned", "terminalReturned")) { Assert.assertEquals(cell.get(key).getAsLong(), 1L); }
                }
                if (Files.exists(full)) {
                    final var raw = read(full); Assert.assertEquals(raw.get(1).get("type").getAsString(), "SHUFFLE"); Assert.assertEquals(raw.get(2).get("type").getAsString(), "GAME_STARTED");
                    Assert.assertEquals(choices(raw), choiceRows);
                }
                save("paired-" + mode.toLowerCase(), full, decisions);
            }
        } finally { f.game.closeEventObservations(); Files.deleteIfExists(full); Files.deleteIfExists(decisions); Files.deleteIfExists(directory); }
    }

    @DataProvider public Object[][] retirements() { return new Object[][] {{"GAME_CLOSE"}, {"CONTROLLER_REPLACED"}}; }
    @Test(dataProvider = "retirements", groups = {"UnitTest", "fast"})
    public void actualCollectorRetiresSourceAndPendingRootsOnDirectCloseOrControllerReplacement(String reason) throws Exception {
        final var f = fixture(); final Path output = Files.createTempFile("mulligan-retired-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(output.toString())) {
            final var collector = new SimulationTraceCollector(f.game, writer, 1, Map.of(), null, null, null); collector.attach(); f.game.setRecordAiDecisions(true);
            f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f)); final var observer = field(f.ai, "mulliganObservation");
            final var capture = field(field(observer, "pending"), "capture");
            if (reason.equals("GAME_CLOSE")) { f.game.closeEventObservations(); }
            else { f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer())); f.game.fireEvent(new GameEventPlayerControl(f.player.getView(), "replacement", false)); }
            assertRetired(observer);
            for (String name : List.of("game", "owner", "state", "request", "requestIdentity", "entryBindings")) { Assert.assertNull(field(capture, name)); }
            collector.executionFinished("TIMEOUT", null);
        } finally { f.game.closeEventObservations(); Files.deleteIfExists(output); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedStartWriteRetiresSourceWithoutInventingWriterReceiptOrSuppressingNativePolicy() throws Exception {
        final var f = fixture(); final Path output = Files.createTempFile("mulligan-write-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(output.toString())) {
            final var collector = new SimulationTraceCollector(f.game, writer, 1, Map.of(), null, null, null); collector.attach(); f.game.setRecordAiDecisions(true);
            final var brain = Mockito.spy(f.ai.getAi()); Mockito.doReturn(false).when(brain).useSmartMulligan();
            final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(f.ai, brain);
            writer.close(); f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f)); Mockito.verify(brain, Mockito.times(1)).useSmartMulligan();
            assertRetired(field(f.ai, "mulliganObservation")); Assert.expectThrows(java.io.IOException.class, collector::checkHealthy);
            Assert.expectThrows(java.io.IOException.class, () -> collector.executionFinished("NORMAL", null));
            final var sources = collector.accountingSnapshots(); final var cell = (Map<?, ?>) ((Map<?, ?>) sources.get(1).get("boundaries")).get("MULLIGAN_KEEP_HAND");
            Assert.assertEquals(cell.get("startReturned"), 1L); Assert.assertEquals(cell.get("terminalAttempts"), 0L);
            Assert.assertEquals(sources.get(sources.size() - 1).get("collectorStarts"), 0L); Assert.assertTrue(Files.readString(output).isEmpty());
        } finally { f.game.closeEventObservations(); Files.deleteIfExists(output); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedPolicyStageWriteKeepsStartReceiptAndRetiresBeforeNativeTerminal() throws Exception {
        final var f = fixture(); final Path output = Files.createTempFile("mulligan-stage-write-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(output.toString())) {
            final var collector = new SimulationTraceCollector(f.game, writer, 1, Map.of(), null, null, null); collector.attach(); f.game.setRecordAiDecisions(true);
            final var brain = Mockito.spy(f.ai.getAi()); Mockito.doReturn(false).when(brain).useSmartMulligan();
            final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(f.ai, brain);
            final boolean expected = !forge.ai.ComputerUtil.wantMulligan(f.player, 0);
            f.game.observeEventEmission(event -> {
                if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals("STARTED")) {
                    try { writer.close(); } catch (java.io.IOException e) { throw new IllegalStateException(e); }
                }
            });
            Assert.assertEquals(f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f)), expected); Mockito.verify(brain, Mockito.times(1)).useSmartMulligan();
            assertRetired(field(f.ai, "mulliganObservation")); Assert.expectThrows(java.io.IOException.class, collector::checkHealthy);
            Assert.expectThrows(java.io.IOException.class, () -> collector.executionFinished("NORMAL", null));
            final var sources = collector.accountingSnapshots(); final var receipt = sources.get(sources.size() - 1);
            Assert.assertEquals(receipt.get("collectorStarts"), 1L); Assert.assertEquals(receipt.get("collectorTerminals"), 0L);
            Assert.assertEquals(((Map<?, ?>) receipt.get("choiceEvidence")).get("collectorReceived"), 0L);
            final var evidence = (Map<?, ?>) sources.get(1).get("choiceEvidence"); Assert.assertEquals(evidence.get("attempts"), 1L); Assert.assertEquals(evidence.get("returned"), 1L);
            final var written = choices(read(output)); Assert.assertEquals(written.size(), 1); Assert.assertEquals(written.get(0).getAsJsonObject("choice").get("status").getAsString(), "STARTED");
        } finally { f.game.closeEventObservations(); Files.deleteIfExists(output); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void subscriberFailureRemainsVisibleInAbortedRunStatusAndPreservesActualWriteReceipts() throws Exception {
        final var f = fixture(); final Path file = Files.createTempFile("mulligan-run-failure-", ".jsonl"); final var failure = new IllegalStateException("subscriber");
        try {
            try (var run = SimulationTraceRun.open(null, file.toString(), f.game.getRules(), f.game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 12125L, "HEURISTIC")) {
                final var collector = run.beginGame(f.game, null, null, null); f.game.fireEvent(new GameEventGameStarted(GameType.Constructed, f.first, f.game.getPlayers()));
                f.game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent) { throw failure; } }); f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f));
                final var thrown = Assert.expectThrows(SimulationTraceRun.TraceFailure.class, () -> run.finishGame(collector, "NORMAL", null));
                Assert.assertSame(thrown.getCause().getCause(), failure); run.finishAborted(); assertRetired(field(f.ai, "mulliganObservation"));
            }
            final var rows = read(file); final var end = rows.get(rows.size() - 1); Assert.assertEquals(end.get("status").getAsString(), "ABORTED"); Assert.assertEquals(end.get("gamesFailed").getAsInt(), 1);
            final var counts = end.getAsJsonObject("observationAccounting").getAsJsonObject("counts"); Assert.assertEquals(counts.get("collectorStarts").getAsLong(), 1L); Assert.assertEquals(counts.get("collectorTerminals").getAsLong(), 1L);
            Assert.assertFalse(counts.get("scopeComplete").getAsBoolean());
            Assert.assertEquals(choices(rows).stream().filter(r -> !r.getAsJsonObject("choice").get("status").getAsString().equals("EVIDENCE")).count(), 2L);
            Assert.assertEquals(counts.getAsJsonObject("choiceEvidence").get("collectorReceived").getAsLong(), choices(rows).size() - 2L);
        } finally { f.game.closeEventObservations(); Files.deleteIfExists(file); }
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void actualExecutionCutoffDoesNotWaitForPausedHandProjectionOrAdmitLatePublication() throws Exception {
        final var f = fixture(); final Path output = Files.createTempFile("mulligan-paused-cutoff-", ".jsonl"); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var blocking = new AtomicBoolean();
        final Card card = new Card(900007L, f.game) {
            @Override public Game getGame() {
                if (blocking.get()) { entered.countDown(); try { Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new IllegalStateException(e); } }
                return super.getGame();
            }
        };
        card.setOwner(f.player); card.setController(f.player, 0); f.player.getZone(ZoneType.Hand).add(card);
        final var executor = Executors.newSingleThreadExecutor();
        try (var writer = SimulationTraceWriter.open(output.toString())) {
            final var collector = new SimulationTraceCollector(f.game, writer, 1, Map.of(), null, null, null); collector.attach(); f.game.setRecordAiDecisions(true); blocking.set(true);
            final var future = executor.submit(() -> f.ai.mulliganKeepHandWithContext(f.first, 0, keep(f))); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            collector.executionFinished("TIMEOUT", null); assertRetired(field(f.ai, "mulliganObservation")); final var atClose = collector.accountingSnapshots();
            release.countDown(); future.get(5, TimeUnit.SECONDS); Assert.assertEquals(collector.accountingSnapshots(), atClose);
            Assert.assertTrue(choices(read(output)).isEmpty()); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); blocking.set(false); executor.shutdownNow(); f.game.closeEventObservations(); Files.deleteIfExists(output); }
    }

    @DataProvider public Object[][] setupOrders() { return new Object[][] {{true}, {false}}; }
    @Test(dataProvider = "setupOrders", groups = {"UnitTest", "fast"})
    public void originalControllerSharesOneLedgerInEitherSetupOrderAndRepeatedSetupCannotResetIt(boolean mulliganFirst) throws Exception {
        final var f = fixture();
        try {
            if (mulliganFirst) { f.ai.configureMulliganCapture(); f.ai.configureCombatCapture(); }
            else { f.ai.configureCombatCapture(); f.ai.configureMulliganCapture(); }
            final var observer = field(f.ai, "mulliganObservation"); final var ledger = f.ai.configureObservationAccounting();
            f.ai.configureMulliganCapture(); f.ai.configureCombatCapture(); Assert.assertSame(field(f.ai, "mulliganObservation"), observer); Assert.assertSame(f.ai.configureObservationAccounting(), ledger);
            f.game.setRecordAiDecisions(true); Assert.expectThrows(IllegalStateException.class, f.ai::configureMulliganCapture);
            f.game.setRecordAiDecisions(false); f.ai.retireMulliganCapture(); f.ai.configureMulliganCapture(); Assert.assertSame(field(f.ai, "mulliganObservation"), observer); assertRetired(observer);
        } finally { f.ai.retireMulliganCapture(); f.game.closeEventObservations(); }
    }
}
