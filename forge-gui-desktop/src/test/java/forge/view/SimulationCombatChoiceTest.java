package forge.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.ai.AiChoiceEvent;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.GameType;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventPlayerControl;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Actual trace setup owns producer configuration, source receipts and authoritative frame retirement. */
public class SimulationCombatChoiceTest extends AITest {
    private Object field(Object o,String name) throws Exception {final var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private List<JsonObject> read(Path p) throws Exception {
        return Files.readAllLines(p).stream().map(line -> JsonParser.parseString(line).getAsJsonObject()).toList();
    }
    @DataProvider public Object[][] modes(){return new Object[][]{{true},{false}};}
    @Test(dataProvider="modes",groups={"UnitTest","fast"})
    public void realNativeDeclarationsHavePairedCapabilitiesReceiptsAndOriginalShuffleOrdering(boolean full) throws Exception {
        final Path dir=Files.createTempDirectory("combat-source-output-");final Path trace=dir.resolve("trace.jsonl"),decisions=dir.resolve("decisions.jsonl");
        final Game game=initAndCreateGame();final var p=game.getPlayers().get(1);final var ai=(PlayerControllerAi)p.getController();
        try {
            try(SimulationTraceRun run=SimulationTraceRun.open(full?trace.toString():null,decisions.toString(),game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,17L,"HEURISTIC")) {
                final var collector=run.beginGame(game,null,null,null);
                game.fireEvent(new GameEventShuffle(p.getView()));
                game.fireEvent(new GameEventGameStarted(GameType.Constructed,p,game.getPlayers()));
                game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,p);
                final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
                ai.declareAttackersWithContext(p,combat,new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat));
                Assert.assertNotNull(field(ai,"pendingCombat"));
                run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
                Assert.assertNull(field(ai,"pendingCombat"));
            }
            final var filtered=read(decisions);final var header=filtered.get(0);
            Assert.assertEquals(header.get("choiceEventSchemaVersion").getAsInt(),2);
            Assert.assertEquals(header.get("combatChoiceSchemaVersion").getAsInt(),1);
            Assert.assertEquals(header.get("observationAccountingSchemaVersion").getAsInt(),2);
            final var choices=filtered.stream().filter(r -> "AI_SUBORDINATE_CHOICE".equals(r.get("type").getAsString())).toList();
            Assert.assertEquals(choices.stream().filter(r -> !"EVIDENCE".equals(r.getAsJsonObject("choice").get("status").getAsString())).count(),2L);Assert.assertEquals(choices.get(0).getAsJsonObject("choice").get("choiceSchemaVersion").getAsInt(),2);
            final var accounting=filtered.get(filtered.size()-1).getAsJsonObject("observationAccounting");
            Assert.assertEquals(accounting.get("schemaVersion").getAsInt(),2);
            final var counts=accounting.getAsJsonObject("counts");Assert.assertEquals(counts.get("collectorStarts").getAsInt(),1);Assert.assertEquals(counts.get("collectorTerminals").getAsInt(),1);
            Assert.assertEquals(counts.getAsJsonObject("choiceEvidence").get("collectorReceived").getAsInt(),
                    choices.stream().filter(r -> "EVIDENCE".equals(r.getAsJsonObject("choice").get("status").getAsString())).count());
            Assert.assertTrue(counts.get("closed").getAsBoolean());
            if(full) {
                final var raw=read(trace);Assert.assertEquals(raw.get(1).get("type").getAsString(),"SHUFFLE");Assert.assertEquals(raw.get(2).get("type").getAsString(),"GAME_STARTED");
                Assert.assertEquals(raw.stream().filter(r -> "AI_SUBORDINATE_CHOICE".equals(r.get("type").getAsString())).toList(),choices);
            } else {Assert.assertFalse(Files.exists(trace));}
        } finally {game.closeEventObservations();Files.deleteIfExists(trace);Files.deleteIfExists(decisions);Files.deleteIfExists(dir);}
    }

    @DataProvider public Object[][] retirements(){return new Object[][]{{"GAME_CLOSE"},{"CONTROLLER_REPLACED"}};}
    @Test(dataProvider="retirements",groups={"UnitTest","fast"})
    public void collectorRetiresBorrowedFrameOnDirectGameCloseOrControllerReplacement(String reason) throws Exception {
        final Path output=Files.createTempFile("combat-retirement-",".jsonl");final Game game=initAndCreateGame();
        final var p=game.getPlayers().get(1);final var ai=(PlayerControllerAi)p.getController();
        try(SimulationTraceWriter writer=SimulationTraceWriter.open(output.toString())) {
            final var collector=new SimulationTraceCollector(game,writer,1,java.util.Map.of(),null,null,null);collector.attach();game.setRecordAiDecisions(true);
            game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,p);
            final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
            ai.declareAttackersWithContext(p,combat,new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat));
            final Object recorder=field(ai,"pendingCombat"),capture=field(recorder,"capture");Assert.assertNotNull(capture);
            if(reason.equals("GAME_CLOSE")){game.closeEventObservations();}
            else {p.dangerouslySetController(new PlayerControllerAi(game,p,p.getLobbyPlayer()));game.fireEvent(new GameEventPlayerControl(p.getView(),"replacement",false));}
            Assert.assertNull(field(ai,"pendingCombat"));
            for(String name:List.of("game","owner","request","state")){Assert.assertNull(field(capture,name));}
            Assert.assertNull(field(recorder,"game"));collector.executionFinished("TIMEOUT",null);
            Assert.assertFalse(read(output).stream().anyMatch(r -> r.has("choice") && "EVIDENCE".equals(r.getAsJsonObject("choice").get("status").getAsString())
                    && "ENGINE_CLOSE".equals(r.getAsJsonObject("choice").get("tag").getAsString())));
        } finally {game.closeEventObservations();Files.deleteIfExists(output);}
    }

    @Test(groups={"UnitTest","fast"})
    public void collectorCountsEvidenceAsEvidenceRatherThanAnotherTerminal() throws Exception {
        final Path output=Files.createTempFile("combat-receipt-",".jsonl");final Game game=initAndCreateGame();
        try(SimulationTraceWriter writer=SimulationTraceWriter.open(output.toString())) {
            final var collector=new SimulationTraceCollector(game,writer,1,java.util.Map.of(),null,null,null);collector.attach();
            // This is a collector transport unit: protocol validity is covered by the strict reader tests.
            game.fireEvent(new AiChoiceEvent(java.util.Map.of("choiceSchemaVersion",2,"choiceId","choice:receipt","status","EVIDENCE")));
            collector.executionFinished("TIMEOUT",null);
            final var aggregate=forge.ai.AiObservationAccounting.combatDiagnostics();
            for(final var snapshot:collector.accountingSnapshots()){aggregate.merge(snapshot);}
            final var counts=aggregate.snapshot();Assert.assertEquals(counts.get("collectorTerminals"),0L);
            Assert.assertEquals(((java.util.Map<?,?>)counts.get("choiceEvidence")).get("collectorReceived"),1L);
        } finally {game.closeEventObservations();Files.deleteIfExists(output);}
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedGameFinalizationRetainsActualSharedChoiceReceiptsRatherThanErasingWrittenRecords() throws Exception {
        final Path output = Files.createTempFile("combat-abort-accounting-", ".jsonl"); final Game game = initAndCreateGame();
        final var player = game.getPlayers().get(1); final var ai = (PlayerControllerAi) player.getController();
        final var failure = new IllegalStateException("choice subscriber");
        try {
            try (var run = SimulationTraceRun.open(null, output.toString(), game.getRules(), game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 19L, "HEURISTIC")) {
                final var collector = run.beginGame(game, null, null, null);
                game.fireEvent(new GameEventGameStarted(GameType.Constructed, player, game.getPlayers()));
                game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, player); final var combat = new Combat(player); game.getPhaseHandler().setCombat(combat);
                game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent) { throw failure; } });
                ai.declareAttackersWithContext(player, combat, new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION, player, player, combat));
                final var thrown = Assert.expectThrows(SimulationTraceRun.TraceFailure.class, () -> run.finishGame(collector, "NORMAL", null));
                Assert.assertSame(thrown.getCause().getCause(), failure); run.finishAborted();
            }
            final var rows = read(output); final var end = rows.get(rows.size() - 1);
            Assert.assertEquals(end.get("status").getAsString(), "ABORTED"); Assert.assertEquals(end.get("gamesFailed").getAsInt(), 1);
            final var accounting = end.getAsJsonObject("observationAccounting"); Assert.assertEquals(accounting.get("gamesAccounted").getAsInt(), 1);
            final var counts = accounting.getAsJsonObject("counts"); Assert.assertTrue(counts.get("closed").getAsBoolean()); Assert.assertFalse(counts.get("scopeComplete").getAsBoolean());
            Assert.assertEquals(counts.get("collectorStarts").getAsLong(), rows.stream().filter(r -> r.has("choice") && r.getAsJsonObject("choice").get("status").getAsString().equals("STARTED")).count());
            Assert.assertEquals(counts.get("collectorStarts").getAsLong(), 1L); Assert.assertEquals(counts.get("collectorTerminals").getAsLong(), 1L);
            Assert.assertEquals(counts.getAsJsonObject("boundaries").getAsJsonObject("COMBAT_ATTACK_DECLARATION").get("finished").getAsLong(), 1L);
        } finally { game.closeEventObservations(); Files.deleteIfExists(output); }
    }
}
