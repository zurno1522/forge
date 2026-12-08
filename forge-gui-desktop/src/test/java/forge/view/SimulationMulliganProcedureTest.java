package forge.view;

import com.google.gson.JsonObject;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventStartingHandFinalized;
import forge.game.player.PlayerView;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.mockito.Mockito;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Scalar transport is independent of an AI question, current hand and callback/evidence accounting. */
public class SimulationMulliganProcedureTest extends AITest {
    private final SimulationMulliganTraceTest setup = new SimulationMulliganTraceTest();
    private List<JsonObject> facts(java.nio.file.Path path) throws Exception { return setup.read(path).stream().filter(r -> r.get("type").getAsString().equals("AI_MULLIGAN_PROCEDURE")).toList(); }
    private void start(Game game) { game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(), game.getPlayers().get(0), game.getPlayers())); }
    @Test(groups = {"UnitTest", "fast"})
    public void pairedMirrorUsesActualEventScalarsForNonAiAndLeavesPrivilegedOriginalBeforeMirror() throws Exception {
        final var f = setup.fixture(); f.player().dangerouslySetController(new PlayerControllerForTests(f.game(), f.player(), f.player().getLobbyPlayer()));
        final var full = Files.createTempFile("mulligan-procedure-full-", ".jsonl"); final var decisions = Files.createTempFile("mulligan-procedure-decisions-", ".jsonl"); final var originalCalls = new AtomicInteger();
        try (var writer = SimulationTraceWriter.open(full.toString()); var decisionWriter = SimulationTraceWriter.open(decisions.toString())) {
            final var collector = new SimulationTraceCollector(f.game(), writer, decisionWriter, 1, Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(true); start(f.game());
            f.game().observeEventEmission(event -> { if (event instanceof GameEventStartingHandFinalized) { originalCalls.incrementAndGet(); } });
            f.game().fireEvent(new GameEventStartingHandFinalized(f.player(), 42)); collector.checkHealthy(); writer.flush(); decisionWriter.flush();
            final var raw = setup.read(full); final var mirror = facts(full); Assert.assertEquals(mirror.size(), 1); Assert.assertEquals(facts(decisions), mirror); Assert.assertEquals(originalCalls.get(), 1);
            Assert.assertEquals(mirror.get(0).getAsJsonObject("procedure").keySet(), java.util.Set.of("schemaVersion", "kind", "playerId", "handSize")); Assert.assertEquals(mirror.get(0).getAsJsonObject("procedure").get("handSize").getAsInt(), 42);
            final var original = raw.stream().filter(r -> r.get("type").getAsString().equals("STARTING_HAND_FINALIZED")).findFirst().orElseThrow(); Assert.assertEquals(original.get("handSize").getAsInt(), 42); Assert.assertEquals(original.getAsJsonArray("cards").size(), 3);
            Assert.assertEquals(original.get("eventIndex").getAsLong() + 1, mirror.get(0).get("eventIndex").getAsLong()); Assert.assertFalse(setup.read(decisions).stream().anyMatch(r -> r.get("type").getAsString().equals("STARTING_HAND_FINALIZED")));
            Assert.assertTrue(setup.choices(raw).isEmpty()); for (var counts : collector.accountingSnapshots()) { Assert.assertTrue(((Map<?, ?>) counts.get("boundaries")).isEmpty()); Assert.assertEquals(counts.get("collectorStarts"), 0L); Assert.assertEquals(counts.get("collectorTerminals"), 0L); Assert.assertEquals(((Map<?, ?>) counts.get("choiceEvidence")).get("attempts"), 0L); }
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(full); Files.deleteIfExists(decisions); }
    }
    @Test(groups = {"UnitTest", "fast"})
    public void decisionsOnlyFinalScalarCannotTraverseLiveCardViewsOrRepairEventCount() throws Exception {
        final var f = setup.fixture(); final var armed = new AtomicBoolean(); final var accesses = new AtomicInteger();
        final Card poison = new Card(900017L, f.game()) { @Override public CardView getView() { if (armed.get()) { accesses.incrementAndGet(); throw new AssertionError("live privileged card view"); } return super.getView(); } };
        poison.setOwner(f.player()); poison.setController(f.player(), 0); f.player().getZone(ZoneType.Hand).add(poison);
        final var file = Files.createTempFile("mulligan-scalar-only-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(file.toString())) {
            final var collector = new SimulationTraceCollector(f.game(), null, writer, 1, Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(true); start(f.game()); armed.set(true);
            f.game().fireEvent(new GameEventStartingHandFinalized(f.player(), 0)); collector.checkHealthy(); writer.flush(); Assert.assertEquals(accesses.get(), 0); Assert.assertEquals(facts(file).get(0).getAsJsonObject("procedure").get("handSize").getAsInt(), 0); Assert.assertEquals(setup.read(file).size(), 2);
        } finally { armed.set(false); f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }
    @DataProvider public Object[][] refused() { return new Object[][] {{"NO_START"}, {"OFF_AT_START"}, {"RESTORE"}, {"COPY"}, {"UNKNOWN"}, {"CLOSED"}}; }
    @Test(dataProvider = "refused", groups = {"UnitTest", "fast"})
    public void unavailableOriginalPublicationAuthorityOrParticipantCannotEmitFinalFact(String kind) throws Exception {
        final var f = setup.fixture(); final var file = Files.createTempFile("mulligan-scalar-refusal-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(file.toString())) {
            final var collector = new SimulationTraceCollector(f.game(), null, writer, 1, Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(!kind.equals("OFF_AT_START"));
            if (!kind.equals("NO_START")) { start(f.game()); }
            if (kind.equals("OFF_AT_START")) { f.game().setRecordAiDecisions(true); }
            if (kind.equals("RESTORE")) { f.game().setRecordAiDecisions(false); f.game().setRecordAiDecisions(true); }
            if (kind.equals("COPY")) { f.game().markAsSimulationCopy(); }
            if (kind.equals("CLOSED")) { collector.executionFinished("EXCEPTION", new IllegalStateException("closed")); }
            final var view = kind.equals("UNKNOWN") ? new PlayerView(99999L, f.game().getTracker()) : f.player().getView();
            collector.onGameEvent(new GameEventStartingHandFinalized(view, 7)); writer.flush(); Assert.assertTrue(facts(file).isEmpty()); collector.checkHealthy();
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }
    @DataProvider public Object[][] factKinds() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "factKinds", groups = {"UnitTest", "fast"})
    public void actualScalarWriteFailureIsVisibleAndStopsLaterFacts(boolean forced) throws Exception {
        final var f = setup.fixture(); final var file = Files.createTempFile("mulligan-scalar-write-failure-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(file.toString())) {
            final var collector = new SimulationTraceCollector(f.game(), null, writer, 1, Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(true); start(f.game()); writer.close();
            if (forced) { f.game().observeEngine(new forge.game.event.MulliganObservationContext.ForcedKeep(f.procedure())); }
            else { f.game().fireEvent(new GameEventStartingHandFinalized(f.player(), 4)); }
            Assert.expectThrows(java.io.IOException.class, collector::checkHealthy);
            f.game().fireEvent(new GameEventStartingHandFinalized(f.player(), 5)); Assert.assertTrue(facts(file).isEmpty());
            Assert.assertNull(setup.field(setup.field(f.ai(), "mulliganObservation"), "owner"));
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }

    @Test(groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void recordingRestorationDuringPausedGameStartWriteCannotAcquireANewProcedurePermission() throws Exception {
        final var f = setup.fixture(); final var file = Files.createTempFile("mulligan-start-cutoff-", ".jsonl"); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var executor = Executors.newSingleThreadExecutor();
        try (var actual = SimulationTraceWriter.open(file.toString())) {
            final var writer = Mockito.spy(actual);
            Mockito.doAnswer(call -> {
                final Map<?, ?> record = call.getArgument(0);
                if (record.get("type").equals("GAME_STARTED")) { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); }
                return call.callRealMethod();
            }).when(writer).write(Mockito.anyMap());
            final var collector = new SimulationTraceCollector(f.game(), null, writer, 1, Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(true);
            final var event = new GameEventGameStarted(f.game().getRules().getGameType(), f.first(), f.game().getPlayers());
            final var future = executor.submit(() -> collector.onGameEvent(event)); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            f.game().setRecordAiDecisions(false); f.game().setRecordAiDecisions(true); release.countDown(); future.get(5, TimeUnit.SECONDS);
            collector.onGameEvent(new GameEventStartingHandFinalized(f.player(), 7)); collector.checkHealthy(); writer.flush(); Assert.assertTrue(facts(file).isEmpty(), "Restoration borrowed a new recording permission after startup capture had already begun");
        } finally { release.countDown(); executor.shutdownNow(); f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }
}
