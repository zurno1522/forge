package forge.ai;

import com.google.common.collect.ArrayListMultimap;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.CombatObservationContext;
import forge.game.event.Event;
import forge.game.event.GameEventAttackersDeclared;
import forge.game.event.GameEventBlockersDeclared;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

/** Identity, bound and retirement contracts of the real engine-evidence adapter. */
public class AiCombatEngineEvidenceTest extends AITest {
    private record Setup(Game game, Player p, Player other, PlayerControllerAi ai, Combat combat,
                         CombatDeclarationRequest request, AiObservationAccounting ledger) { }
    private Setup setup(AiInputCaptureConfig config) {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1),other=game.getPlayers().get(0);
        final var ai=(PlayerControllerAi)p.getController();ai.configureInputCapture(config);ai.configureCombatCapture();
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,p);final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
        final var request=new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION,p,p,combat);game.setRecordAiDecisions(true);
        return new Setup(game,p,other,ai,combat,request,ai.observationAccounting());
    }
    private void nativeReturn(Setup s,CombatDeclarationRequest request) {AiCombatRecorder.observeDeclaration(s.ai,s.p,s.combat,request,request.origin(),() -> null);}
    private AiChoiceEvent evidence(Setup s,CombatObservationContext context,Event event) {
        final var value=s.ai.captureCombatEvidence(context,event);if(value!=null){s.ai.combatEvidencePublicationReturned();}return value;
    }
    private Event declared(Setup s){return new GameEventAttackersDeclared(s.p,ArrayListMultimap.create());}
    private Map<?,?> body(AiChoiceEvent event){return (Map<?,?>)event.data().get("body");}
    private Object field(Object o,String name)throws Exception{final var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private void close(Setup s){s.ai.retireCombatCapture();s.game.closeEventObservations();s.ledger.close();}

    @Test(groups={"UnitTest","fast"})
    public void costRepairCommitAndCloseAreDetachedFactsOfTheExactReturnedNativeQuestion()throws Exception{
        final Setup s=setup(AiInputCaptureConfig.prefix());nativeReturn(s,s.request);
        final Card card=addCardToZone("Grizzly Bears",s.p,ZoneType.Battlefield);s.combat.addAttacker(card,s.other);
        final var cost=evidence(s,new CombatObservationContext.Cost(s.request,card,false),null);
        Assert.assertEquals(cost.data().get("tag"),"ENGINE_COST");Assert.assertEquals(body(cost).get("outcome"),"DECLINED");
        final var repair=evidence(s,new CombatObservationContext.Repair(s.request,s.combat),null);
        final var commit=evidence(s,new CombatObservationContext.Commit(s.request,s.combat),declared(s));
        Assert.assertEquals(commit.data().get("ordinal"),3);Assert.assertEquals(body(commit).get("eventType"),"ATTACKERS_DECLARED");
        final var assignment=(Map<?,?>)body(repair).get("assignment");Assert.assertEquals(((List<?>)assignment.get("value")).size(),1);
        s.combat.removeFromCombat(card);Assert.assertEquals(((List<?>)assignment.get("value")).size(),1);
        final Object recorder=field(s.ai,"pendingCombat"),capture=field(recorder,"capture");
        final var end=evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null);
        Assert.assertEquals(end.data().get("ordinal"),4);Assert.assertEquals(body(end),Map.of("outcome","COMMITTED","omittedEvidence",0L));
        Assert.assertNull(field(s.ai,"pendingCombat"));Assert.assertNull(field(capture,"request"));Assert.assertNull(field(recorder,"game"));
        Assert.assertNull(evidence(s,new CombatObservationContext.Repair(s.request,s.combat),null));
        final var counts=(Map<?,?>)s.ledger.snapshot().get("choiceEvidence");Assert.assertEquals(counts.get("attempts"),4L);Assert.assertEquals(counts.get("returned"),4L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void equalRequestWrongCombatWrongEventAndContextOnlyCommitCannotBorrowThePendingChoice(){
        final Setup s=setup(AiInputCaptureConfig.prefix());nativeReturn(s,s.request);final long remaining=s.ai.inputContextState().remainingWork();
        final var equal=new CombatDeclarationRequest(s.request.origin(),s.p,s.p,s.combat);Assert.assertEquals(equal,s.request);
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(equal,s.combat),declared(s)));
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,new Combat(s.p)),declared(s)));
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,s.combat),null));
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,s.combat),new GameEventBlockersDeclared(s.other,Map.of())));
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,s.combat),new GameEventAttackersDeclared(s.other,ArrayListMultimap.create())));
        Assert.assertNull(evidence(s,new CombatObservationContext.Close(equal,CombatObservationContext.CloseOutcome.COMMITTED),null));
        final Game foreign=initAndCreateGame();final var foreignPlayer=foreign.getPlayers().get(1);
        Assert.assertEquals(foreignPlayer.getId(),s.p.getId());foreign.closeEventObservations();
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,s.combat),new GameEventAttackersDeclared(foreignPlayer,ArrayListMultimap.create())),
                "Equal player IDs from another game do not pair an original declared event");
        Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        final var valid=evidence(s,new CombatObservationContext.Commit(s.request,s.combat),declared(s));Assert.assertEquals(valid.data().get("ordinal"),1);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void evidencePrefixStopsOptionalReadsAndStillPublishesTheActualClose(){
        final Setup s=setup(AiInputCaptureConfig.prefix());nativeReturn(s,s.request);
        for(int i=1;i<=16;i++){Assert.assertEquals(evidence(s,new CombatObservationContext.Repair(s.request,s.combat),null).data().get("ordinal"),i);}
        final long remaining=s.ai.inputContextState().remainingWork();
        for(int i=0;i<50;i++){Assert.assertNull(evidence(s,new CombatObservationContext.Repair(s.request,s.combat),null));}
        Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        final var end=evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.RETRY),null);
        Assert.assertEquals(end.data().get("ordinal"),17);Assert.assertEquals(body(end).get("omittedEvidence"),50L);
        Assert.assertEquals(((Map<?,?>)s.ledger.snapshot().get("choiceEvidence")).get("attempts"),17L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void sampledEngineFactsHaveUnavailableGraphsAndNoUnchargedCostIdentityRead(){
        final Setup s=setup(AiInputCaptureConfig.hashFour(7));CombatDeclarationRequest request=s.request;boolean sampled=false;
        for(int i=0;i<16;i++){
            nativeReturn(s,request);final var recorder=fieldUnchecked(s.ai,"pendingCombat");final var capture=(AiCombatCapture)fieldUnchecked(recorder,"capture");
            if("SAMPLED_OUT".equals(capture.admission().get("status"))){sampled=true;break;}
            request=new CombatDeclarationRequest(s.request.origin(),s.p,s.p,s.combat);
        }
        Assert.assertTrue(sampled);final long remaining=s.ai.inputContextState().remainingWork();
        final var repair=evidence(s,new CombatObservationContext.Repair(request,s.combat),null);
        Assert.assertEquals(((Map<?,?>)body(repair).get("assignment")).get("reason"),"ADMISSION_SAMPLED");
        final var failGetter=new java.util.concurrent.atomic.AtomicBoolean();
        final Card unreadable=new Card(910000L,s.game){@Override public Game getGame(){if(failGetter.get()){throw new AssertionError("Sampled-out identity getter");}return super.getGame();}};
        failGetter.set(true);
        Assert.assertNull(evidence(s,new CombatObservationContext.Cost(request,unreadable,true),null));
        Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        final var end=evidence(s,new CombatObservationContext.Close(request,CombatObservationContext.CloseOutcome.COMMITTED),null);
        Assert.assertEquals(body(end).get("omittedEvidence"),1L);close(s);
    }
    private Object fieldUnchecked(Object o,String name){try{return field(o,name);}catch(Exception e){throw new IllegalStateException(e);}}

    @Test(groups={"UnitTest","fast"})
    public void exhaustedSharedBudgetStillAllowsUnavailableCommitAndObservedClose(){
        final Setup s=setup(AiInputCaptureConfig.prefix());nativeReturn(s,s.request);final var state=s.ai.inputContextState();while(state.acquireWork()){ }
        final var commit=evidence(s,new CombatObservationContext.Commit(s.request,s.combat),declared(s));
        Assert.assertEquals(((Map<?,?>)body(commit).get("assignment")).get("reason"),"BUDGET_EXHAUSTED");
        Assert.assertNotNull(evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null));
        Assert.assertEquals(state.remainingWork(),0L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nativeErrorOnlyAcceptsErrorCloseAndCannotBecomeACommittedAttempt(){
        final Setup s=setup(AiInputCaptureConfig.prefix());final RuntimeException failure=new IllegalStateException("native");
        Assert.assertSame(Assert.expectThrows(RuntimeException.class,() -> AiCombatRecorder.observeDeclaration(s.ai,s.p,s.combat,s.request,s.request.origin(),() -> {throw failure;})),failure);
        Assert.assertNull(evidence(s,new CombatObservationContext.Commit(s.request,s.combat),declared(s)));
        Assert.assertNull(evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null));
        Assert.assertNotNull(evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.ERROR),null));close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void observedCloseRetiresEvenWhenNoStartCouldBePublished()throws Exception{
        final Setup s=setup(AiInputCaptureConfig.prefix());final var pending=s.ai.prepareCombatDeclaration(s.p,s.combat,s.request);
        final AiCombatCapture capture=(AiCombatCapture)field(pending,"capture");capture.finishNative();
        Assert.assertNull(evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.CANCELLED),null));
        Assert.assertNull(field(s.ai,"pendingCombat"));Assert.assertNull(field(capture,"request"));Assert.assertNull(field(pending,"game"));close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void omittedEvidenceSaturatesAndMakesAccountingIncomplete()throws Exception{
        final Setup s=setup(AiInputCaptureConfig.prefix());nativeReturn(s,s.request);final Object recorder=field(s.ai,"pendingCombat");
        final var count=recorder.getClass().getDeclaredField("evidenceCount");count.setAccessible(true);count.setInt(recorder,16);
        final var omitted=recorder.getClass().getDeclaredField("omittedEvidence");omitted.setAccessible(true);omitted.setLong(recorder,Long.MAX_VALUE);
        Assert.assertNull(evidence(s,new CombatObservationContext.Repair(s.request,s.combat),null));
        final var end=evidence(s,new CombatObservationContext.Close(s.request,CombatObservationContext.CloseOutcome.COMMITTED),null);
        Assert.assertEquals(body(end).get("omittedEvidence"),Long.MAX_VALUE);Assert.assertEquals(s.ledger.snapshot().get("scopeComplete"),false);
        Assert.assertEquals(((Map<?,?>)s.ledger.snapshot().get("choiceEvidence")).get("scopeComplete"),false);close(s);
    }
}
