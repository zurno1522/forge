package forge.ai;

import forge.game.Game;
import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardDamageTable;
import forge.game.combat.Combat;
import forge.game.combat.CombatRequest;
import forge.game.combat.CombatOrderingRequest;
import forge.game.combat.CombatDamageRequest;
import forge.game.event.CombatObservationContext;
import forge.game.event.EngineObservationContext;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Actual Combat callers and consumption, independent of recorder inference or AI policy quality. */
public class CombatOrderDamageContinuationTest extends AITest {
    private static final class Policy extends PlayerControllerForTests {
        final List<CombatRequest> requests = new ArrayList<>();
        CardCollection lastSequence; Map<Card,Integer> lastMap;
        boolean nullOrder, deferOnce, nullMap; Throwable failure;
        Policy(Game game,Player p) {super(game,p,p.getLobbyPlayer());}
        private void fail() {if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}}
        @Override public CardCollection orderBlockersWithContext(Card a,CardCollection b,CombatOrderingRequest r) {requests.add(r);return super.orderBlockersWithContext(a,b,r);}
        @Override public CardCollection orderAttackersWithContext(Card a,CardCollection b,CombatOrderingRequest r) {requests.add(r);return super.orderAttackersWithContext(a,b,r);}
        @Override public CardCollection orderBlockerWithContext(Card a,Card b,CardCollection c,CombatOrderingRequest r) {requests.add(r);return super.orderBlockerWithContext(a,b,c,r);}
        private CardCollection sequence(CardCollection received) {
            fail(); if(nullOrder){return null;}
            final CardCollection result = new CardCollection();
            for(int i=received.size()-1;i>=0;i--){result.add(received.get(i));}
            lastSequence=result;return result;
        }
        @Override public CardCollection orderBlockers(Card a,CardCollection b) {return sequence(b);}
        @Override public CardCollection orderAttackers(Card a,CardCollection b) {return sequence(b);}
        @Override public CardCollection orderBlocker(Card a,Card b,CardCollection old) {
            fail();lastSequence=new CardCollection(old);lastSequence.add(b);return lastSequence;
        }
        @Override public Map<Card,Integer> assignCombatDamageWithContext(Card a,CardCollectionView b,CardCollectionView c,int n,GameEntity d,boolean o,CombatDamageRequest r) {
            requests.add(r);return super.assignCombatDamageWithContext(a,b,c,n,d,o,r);
        }
        @Override public Map<Card,Integer> assignCombatDamage(Card a,CardCollectionView b,CardCollectionView c,int n,GameEntity d,boolean o) {
            fail(); if(nullMap){return null;} if(deferOnce){deferOnce=false;return null;}
            lastMap=new LinkedHashMap<>();lastMap.put(b.getFirst(),n);return lastMap;
        }
    }
    private record Setup(Game game,Player turn,Player other,Policy attack,Policy block,Combat combat,
                         Card a,Card b,Card blocker,List<CombatObservationContext> facts) { }
    private Setup setup(boolean legacy,String attackerName) {
        final Game game=initAndCreateGame();final Player turn=game.getPlayers().get(1),other=game.getPlayers().get(0);
        game.getRules().setOrderCombatants(legacy);
        final Policy attack=new Policy(game,turn),block=new Policy(game,other);
        turn.dangerouslySetController(attack);other.dangerouslySetController(block);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS,turn);
        final Combat combat=new Combat(turn);game.getPhaseHandler().setCombat(combat);
        final Card a=addCardToZone(attackerName,turn,ZoneType.Battlefield),b=addCardToZone("Runeclaw Bear",turn,ZoneType.Battlefield);
        final Card blocker=addCardToZone("Grizzly Bears",other,ZoneType.Battlefield);
        combat.addAttacker(a,other);combat.addBlocker(a,blocker);combat.setBlocked(a,true);
        final List<CombatObservationContext> facts=new ArrayList<>();
        game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event event) { }
            @Override public void captureObservation(EngineObservationContext context) {
                if(context instanceof CombatObservationContext fact){facts.add(fact);}
            }
        });
        return new Setup(game,turn,other,attack,block,combat,a,b,blocker,facts);
    }
    private Object field(Object object,String name)throws Exception {
        final var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);
    }
    @SuppressWarnings("unchecked")
    private Map<Card,CardCollection> orders(Setup s,boolean blockers)throws Exception {
        return (Map<Card,CardCollection>)((com.google.common.base.Supplier<?>)field(s.combat,blockers?"blockersOrderedForDamageAssignment":"attackersOrderedForDamageAssignment")).get();
    }
    private List<CombatObservationContext.CloseOutcome> outcomes(Setup s) {
        return s.facts.stream().filter(CombatObservationContext.Close.class::isInstance).map(CombatObservationContext.Close.class::cast).map(CombatObservationContext.Close::outcome).toList();
    }
    private void prepareDamage(Setup s) {
        s.combat.orderBlockersForDamageAssignment();s.combat.orderAttackersForDamageAssignment();
        s.attack.requests.clear();s.block.requests.clear();s.facts.clear();
        s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,s.turn,false);
    }
    @DataProvider public Object[][] orderPaths(){return new Object[][]{{true,1},{true,2},{false,1},{false,2}};}
    @Test(dataProvider="orderPaths",groups={"UnitTest","fast"})
    public void actualFullBlockerOrderKeepsLegacyAndSmallGroupBypasses(boolean legacy,int size)throws Exception {
        final Setup s=setup(legacy,"Grizzly Bears");
        final CardCollection offered=new CardCollection(s.blocker);
        if(size==2){offered.add(addCardToZone("Llanowar Elves",s.other,ZoneType.Battlefield));}
        s.combat.orderBlockersForDamageAssignment(s.a,offered);
        if(legacy&&size==2){
            Assert.assertEquals(s.attack.requests.size(),1);final var request=(CombatOrderingRequest)s.attack.requests.get(0);
            Assert.assertSame(request.receivedOrder(),offered);Assert.assertSame(request.subject(),s.a);Assert.assertSame(request.combat(),s.combat);
            Assert.assertSame(orders(s,true).get(s.a),s.attack.lastSequence);
            Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED));
            Assert.assertSame(s.facts.get(0).request(),request);Assert.assertSame(s.facts.get(1).request(),request);
        }else{Assert.assertTrue(s.attack.requests.isEmpty());Assert.assertTrue(s.facts.isEmpty());Assert.assertEquals(orders(s,true).get(s.a),offered);}
        s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void actualLateInsertionBorrowsPriorStoredOrderAndOnlyThenAppliesNewOrder()throws Exception {
        final Setup s=setup(true,"Grizzly Bears");s.combat.orderBlockersForDamageAssignment(s.a,new CardCollection(s.blocker));
        final var prior=orders(s,true).get(s.a);s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,s.turn,false);
        final Card added=addCardToZone("Giant Spider",s.other,ZoneType.Battlefield);s.combat.addBlocker(s.a,added);
        Assert.assertEquals(s.attack.requests.size(),1);final var request=(CombatOrderingRequest)s.attack.requests.get(0);
        Assert.assertEquals(request.origin(),CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION);
        Assert.assertSame(request.receivedOrder(),prior);Assert.assertSame(request.newBlocker(),added);
        Assert.assertSame(orders(s,true).get(s.a),s.attack.lastSequence);Assert.assertEquals(s.attack.lastSequence,new CardCollection(List.of(s.blocker,added)));
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void actualMultipleAttackerOrderBelongsToBlockerController()throws Exception {
        final Setup s=setup(true,"Grizzly Bears");s.combat.addAttacker(s.b,s.other);s.combat.addBlocker(s.b,s.blocker);
        s.combat.orderAttackersForDamageAssignment(s.blocker);
        Assert.assertEquals(s.block.requests.size(),1);Assert.assertTrue(s.attack.requests.isEmpty());
        final var request=(CombatOrderingRequest)s.block.requests.get(0);
        Assert.assertEquals(request.origin(),CombatOrderingRequest.Origin.PHASE_ATTACKER_ORDER);Assert.assertSame(request.chooser(),s.other);Assert.assertSame(request.subject(),s.blocker);
        Assert.assertSame(orders(s,false).get(s.blocker),s.block.lastSequence);Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void nativeNullOrderIsActuallyStoredBeforeTheOriginalLoggingFailure()throws Exception {
        final Setup s=setup(true,"Grizzly Bears");s.attack.nullOrder=true;
        Assert.expectThrows(NullPointerException.class,() -> s.combat.orderBlockersForDamageAssignment(s.a,new CardCollection(List.of(s.blocker,s.b))));
        Assert.assertTrue(orders(s,true).containsKey(s.a));Assert.assertNull(orders(s,true).get(s.a));
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED));s.game.closeEventObservations();
    }
    @DataProvider public Object[][] failures(){return new Object[][]{{false},{true}};}
    @Test(dataProvider="failures",groups={"UnitTest","fast"})
    public void nativeOrderingFailureAndSecondaryCloseFailureKeepOriginalIdentity(boolean error) {
        final Setup s=setup(true,"Grizzly Bears");final Throwable nativeFailure=error?new AssertionError("native"):new IllegalStateException("native");s.attack.failure=nativeFailure;
        final Error secondary=new AssertionError("observation close");
        s.game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event e) { }
            @Override public void captureObservation(EngineObservationContext c){if(c instanceof CombatObservationContext.Close){throw secondary;}}
        });
        Assert.assertSame(Assert.expectThrows(nativeFailure.getClass(),() -> s.combat.orderBlockersForDamageAssignment(s.a,new CardCollection(List.of(s.blocker,s.b)))),nativeFailure);
        Assert.assertEquals(nativeFailure.getSuppressed(),new Throwable[]{secondary});Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.ERROR));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void closeFailureCannotInventASecondErrorCloseAfterStoredOrder() {
        final Setup s=setup(true,"Grizzly Bears");final Error failure=new AssertionError("close observer");
        s.game.observeEventEmission(new EventEmissionObserver(){
            @Override public void capture(Event e) { }
            @Override public void captureObservation(EngineObservationContext c){if(c instanceof CombatObservationContext.Close){throw failure;}}
        });
        Assert.assertSame(Assert.expectThrows(Error.class,() -> s.combat.orderBlockersForDamageAssignment(s.a,new CardCollection(List.of(s.blocker,s.b)))),failure);
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void actualAttackerDeferRequeuesAndNextInvocationHasFreshRequestAndAppliedMap() {
        final Setup s=setup(false,"Grizzly Bears");prepareDamage(s);s.attack.deferOnce=true;
        Assert.assertTrue(s.combat.assignCombatDamage(false));
        Assert.assertEquals(s.attack.requests.size(),2);Assert.assertNotSame(s.attack.requests.get(0),s.attack.requests.get(1));
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.DEFERRED,CombatObservationContext.CloseOutcome.APPLIED,CombatObservationContext.CloseOutcome.APPLIED));
        Assert.assertEquals(s.blocker.getAssignedDamageMap().get(s.a),Integer.valueOf(2));Assert.assertEquals(s.a.getAssignedDamageMap().get(s.blocker),Integer.valueOf(2));
        Assert.assertEquals(((CombatDamageRequest)s.attack.requests.get(0)).step(),CombatDamageRequest.Step.NORMAL);
        Assert.assertSame(s.facts.get(0).request(),s.attack.requests.get(0));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void actualFirstAndNormalStepsCarryBothSidesAndAppliedDamageFacts()throws Exception {
        final Setup s=setup(false,"Fencing Ace");prepareDamage(s);
        s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_FIRST_STRIKE_DAMAGE,s.turn,false);
        Assert.assertTrue(s.combat.assignCombatDamage(true));Assert.assertEquals(s.attack.requests.size(),1);Assert.assertTrue(s.block.requests.isEmpty());
        Assert.assertEquals(((CombatDamageRequest)s.attack.requests.get(0)).step(),CombatDamageRequest.Step.FIRST_STRIKE);
        s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,s.turn,false);Assert.assertTrue(s.combat.assignCombatDamage(false));
        Assert.assertEquals(s.attack.requests.size(),2);Assert.assertEquals(s.block.requests.size(),1);
        final var blocker=(CombatDamageRequest)s.block.requests.get(0);
        Assert.assertEquals(blocker.origin(),CombatDamageRequest.Origin.PHASE_BLOCKER_DAMAGE);Assert.assertSame(blocker.chooser(),s.other);Assert.assertNull(blocker.remaining());Assert.assertNull(blocker.defender());
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED,CombatObservationContext.CloseOutcome.APPLIED,CombatObservationContext.CloseOutcome.APPLIED));
        final var table=(CardDamageTable)((com.google.common.base.Supplier<?>)field(s.combat,"damageMap")).get();
        Assert.assertEquals(table.get(s.a,s.blocker),Integer.valueOf(2));Assert.assertEquals(table.get(s.blocker,s.a),Integer.valueOf(2));s.game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void nativeBlockerNullMapRetainsItsConsumptionFailureAndHasNoAppliedWitness() {
        final Setup s=setup(false,"Grizzly Bears");prepareDamage(s);s.block.nullMap=true;
        Assert.expectThrows(NullPointerException.class,() -> s.combat.assignCombatDamage(false));
        Assert.assertEquals(outcomes(s),List.of(CombatObservationContext.CloseOutcome.APPLIED,CombatObservationContext.CloseOutcome.ERROR));
        Assert.assertEquals(s.facts.stream().filter(CombatObservationContext.Application.class::isInstance).count(),1L);s.game.closeEventObservations();
    }
}
