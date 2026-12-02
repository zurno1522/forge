package forge.ai;

import forge.game.Game;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.CombatObservationContext;
import forge.game.event.EngineObservationContext;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.event.GameEventAttackersDeclared;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** Real PhaseHandler native retry/error/cancel paths, independent of any AI recorder implementation. */
public class CombatEngineContinuationTest extends AITest {
    private static final class Policy extends PlayerControllerForTests {
        final Card attacker;final Player defender;final List<CombatDeclarationRequest> requests=new ArrayList<>();
        int calls,payCalls;boolean retry,cancel,declineCost;Throwable failure;
        Policy(Game game,Player p,Card attacker,Player defender){super(game,p,p.getLobbyPlayer());this.attacker=attacker;this.defender=defender;}
        @Override public void declareAttackersWithContext(Player p,Combat combat,CombatDeclarationRequest request){requests.add(request);super.declareAttackersWithContext(p,combat,request);}
        @Override public void declareAttackers(Player p,Combat combat){
            calls++;if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}
            if(retry && calls==1){return;}combat.addAttacker(attacker,defender);
            if(cancel){getGame().setGameOver(forge.game.GameEndReason.Draw);}
        }
        @Override public boolean payCombatCost(Card card,forge.game.cost.Cost cost,SpellAbility ability,String prompt){payCalls++;return !declineCost;}
        @Override public void notifyOfValue(SpellAbility ability,GameObject target,String value){ }
    }
    private record Setup(Game game,Policy policy,List<CombatObservationContext> facts,List<Event> events){ }
    private Setup setup(){
        final Game game=initAndCreateGame();final var p=game.getPlayers().get(1);final var other=game.getPlayers().get(0);
        final Card attacker=addCardToZone("Juggernaut",p,ZoneType.Battlefield);attacker.setSickness(false);
        final Policy policy=new Policy(game,p,attacker,other);p.dangerouslySetController(policy);
        final List<CombatObservationContext> facts=new ArrayList<>();final List<Event> events=new ArrayList<>();
        game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event event){events.add(event);}
            @Override public void capture(Event event,EngineObservationContext context){capture(event);if(context instanceof CombatObservationContext fact){facts.add(fact);}}
            @Override public void captureObservation(EngineObservationContext context){if(context instanceof CombatObservationContext fact){facts.add(fact);}}
        });
        return new Setup(game,policy,facts,events);
    }
    private List<CombatObservationContext.Close> closes(Setup s){return s.facts.stream().filter(CombatObservationContext.Close.class::isInstance).map(CombatObservationContext.Close.class::cast).toList();}

    @Test(groups={"UnitTest","fast"})
    public void actualInvalidDeclarationRetryGetsFreshEqualRequestAndOnlyTheFinalAttemptCommits(){
        final Setup s=setup();s.policy.retry=true;
        Assert.assertTrue(s.game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null));
        Assert.assertEquals(s.policy.calls,2);Assert.assertEquals(s.policy.requests.size(),2);
        final var first=s.policy.requests.get(0);final var second=s.policy.requests.get(1);
        Assert.assertEquals(first,second);Assert.assertNotSame(first,second);
        final var ends=closes(s);Assert.assertEquals(ends.stream().map(CombatObservationContext.Close::outcome).toList(),List.of(CombatObservationContext.CloseOutcome.RETRY,CombatObservationContext.CloseOutcome.COMMITTED));
        Assert.assertSame(ends.get(0).request(),first);Assert.assertSame(ends.get(1).request(),second);
        final var commits=s.facts.stream().filter(CombatObservationContext.Commit.class::isInstance).map(CombatObservationContext.Commit.class::cast).toList();
        Assert.assertEquals(commits.size(),1);Assert.assertSame(commits.get(0).request(),second);
        Assert.assertEquals(s.events.stream().filter(GameEventAttackersDeclared.class::isInstance).count(),1L);
        Assert.assertTrue(s.game.getCombat().getAttackers().contains(s.policy.attacker));Assert.assertNull(s.game.getEventObservationFailure());s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"})
    public void declinedNativeAttackCostRepairsTheProposalBeforeTheCommittedEmptyAttack(){
        final Setup s=setup();s.policy.declineCost=true;
        addCardToZone("Propaganda",s.policy.defender,ZoneType.Battlefield);
        Assert.assertTrue(s.game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null));
        Assert.assertEquals(s.policy.calls,1);Assert.assertEquals(s.policy.payCalls,1);
        final var costs=s.facts.stream().filter(CombatObservationContext.Cost.class::isInstance).map(CombatObservationContext.Cost.class::cast).toList();
        Assert.assertEquals(costs.size(),1);Assert.assertFalse(costs.get(0).accepted());Assert.assertSame(costs.get(0).card(),s.policy.attacker);
        Assert.assertTrue(s.game.getCombat().getAttackers().isEmpty());
        final int declined=s.facts.indexOf(costs.get(0));
        Assert.assertTrue(s.facts.subList(declined+1,s.facts.size()).stream().anyMatch(CombatObservationContext.Repair.class::isInstance));
        Assert.assertEquals(closes(s).stream().map(CombatObservationContext.Close::outcome).toList(),List.of(CombatObservationContext.CloseOutcome.COMMITTED));
        final var declared=s.events.stream().filter(GameEventAttackersDeclared.class::isInstance).map(GameEventAttackersDeclared.class::cast).toList();
        Assert.assertEquals(declared.size(),1);Assert.assertTrue(declared.get(0).attackersMap().isEmpty());s.game.closeEventObservations();
    }

    @DataProvider public Object[][] failures(){return new Object[][]{{false},{true}};}
    @Test(dataProvider="failures",groups={"UnitTest","fast"})
    public void originalNativeFailureEscapesEvenWhenItsErrorCloseObserverAlsoThrows(boolean error){
        final Setup s=setup();final Throwable nativeFailure=error?new AssertionError("native declaration"):new IllegalStateException("native declaration");s.policy.failure=nativeFailure;
        final Error observerFailure=new AssertionError("error-close observer");
        s.game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event event){ }
            @Override public void captureObservation(EngineObservationContext context){if(context instanceof CombatObservationContext.Close){throw observerFailure;}}
        });
        Assert.assertSame(Assert.expectThrows(nativeFailure.getClass(),() -> s.game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null)),nativeFailure);
        Assert.assertEquals(nativeFailure.getSuppressed(),new Throwable[]{observerFailure});Assert.assertEquals(s.policy.calls,1);
        Assert.assertEquals(closes(s).size(),1);Assert.assertEquals(closes(s).get(0).outcome(),CombatObservationContext.CloseOutcome.ERROR);
        Assert.assertTrue(s.events.stream().noneMatch(GameEventAttackersDeclared.class::isInstance));s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"})
    public void gameEndingAfterNativeReturnClosesCancelledWithoutFabricatingDeclaredEvent(){
        final Setup s=setup();s.policy.cancel=true;
        s.game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null);
        Assert.assertTrue(s.game.isGameOver());Assert.assertEquals(s.policy.calls,1);
        Assert.assertEquals(closes(s).size(),1);Assert.assertEquals(closes(s).get(0).outcome(),CombatObservationContext.CloseOutcome.CANCELLED);
        Assert.assertTrue(s.events.stream().noneMatch(GameEventAttackersDeclared.class::isInstance));s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"})
    public void failureOfObservedCommittedCloseDoesNotEmitASecondErrorCloseForThatRequest(){
        final Setup s=setup();final Error observerFailure=new AssertionError("committed-close observer");
        s.game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event event){ }
            @Override public void captureObservation(EngineObservationContext context){if(context instanceof CombatObservationContext.Close){throw observerFailure;}}
        });
        Assert.assertSame(Assert.expectThrows(Error.class,() -> s.game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS,null)),observerFailure);
        Assert.assertEquals(closes(s).size(),1);Assert.assertEquals(closes(s).get(0).outcome(),CombatObservationContext.CloseOutcome.COMMITTED);
        Assert.assertEquals(s.events.stream().filter(GameEventAttackersDeclared.class::isInstance).count(),1L);s.game.closeEventObservations();
    }
}
