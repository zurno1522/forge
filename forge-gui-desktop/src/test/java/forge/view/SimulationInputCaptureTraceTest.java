package forge.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.ai.AiInputCaptureConfig;
import forge.ai.AiNumberChoiceRecorder;
import forge.game.Game;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventShuffle;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class SimulationInputCaptureTraceTest extends AITest {
    @Test(groups = {"UnitTest", "fast"})
    public void truncatedSupplementaryNameKeepsBothTraceOutputsHealthy() throws Exception {
        final Game game = initAndCreateGame();
        final var player = game.getPlayers().get(1);
        final var card = addCardToZone("Memnite", player, ZoneType.Battlefield);
        card.setName("x".repeat(255) + "🧪z");
        final var ability = addCardToZone("Lightning Bolt", player, ZoneType.Hand).getFirstSpellAbility();
        ability.setActivatingPlayer(player);
        final Path directory = Files.createTempDirectory("forge-input-unicode-");
        final Path full = directory.resolve("full.jsonl"), filtered = directory.resolve("decisions.jsonl");
        final var callbacks = new java.util.concurrent.atomic.AtomicInteger();
        try {
            try (var run = SimulationTraceRun.open(full.toString(), filtered.toString(), game.getRules(),
                    game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 11L, "HEURISTIC")) {
                final var collector = run.beginGame(game, null, null, null);
                for (var actor : game.getPlayers()) { game.fireEvent(new GameEventShuffle(actor.getView())); }
                game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(), player.getView(),
                        game.getPlayers().stream().map(actor -> actor.getView()).toList()));
                Assert.assertEquals(AiNumberChoiceRecorder.range(player, ability, "CONTROLLER_NUMBER_RANGE", 0, 7,
                        () -> { callbacks.incrementAndGet(); return 3; }), Integer.valueOf(3));
                run.finishGame(collector, "TIMEOUT", null); run.finishNormal();
                collector.checkHealthy();
            }
            final var choices = read(filtered).stream().filter(r -> "AI_SUBORDINATE_CHOICE".equals(r.get("type").getAsString())).toList();
            Assert.assertEquals(callbacks.get(), 1); Assert.assertEquals(choices.size(), 2);
            Assert.assertEquals(read(full).stream().filter(r -> "AI_SUBORDINATE_CHOICE".equals(r.get("type").getAsString())).toList(), choices);
            final var context = choices.get(0).getAsJsonObject("choice").getAsJsonObject("inputContext");
            Assert.assertTrue(context.getAsJsonObject("policy").getAsJsonArray("cards").asList().stream()
                    .map(element -> element.getAsJsonObject().get("name"))
                    .anyMatch(name -> !name.isJsonNull() && "x".repeat(255).equals(name.getAsString())));
            Assert.assertEquals(read(full).get(1).get("type").getAsString(), "SHUFFLE");
            Assert.assertEquals(read(filtered).get(read(filtered).size() - 1).get("status").getAsString(), "TIMEOUT");
            Assert.assertNull(game.getEventObservationFailure());
        } finally { Files.deleteIfExists(full); Files.deleteIfExists(filtered); Files.deleteIfExists(directory); }
    }

    @DataProvider public Object[][] outputModes() { return new Object[][]{{false},{true}}; }

    @Test(groups={"UnitTest","fast"}) public void accountingCapDoesNotChangeTheConfiguredPolicyOfLaterPlayers() throws Exception {
        final var rules=new forge.game.GameRules(forge.game.GameType.Constructed);
        final var players=new java.util.ArrayList<forge.game.player.RegisteredPlayer>();
        for(int i=0;i<17;i++)players.add(new forge.game.player.RegisteredPlayer(new forge.deck.Deck("p"+i)).setPlayer(new forge.ai.LobbyPlayerAi("p"+i,null)));
        final Game game=new Game(players,rules,new forge.game.Match(rules,players,"Input policy after accounting cap"));game.setAge(forge.game.GameStage.Play);
        final var p=game.getPlayers().get(16);final var ability=addCardToZone("Lightning Bolt",p,ZoneType.Hand).getFirstSpellAbility();ability.setActivatingPlayer(p);
        final Path file=Files.createTempFile("forge-input-cap-",".jsonl");
        try {
            try(var run=SimulationTraceRun.open(null,file.toString(),rules,players,"GAMES",1,null,null,null,11L,"HEURISTIC",AiInputCaptureConfig.hashFour(7))) {
                final var collector=run.beginGame(game,null,null,null);
                Assert.assertEquals(AiNumberChoiceRecorder.range(p,ability,"CONTROLLER_NUMBER_RANGE",0,7,()->3),Integer.valueOf(3));
                run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
                Assert.assertEquals(collector.accountingSnapshots().get(16).get("scopeComplete"),false,"Source accounting must remain explicitly incomplete after its cap");
                Assert.assertEquals(collector.priorityAccountingSnapshots().size(),17,"Reactive accounting also retains at most 16 original sources plus its receipt");
                Assert.assertEquals(collector.priorityAccountingSnapshots().get(16).counts().get("scopeComplete"),false);
            }
            final var start=read(file).stream().filter(r->r.get("type").getAsString().equals("AI_SUBORDINATE_CHOICE")&&r.getAsJsonObject("choice").get("status").getAsString().equals("STARTED")).findFirst().orElseThrow();
            Assert.assertEquals(start.getAsJsonObject("choice").getAsJsonObject("inputContext").getAsJsonObject("admission").get("policy").getAsString(),"HASH_THINNED_V1");
        } finally {Files.deleteIfExists(file);}
    }

    @Test(dataProvider="outputModes",groups={"UnitTest","fast"})
    public void runConfigurationReachesOriginalControllersAndPreservesTimeoutAndFilteredMessages(boolean fullTrace) throws Exception {
        final Game game=initAndCreateGame();final var p=game.getPlayers().get(1);
        final var ability=addCardToZone("Lightning Bolt",p,ZoneType.Hand).getFirstSpellAbility();ability.setActivatingPlayer(p);
        final Path dir=Files.createTempDirectory("forge-hash-input-");final Path full=dir.resolve("full.jsonl"),filtered=dir.resolve("decisions.jsonl");
        try {
            try(var run=SimulationTraceRun.open(fullTrace?full.toString():null,filtered.toString(),game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,11L,"HEURISTIC",AiInputCaptureConfig.hashFour(7))) {
                final var collector=run.beginGame(game,null,null,null);
                for(var actor:game.getPlayers())game.fireEvent(new GameEventShuffle(actor.getView()));
                game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(),p.getView(),game.getPlayers().stream().map(actor->actor.getView()).toList()));
                for(int i=0;i<32;i++)Assert.assertEquals(AiNumberChoiceRecorder.range(p,ability,"CONTROLLER_NUMBER_RANGE",0,7,()->3),Integer.valueOf(3));
                run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
            }
            final List<JsonObject> records=read(filtered);final var starts=records.stream().filter(r->r.get("type").getAsString().equals("AI_SUBORDINATE_CHOICE")&&r.getAsJsonObject("choice").get("status").getAsString().equals("STARTED")).toList();
            Assert.assertEquals(starts.size(),32);int sampled=0,selected=0;long ordinal=0;
            for(var record:starts) {
                final var c=record.getAsJsonObject("choice").getAsJsonObject("inputContext");
                final var a=c.getAsJsonObject("admission");
                Assert.assertEquals(a.get("policy").getAsString(),"HASH_THINNED_V1");Assert.assertEquals(a.get("observationSeed").getAsLong(),7L);Assert.assertEquals(a.get("denominator").getAsInt(),4);Assert.assertEquals(a.get("ordinal").getAsLong(),++ordinal);
                if(a.get("status").getAsString().equals("SAMPLED_OUT")){sampled++;Assert.assertTrue(c.get("policy").isJsonNull());Assert.assertEquals(c.getAsJsonArray("omissions").get(0).getAsJsonObject().get("reason").getAsString(),"ADMISSION_SAMPLED");}
                else{selected++;Assert.assertFalse(c.get("policy").isJsonNull());}
            }
            Assert.assertTrue(sampled>0&&selected>0);Assert.assertEquals(records.get(records.size()-1).get("status").getAsString(),"TIMEOUT");
            if(fullTrace) {
                final var all=read(full);Assert.assertEquals(all.get(1).get("type").getAsString(),"SHUFFLE");
                Assert.assertEquals(all.stream().filter(r->r.get("type").getAsString().equals("AI_SUBORDINATE_CHOICE")).toList(),records.stream().filter(r->r.get("type").getAsString().equals("AI_SUBORDINATE_CHOICE")).toList());
            } else Assert.assertFalse(Files.exists(full));
        } finally {Files.deleteIfExists(full);Files.deleteIfExists(filtered);Files.deleteIfExists(dir);}
    }

    @Test(groups={"UnitTest","fast"}) public void nullRunConfigurationFailsBeforeOpeningOutput() throws Exception {
        final Game game=initAndCreateGame();final Path dir=Files.createTempDirectory("forge-invalid-input-");final Path file=dir.resolve("trace.jsonl");
        try {
            Assert.expectThrows(NullPointerException.class,()->SimulationTraceRun.open(file.toString(),null,game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,1L,"HEURISTIC",null));
            Assert.assertFalse(Files.exists(file));
        } finally {Files.deleteIfExists(file);Files.deleteIfExists(dir);}
    }
    private static List<JsonObject> read(Path path) throws Exception {return Files.readAllLines(path).stream().map(line->JsonParser.parseString(line).getAsJsonObject()).toList();}
}
