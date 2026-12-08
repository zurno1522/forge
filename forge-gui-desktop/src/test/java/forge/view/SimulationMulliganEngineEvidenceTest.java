package forge.view;

import com.google.gson.JsonObject;
import forge.MulliganDefs.MulliganRule;
import forge.StaticData;
import forge.ai.AITest;
import forge.ai.AiChoiceEvent;
import forge.ai.PlayerControllerAi;
import forge.ai.simulation.DeckPlan;
import forge.ai.simulation.OpeningHand;
import forge.game.Game;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.event.GameEventGameFinished;
import forge.game.event.GameEventGameStarted;
import forge.game.mulligan.MulliganService;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual service -> original native controllers -> detached collector engine evidence -> writer. */
public class SimulationMulliganEngineEvidenceTest extends AITest {
    private final SimulationMulliganTraceTest setup = new SimulationMulliganTraceTest();
    private void initialize(Game game) throws Exception {
        for (Player player : game.getPlayers()) {
            while (player.getCardsIn(ZoneType.Hand).size() < 7) { addCardToZone("Forest", player, ZoneType.Hand); }
            final var ai = (PlayerControllerAi) player.getController(); final var brain = Mockito.spy(ai.getAi()); Mockito.doReturn(true).when(brain).useSmartMulligan(); Mockito.doReturn(DeckPlan.NONE).when(brain).deckPlan(player);
            final var field = PlayerControllerAi.class.getDeclaredField("brains"); field.setAccessible(true); field.set(ai, brain);
        }
    }
    private void perform(Game game, Player first, MulliganRule rule) {
        final var previous = StaticData.instance().getMulliganRule();
        try { StaticData.instance().setMulliganRule(rule); new MulliganService(first).perform(); }
        finally { StaticData.instance().setMulliganRule(previous); }
    }
    private List<JsonObject> evidence(List<JsonObject> choices, String tag) { return choices.stream().map(r -> r.getAsJsonObject("choice")).filter(c -> c.get("status").getAsString().equals("EVIDENCE") && c.get("tag").getAsString().equals(tag)).toList(); }
    private void save(String name, Path full, Path decisions) throws Exception {
        final String root = System.getProperty("forge.mulligan.engineArtifacts"); if (root == null) { return; }
        final var out = Path.of(root, name); Files.createDirectories(out); Files.copy(full, out.resolve("full.jsonl"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); Files.copy(decisions, out.resolve("decisions.jsonl"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    @DataProvider public Object[][] rules() { final var result = new ArrayList<Object[]>(); for (MulliganRule rule : MulliganRule.values()) { result.add(new Object[] {rule, 0}); } result.add(new Object[] {MulliganRule.London, 1}); result.add(new Object[] {MulliganRule.London, 2}); return result.toArray(Object[][]::new); }
    @Test(dataProvider = "rules", groups = {"UnitTest", "fast"})
    public void actualAllRuleServicePublishesMatchingClosesAndMovesWithNoPendingNativeRoots(MulliganRule rule, int rejectCount) throws Exception {
        final var f = setup.fixture(); initialize(f.game()); final Path dir = Files.createTempDirectory("mulligan-engine-"); final Path full = dir.resolve("full.jsonl"), decisions = dir.resolve("decisions.jsonl"); final var asks = new AtomicInteger();
        try {
            try (var run = SimulationTraceRun.open(full.toString(), decisions.toString(), f.game().getRules(), f.game().getMatch().getPlayers(), "GAMES", 1, null, null, null, 12127L, "HEURISTIC"); final var smart = Mockito.mockStatic(OpeningHand.class)) {
                smart.when(() -> OpeningHand.keep(Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any(), Mockito.anyInt())).thenAnswer(call -> { Assert.assertEquals((int) call.getArgument(2), 0, "Keep scoring must not subtract already tucked cards again"); return call.getArgument(0) != f.player() || asks.getAndIncrement() >= rejectCount; });
                smart.when(() -> OpeningHand.toBottom(Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any())).thenAnswer(call -> { final CardCollectionView hand = call.getArgument(1); final int count = call.getArgument(2); final var selected = new CardCollection(); for (int i = 0; i < count; i++) { selected.add(hand.get(i)); } return selected; });
                final var collector = run.beginGame(f.game(), null, null, null); f.game().setStartingPlayer(f.player()); f.game().fireEvent(new GameEventGameStarted(f.game().getRules().getGameType(), f.player(), f.game().getPlayers()));
                perform(f.game(), f.player(), rule);
                for (Player player : f.game().getPlayers()) { Assert.assertNull(setup.field(setup.field(player.getController(), "mulliganObservation"), "pending")); }
                SimulateMatch.finishAsDraw(f.game()); f.game().fireEvent(new GameEventGameFinished()); run.finishGame(collector, "TIMEOUT", null); run.finishNormal();
            }
            final var raw = setup.read(full); final var filtered = setup.read(decisions); final var choices = setup.choices(raw); Assert.assertEquals(setup.choices(filtered), choices);
            final var starts = choices.stream().map(r -> r.getAsJsonObject("choice")).filter(c -> c.get("status").getAsString().equals("STARTED")).toList(); final var closes = evidence(choices, "ENGINE_CLOSE");
            final var procedures = raw.stream().filter(r -> r.get("type").getAsString().equals("AI_MULLIGAN_PROCEDURE")).toList();
            Assert.assertEquals(procedures.stream().filter(r -> r.getAsJsonObject("procedure").get("kind").getAsString().equals("FINAL_HAND_FACT")).count(), 2L);
            Assert.assertEquals(procedures.stream().filter(r -> r.getAsJsonObject("procedure").get("kind").getAsString().equals("FORCED_KEEP_SELECTED")).count(), rule == MulliganRule.Houston ? 2L : 0L);
            Assert.assertEquals(filtered.stream().filter(r -> r.get("type").getAsString().equals("AI_MULLIGAN_PROCEDURE")).toList(), procedures);
            Assert.assertEquals(starts.size(), 2 + 2 * rejectCount); Assert.assertEquals(closes.size(), starts.size());
            for (var start : starts) {
                final var owned = closes.stream().filter(c -> c.get("choiceId").equals(start.get("choiceId"))).toList(); Assert.assertEquals(owned.size(), 1); Assert.assertEquals(owned.get(0).getAsJsonObject("body").get("omittedEvidence").getAsLong(), 0L);
            }
            final var moves = evidence(choices, "MOVE_ROUTINE_RETURNED"); Assert.assertEquals(moves.size(), rule == MulliganRule.Houston ? 6 : rejectCount * (rejectCount + 1) / 2);
            if (rule == MulliganRule.Houston) { Assert.assertTrue(starts.stream().allMatch(c -> c.get("choiceType").getAsString().equals("BOTTOM_BATCH"))); Assert.assertTrue(closes.stream().allMatch(c -> c.getAsJsonObject("body").get("outcome").getAsString().equals("BATCH_ITERATED"))); }
            if (rejectCount > 0) {
                final var selected = closes.stream().filter(c -> c.getAsJsonObject("body").get("outcome").getAsString().equals("MULLIGAN_SELECTED")).findFirst().orElseThrow();
                final var bottom = starts.stream().filter(c -> c.get("choiceType").getAsString().equals("BOTTOM_BATCH")).findFirst().orElseThrow(); Assert.assertNotEquals(selected.get("choiceId"), bottom.get("choiceId"));
                final var selectedRow = choices.stream().filter(r -> r.getAsJsonObject("choice") == selected).findFirst().orElseThrow(); final var bottomRow = choices.stream().filter(r -> r.getAsJsonObject("choice") == bottom).findFirst().orElseThrow(); Assert.assertTrue(selectedRow.get("eventIndex").getAsLong() < bottomRow.get("eventIndex").getAsLong());
            }
            if (rejectCount == 2) {
                final var rawTwo = starts.stream().filter(c -> c.get("choiceType").getAsString().equals("KEEP_HAND") && c.getAsJsonObject("request").get("cardsToReturn").getAsInt() == 2).findFirst().orElseThrow();
                Assert.assertEquals(rawTwo.getAsJsonObject("procedure").get("timesMulliganed").getAsInt(), 2);
                Assert.assertEquals(rawTwo.getAsJsonObject("request").getAsJsonObject("hand").getAsJsonArray("value").size(), 5);
            }
            final var counts = raw.get(raw.size() - 1).getAsJsonObject("observationAccounting").getAsJsonObject("counts"); Assert.assertEquals(counts.get("collectorStarts").getAsInt(), starts.size()); Assert.assertEquals(counts.get("collectorTerminals").getAsInt(), starts.size());
            final int factCount = (int) choices.stream().filter(r -> r.getAsJsonObject("choice").get("status").getAsString().equals("EVIDENCE")).count();
            for (String key : List.of("attempts", "returned", "collectorReceived")) { Assert.assertEquals(counts.getAsJsonObject("choiceEvidence").get(key).getAsInt(), factCount); }
            Assert.assertTrue(counts.getAsJsonObject("choiceEvidence").get("scopeComplete").getAsBoolean()); Assert.assertTrue(counts.get("scopeComplete").getAsBoolean());
            save(rule.name().toLowerCase() + (rejectCount == 2 ? "-redraw-twice" : rejectCount == 1 ? "-redraw" : "-keep"), full, decisions);
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(full); Files.deleteIfExists(decisions); Files.deleteIfExists(dir); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedEngineEvidenceWriteRetiresOldFrameAndKeepsOnlyActualReceipts() throws Exception {
        final var f = setup.fixture(); initialize(f.game()); final var file = Files.createTempFile("mulligan-close-write-", ".jsonl");
        try (var writer = SimulationTraceWriter.open(file.toString()); final var smart = Mockito.mockStatic(OpeningHand.class)) {
            smart.when(() -> OpeningHand.keep(Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any(), Mockito.anyInt())).thenReturn(true);
            final var collector = new SimulationTraceCollector(f.game(), writer, 1, java.util.Map.of(), null, null, null); collector.attach(); f.game().setRecordAiDecisions(true);
            f.game().observeEventEmission(event -> {
                if (event instanceof AiChoiceEvent choice && choice.data().get("status").equals("COMPLETED")) {
                    try { writer.close(); } catch (java.io.IOException e) { throw new IllegalStateException(e); }
                }
            });
            perform(f.game(), f.player(), MulliganRule.London);
            Assert.expectThrows(java.io.IOException.class, collector::checkHealthy); Assert.expectThrows(java.io.IOException.class, () -> collector.executionFinished("NORMAL", null));
            for (Player p : f.game().getPlayers()) { Assert.assertNull(setup.field(setup.field(p.getController(), "mulliganObservation"), "pending")); }
            final var rows = setup.choices(setup.read(file)); Assert.assertEquals(rows.stream().filter(r -> r.getAsJsonObject("choice").get("status").getAsString().equals("STARTED")).count(), 1L);
            Assert.assertEquals(rows.stream().filter(r -> r.getAsJsonObject("choice").get("status").getAsString().equals("COMPLETED")).count(), 1L);
            Assert.assertTrue(evidence(rows, "ENGINE_CLOSE").isEmpty());
            final var sources = collector.accountingSnapshots(); final var evidence = (java.util.Map<?, ?>) sources.get(1).get("choiceEvidence"); final var receipts = sources.get(sources.size() - 1);
            Assert.assertEquals(evidence.get("attempts"), 2L); Assert.assertEquals(evidence.get("returned"), 2L); Assert.assertEquals(((java.util.Map<?, ?>) receipts.get("choiceEvidence")).get("collectorReceived"), 1L);
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualPostAskCancellationClosesAfterOutcomeWithoutInventingAppliedKeep() throws Exception {
        final var f = setup.fixture(); initialize(f.game()); final var file = Files.createTempFile("mulligan-cancel-close-", ".jsonl");
        try {
            try (var run = SimulationTraceRun.open(null, file.toString(), f.game().getRules(), f.game().getMatch().getPlayers(), "GAMES", 1, null, null, null, 12128L, "HEURISTIC"); final var smart = Mockito.mockStatic(OpeningHand.class)) {
                smart.when(() -> OpeningHand.keep(Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any(), Mockito.anyInt())).thenAnswer(call -> { SimulateMatch.finishAsDraw(f.game()); return true; });
                final var collector = run.beginGame(f.game(), null, null, null); f.game().fireEvent(new GameEventGameStarted(f.game().getRules().getGameType(), f.player(), f.game().getPlayers())); perform(f.game(), f.player(), MulliganRule.London);
                f.game().fireEvent(new GameEventGameFinished()); run.finishGame(collector, "TIMEOUT", null); run.finishNormal();
            }
            final var rows = setup.read(file); final var choices = setup.choices(rows); final var closes = evidence(choices, "ENGINE_CLOSE"); Assert.assertEquals(closes.size(), 1); Assert.assertEquals(closes.get(0).getAsJsonObject("body").get("outcome").getAsString(), "CANCELLED");
            final int outcome = java.util.stream.IntStream.range(0, rows.size()).filter(i -> rows.get(i).get("type").getAsString().equals("GAME_OUTCOME")).findFirst().orElseThrow();
            final int close = java.util.stream.IntStream.range(0, rows.size()).filter(i -> rows.get(i).has("choice") && rows.get(i).getAsJsonObject("choice") == closes.get(0)).findFirst().orElseThrow(); Assert.assertTrue(outcome < close);
            Assert.assertEquals(choices.stream().filter(r -> r.getAsJsonObject("choice").get("status").getAsString().equals("STARTED")).count(), 1L);
            final var finals = rows.stream().filter(r -> r.get("type").getAsString().equals("AI_MULLIGAN_PROCEDURE")).toList(); Assert.assertEquals(finals.size(), 2);
            Assert.assertTrue(finals.stream().allMatch(r -> r.get("eventIndex").getAsLong() > rows.get(outcome).get("eventIndex").getAsLong()));
            final String root = System.getProperty("forge.mulligan.engineArtifacts");
            if (root != null) { final var dir = Path.of(root, "cancelled-after-ask"); Files.createDirectories(dir); Files.copy(file, dir.resolve("decisions.jsonl"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        } finally { f.game().closeEventObservations(); Files.deleteIfExists(file); }
    }
}
