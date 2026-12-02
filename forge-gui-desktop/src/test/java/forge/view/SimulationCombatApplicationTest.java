package forge.view;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Actual AI/Combat/collector ordering, late insertion and allocation in both output representations. */
public class SimulationCombatApplicationTest extends AITest {
    private List<JsonObject> read(Path p)throws Exception {return Files.readAllLines(p).stream().map(l -> JsonParser.parseString(l).getAsJsonObject()).toList();}
    @Test(groups={"UnitTest","fast"})
    public void actualNativeAllOrderingKindsAndBothDamageStepsHavePrivateAppliedCloses()throws Exception {
        final Game game=initAndCreateGame();final var turn=game.getPlayers().get(1);final var other=game.getPlayers().get(0);
        game.getRules().setOrderCombatants(true);
        final Card a=addCardToZone("Fencing Ace",turn,ZoneType.Battlefield),b=addCardToZone("Runeclaw Bear",turn,ZoneType.Battlefield);
        final Card c=addCardToZone("Grizzly Bears",other,ZoneType.Battlefield),d=addCardToZone("Llanowar Elves",other,ZoneType.Battlefield);
        final Path dir=Files.createTempDirectory("combat-applied-"),full=dir.resolve("full.jsonl"),filtered=dir.resolve("filtered.jsonl");
        final SimulationCombatEngineEvidenceTest.Bus bus=new SimulationCombatEngineEvidenceTest.Bus();game.subscribeToEvents(bus);
        try {
            try(SimulationTraceRun run=SimulationTraceRun.open(full.toString(),filtered.toString(),game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,41L,"HEURISTIC")) {
                final var collector=run.beginGame(game,null,null,null);
                game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS,turn);
                final Combat combat=new Combat(turn);game.getPhaseHandler().setCombat(combat);
                combat.addAttacker(a,other);combat.addAttacker(b,other);
                combat.addBlocker(a,c);combat.addBlocker(a,d);combat.addBlocker(b,c);
                combat.setBlocked(a,true);combat.setBlocked(b,true);
                combat.orderBlockersForDamageAssignment();combat.orderAttackersForDamageAssignment();
                final Card added=addCardToZone("Giant Spider",other,ZoneType.Battlefield);
                combat.addBlocker(b,added);combat.orderAttackersForDamageAssignment(added);
                game.getPhaseHandler().devModeSet(PhaseType.COMBAT_FIRST_STRIKE_DAMAGE,turn,false);Assert.assertTrue(combat.assignCombatDamage(true));
                game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,turn,false);Assert.assertTrue(combat.assignCombatDamage(false));
                collector.checkHealthy();run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
            }
            final var raw=read(full);final var decisions=read(filtered);
            final var choices=raw.stream().filter(r -> r.has("choice")).toList();
            Assert.assertEquals(choices,decisions.stream().filter(r -> r.has("choice")).toList());
            final var starts=choices.stream().filter(r -> "STARTED".equals(r.getAsJsonObject("choice").get("status").getAsString())).toList();
            Assert.assertEquals(starts.stream().map(r -> r.getAsJsonObject("choice").get("choiceType").getAsString()).collect(Collectors.toSet()),
                    Set.of("BLOCKER_ORDER","ATTACKER_ORDER","BLOCKER_INSERTION","DAMAGE_ALLOCATION"));
            Assert.assertEquals(starts.size(),9);
            for(final var start:starts) {
                final var id=start.getAsJsonObject("choice").get("choiceId");
                final var records=choices.stream().filter(r -> r.getAsJsonObject("choice").get("choiceId").equals(id)).map(r -> r.getAsJsonObject("choice")).toList();
                Assert.assertEquals(records.size(),4);Assert.assertEquals(records.get(1).get("status").getAsString(),"COMPLETED");
                Assert.assertEquals(records.get(2).get("tag").getAsString(),"ENGINE_APPLICATION");
                Assert.assertEquals(records.get(3).get("tag").getAsString(),"ENGINE_CLOSE");
                Assert.assertEquals(records.get(3).getAsJsonObject("body").get("outcome").getAsString(),"APPLIED");
            }
            final var steps=starts.stream().filter(r -> "DAMAGE_ALLOCATION".equals(r.getAsJsonObject("choice").get("choiceType").getAsString()))
                    .map(r -> r.getAsJsonObject("choice").getAsJsonObject("request").getAsJsonObject("value").get("step").getAsString()).collect(Collectors.toSet());
            Assert.assertEquals(steps,Set.of("FIRST_STRIKE","NORMAL"));
            Assert.assertFalse(bus.events.stream().anyMatch(e -> e instanceof forge.ai.AiChoiceEvent choice && "EVIDENCE".equals(choice.data().get("status"))));
            final var accounting=raw.stream().filter(r -> r.has("observationAccounting")).reduce((a1,a2)->a2).orElseThrow().getAsJsonObject("observationAccounting");
            Assert.assertEquals(accounting.getAsJsonObject("counts").getAsJsonObject("choiceEvidence").get("attempts").getAsLong(),18L);
        } finally {game.closeEventObservations();Files.deleteIfExists(full);Files.deleteIfExists(filtered);Files.deleteIfExists(dir);}
    }
}
