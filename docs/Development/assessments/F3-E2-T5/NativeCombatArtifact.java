package forge.view;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import java.nio.file.Path;

/** A native diagnostic fixture, deliberately stopped without a game outcome. */
public final class NativeCombatArtifact extends AITest {
    public static void main(String[] args) throws Exception { new NativeCombatArtifact().run(Path.of(args[0])); }
    private void run(Path root) throws Exception {
        initializeModel();
        final Game game=initAndCreateGame();final var turn=game.getPlayers().get(1);final var other=game.getPlayers().get(0);
        game.getRules().setOrderCombatants(true);
        for(final var participant:game.getMatch().getPlayers()){participant.getDeck().setName("Native combat diagnostic fixture");}
        final Card a=addCardToZone("Fencing Ace",turn,ZoneType.Battlefield),b=addCardToZone("Runeclaw Bear",turn,ZoneType.Battlefield);
        final Card c=addCardToZone("Grizzly Bears",other,ZoneType.Battlefield),d=addCardToZone("Llanowar Elves",other,ZoneType.Battlefield);
        try(SimulationTraceRun run=SimulationTraceRun.open(root.resolve("fixture-full.jsonl").toString(),root.resolve("fixture-decisions.jsonl").toString(),game.getRules(),game.getMatch().getPlayers(),"GAMES",1,null,null,null,41L,"HEURISTIC")) {
            final var collector=run.beginGame(game,null,null,null);
            game.fireEvent(new GameEventShuffle(turn.getView()));
            game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(),turn,game.getPlayers()));
            game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS,turn);
            final Combat combat=new Combat(turn);game.getPhaseHandler().setCombat(combat);
            combat.addAttacker(a,other);combat.addAttacker(b,other);
            combat.addBlocker(a,c);combat.addBlocker(a,d);combat.addBlocker(b,c);
            combat.setBlocked(a,true);combat.setBlocked(b,true);
            combat.orderBlockersForDamageAssignment();combat.orderAttackersForDamageAssignment();
            final Card added=addCardToZone("Giant Spider",other,ZoneType.Battlefield);
            combat.addBlocker(b,added);combat.orderAttackersForDamageAssignment(added);
            game.getPhaseHandler().devModeSet(PhaseType.COMBAT_FIRST_STRIKE_DAMAGE,turn,false);
            if(!combat.assignCombatDamage(true)){throw new AssertionError("first strike assignment absent");}
            game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,turn,false);
            if(!combat.assignCombatDamage(false)){throw new AssertionError("normal assignment absent");}
            SimulateMatch.finishAsDraw(game);
            game.fireEvent(new forge.game.event.GameEventGameFinished());
            collector.checkHealthy();run.finishGame(collector,"TIMEOUT",null);run.finishNormal();
        } finally {game.closeEventObservations();}
    }
}
