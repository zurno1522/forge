package forge.view;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.eventbus.Subscribe;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.ai.AiChoiceEvent;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.CombatObservationContext;
import forge.game.event.Event;
import forge.game.event.GameEventAttackersDeclared;
import forge.game.event.GameEventBlockersDeclared;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Real phase/collector continuation, multi-opponent ownership and failure/order boundaries. */
public class SimulationCombatEngineEvidenceTest extends AITest {
    public static final class Bus {
        final List<Event> events=new ArrayList<>();
        @Subscribe public void event(Event event){events.add(event);}
    }
    private List<JsonObject> read(Path p)throws Exception{return Files.readAllLines(p).stream().map(l -> JsonParser.parseString(l).getAsJsonObject()).toList();}
    private Object field(Object o,String name)throws Exception{final var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}

    @Test(groups={"UnitTest","fast"})
    public void actualMultiOpponentDeclarationsHaveSeparateNativeRequestsAndPrivateCommitCloseEvidence()throws Exception{
        final Game game=initAndCreateThreePlayerGame();final var turn=game.getPlayers().get(1);final var first=game.getPlayers().get(0);final var second=game.getPlayers().get(2);
        final Card a=addCardToZone("Grizzly Bears",turn,ZoneType.Battlefield),b=addCardToZone("Runeclaw Bear",turn,ZoneType.Battlefield);
        a.setSickness(false);b.setSickness(false);
        addCardToZone("Grizzly Bears",first,ZoneType.Battlefield);addCardToZone("Runeclaw Bear",second,ZoneType.Battlefield);
        final var ai=(PlayerControllerAi)turn.getController();ai.getAi().setAttackOverride(Map.of(a,first,b,second));
        final Path dir=Files.createTempDirectory("combat-engine-phase-"),full=dir.resolve("full.jsonl"),filtered=dir.resolve("filtered.jsonl");
        final Bus bus=new Bus();game.subscribeToEvents(bus);
        try{
            try(SimulationTraceRun run=SimulationTraceRun.open(full.toString(),filtered.toString(),game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,31L,"HEURISTIC")){
                final var collector=run.beginGame(game,null,null,null);
                game.fireEvent(new GameEventShuffle(turn.getView()));game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(),turn,game.getPlayers()));
                Assert.assertTrue(game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null));
                Assert.assertTrue(game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_BLOCKERS,null));
                for(final var p:game.getPlayers()){Assert.assertNull(field(p.getController(),"pendingCombat"));}
                collector.checkHealthy();run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
            }
            final var raw=read(full);final var decisions=read(filtered);
            Assert.assertEquals(raw.stream().filter(r -> r.has("choice")).toList(),decisions.stream().filter(r -> r.has("choice")).toList());
            final var starts=raw.stream().filter(r -> r.has("choice") && r.getAsJsonObject("choice").get("choiceSchemaVersion").getAsInt()==2
                    && "STARTED".equals(r.getAsJsonObject("choice").get("status").getAsString())).toList();
            Assert.assertEquals(starts.size(),3);
            Assert.assertEquals(starts.stream().map(r -> r.getAsJsonObject("choice").get("chooserPlayerId").getAsLong()).collect(java.util.stream.Collectors.toSet()),java.util.Set.of(turn.getId(),first.getId(),second.getId()));
            for(final var start:starts){
                final var id=start.getAsJsonObject("choice").get("choiceId");
                final var records=raw.stream().filter(r -> r.has("choice") && r.getAsJsonObject("choice").get("choiceId").equals(id)).toList();
                final var facts=records.stream().filter(r -> "EVIDENCE".equals(r.getAsJsonObject("choice").get("status").getAsString())).toList();
                Assert.assertEquals(facts.stream().filter(r -> "ENGINE_COMMIT".equals(r.getAsJsonObject("choice").get("tag").getAsString())).count(),1L);
                final var end=facts.get(facts.size()-1).getAsJsonObject("choice");Assert.assertEquals(end.get("tag").getAsString(),"ENGINE_CLOSE");
                Assert.assertEquals(end.getAsJsonObject("body").get("outcome").getAsString(),"COMMITTED");
                for(final var fact:facts){
                    if("ENGINE_COMMIT".equals(fact.getAsJsonObject("choice").get("tag").getAsString())){
                        final int at=raw.indexOf(fact);Assert.assertTrue(java.util.Set.of("ATTACKERS_DECLARED","BLOCKERS_DECLARED").contains(raw.get(at-1).get("type").getAsString()));
                    }
                }
            }
            Assert.assertEquals(bus.events.stream().filter(e -> e instanceof GameEventAttackersDeclared || e instanceof GameEventBlockersDeclared).map(Object::getClass).toList(),
                    List.of(GameEventAttackersDeclared.class,GameEventBlockersDeclared.class,GameEventBlockersDeclared.class));
            Assert.assertFalse(bus.events.stream().anyMatch(e -> e instanceof AiChoiceEvent c && "EVIDENCE".equals(c.data().get("status")) && ((String)c.data().get("tag")).startsWith("ENGINE_")),"Borrowed engine evidence must not be recursively posted to EventBus");
            Assert.assertEquals(raw.get(1).get("type").getAsString(),"SHUFFLE");Assert.assertEquals(raw.get(2).get("type").getAsString(),"GAME_STARTED");
        }finally{game.closeEventObservations();Files.deleteIfExists(full);Files.deleteIfExists(filtered);Files.deleteIfExists(dir);}
    }

    @Test(groups={"UnitTest","fast"})
    public void failedOptionalCommitProjectionCannotSuppressTheOriginalDeclaredEvent()throws Exception{
        final Game game=initAndCreateGame();final var p=game.getPlayers().get(1);final var other=game.getPlayers().get(0);
        final var flag=new java.util.concurrent.atomic.AtomicBoolean();final RuntimeException failure=new IllegalStateException("optional card getter");
        final Card card=new Card(920000L,game){@Override public Game getGame(){if(flag.get()){throw failure;}return super.getGame();}};
        card.setOwner(p);card.setController(p,0);
        final Path output=Files.createTempFile("combat-engine-failure-",".jsonl");
        try(SimulationTraceWriter writer=SimulationTraceWriter.open(output.toString())){
            final var collector=new SimulationTraceCollector(game,writer,1,Map.of(),null,null,null);collector.attach();game.setRecordAiDecisions(true);
            game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,p);final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
            final var request=new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat);
            ((PlayerControllerAi)p.getController()).declareAttackersWithContext(p,combat,request);
            combat.addAttacker(card,other);flag.set(true);
            game.fireEvent(new GameEventAttackersDeclared(p,ArrayListMultimap.create()),new CombatObservationContext.Commit(request,combat));
            Assert.assertSame(game.getEventObservationFailure(),failure);
            Assert.expectThrows(IOException.class,collector::checkHealthy);
            Assert.expectThrows(IOException.class,() -> collector.executionFinished("TIMEOUT",null));flag.set(false);
        }finally{flag.set(false);game.closeEventObservations();}
        try{
            final var rows=read(output);final int at=java.util.stream.IntStream.range(0,rows.size()).filter(i -> "ATTACKERS_DECLARED".equals(rows.get(i).get("type").getAsString())).findFirst().orElseThrow();
            final var fact=rows.get(at+1).getAsJsonObject("choice");Assert.assertEquals(fact.get("tag").getAsString(),"ENGINE_COMMIT");
            Assert.assertEquals(fact.getAsJsonObject("body").getAsJsonObject("assignment").get("reason").getAsString(),"CAPTURE_FAILED");
        }finally{Files.deleteIfExists(output);}
    }

    @Test(groups={"UnitTest","fast"})
    public void anUnboundDeclaredEventCannotCreateOrBorrowAnAiChoice()throws Exception{
        final Game game=initAndCreateGame();final var p=game.getPlayers().get(1);final Path output=Files.createTempFile("combat-unbound-",".jsonl");
        try(SimulationTraceWriter writer=SimulationTraceWriter.open(output.toString())){
            final var collector=new SimulationTraceCollector(game,writer,1,Map.of(),null,null,null);collector.attach();game.setRecordAiDecisions(true);
            final Combat combat=new Combat(p);final var request=new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat);
            game.fireEvent(new GameEventAttackersDeclared(p,ArrayListMultimap.create()),new CombatObservationContext.Commit(request,combat));
            game.observeEngine(new CombatObservationContext.Close(request,CombatObservationContext.CloseOutcome.COMMITTED));collector.executionFinished("TIMEOUT",null);
        }finally{game.closeEventObservations();}
        try{Assert.assertTrue(read(output).stream().noneMatch(r -> r.has("choice")));}finally{Files.deleteIfExists(output);}
    }
}
