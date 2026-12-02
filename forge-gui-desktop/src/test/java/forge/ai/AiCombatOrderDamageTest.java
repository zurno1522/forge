package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.combat.Combat;
import forge.game.combat.CombatDamageRequest;
import forge.game.combat.CombatOrderingRequest;
import forge.game.combat.CombatRequest;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.AbstractMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual bounded capture/recorder/controller units; artificial returns exercise the native result algebra. */
public class AiCombatOrderDamageTest extends AITest {
    private record Setup(Game game, Player chooser, Player other, PlayerControllerAi ai,
                         Combat combat, Card subject, Card a, Card b, List<AiChoiceEvent> events) { }
    private Setup setup(boolean damage) { return setup(damage, AiInputCaptureConfig.prefix()); }
    private Setup setup(boolean damage, AiInputCaptureConfig config) {
        final Game game = initAndCreateGame();
        final Player chooser = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final PlayerControllerAi ai = (PlayerControllerAi) chooser.getController();
        ai.configureInputCapture(config); ai.configureCombatCapture();
        final Combat combat = new Combat(chooser);
        game.getPhaseHandler().devModeSet(damage ? PhaseType.COMBAT_DAMAGE : PhaseType.COMBAT_DECLARE_BLOCKERS, chooser);
        game.getPhaseHandler().setCombat(combat);
        final Card subject = addCardToZone("Grizzly Bears", chooser, ZoneType.Battlefield);
        final Card a = addCardToZone("Llanowar Elves", other, ZoneType.Battlefield);
        final Card b = addCardToZone("Runeclaw Bear", other, ZoneType.Battlefield);
        final List<AiChoiceEvent> events = new ArrayList<>();
        game.observeEventEmission(e -> { if (e instanceof AiChoiceEvent c) { events.add(c); } });
        game.setRecordAiDecisions(true);
        return new Setup(game, chooser, other, ai, combat, subject, a, b, events);
    }
    private CombatOrderingRequest order(Setup s, CardCollection received, CombatOrderingRequest.Origin origin) {
        return new CombatOrderingRequest(origin, s.chooser, s.subject, s.combat, received,
                origin == CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION ? s.b : null);
    }
    private CombatDamageRequest damage(Setup s, CardCollectionView opposition, CardCollectionView remaining) {
        return new CombatDamageRequest(CombatDamageRequest.Origin.PHASE_ATTACKER_DAMAGE, s.chooser,
                s.subject, s.combat, opposition, remaining, 7, s.other, true, CombatDamageRequest.Step.NORMAL);
    }
    private void close(Setup s) { s.ai.retireCombatCapture(); s.game.closeEventObservations(); }
    private Map<?, ?> value(Object p) { return (Map<?, ?>) ((Map<?, ?>) p).get("value"); }
    private List<?> items(Object p) { return (List<?>) ((Map<?, ?>) p).get("value"); }
    private Map<?, ?> terminal(Setup s) { return s.events.get(s.events.size()-1).data(); }
    private Object field(Object o, String name) throws Exception {
        final var f = o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o);
    }

    @DataProvider public Object[][] orderKinds() { return new Object[][] {{"BLOCKER_ORDER"}, {"ATTACKER_ORDER"}, {"BLOCKER_INSERTION"}}; }
    @Test(dataProvider="orderKinds", groups={"UnitTest","fast"})
    public void freezesOfferedBeforeMutationAndReturnsExactNativeSequence(String family) {
        final Setup s = setup(false);
        final var origin = CombatOrderingRequest.Origin.valueOf("PHASE_" + family);
        final CardCollection received = new CardCollection(List.of(s.a, s.b));
        final var request = order(s, received, origin);
        final CardCollection result = new CardCollection(List.of(s.b, s.a));
        Assert.assertSame(AiCombatRecorder.observeQuestion(s.ai, request, family, true, () -> {
            received.clear(); received.add(s.b); return result;
        }), result);
        final var start = s.events.get(0).data();
        Assert.assertEquals(start.get("choiceType"), family);
        Assert.assertEquals(start.get("subject"), Map.of("type","CARD","id",s.subject.getId()));
        final var offered = value(start.get("request"));
        Assert.assertEquals(items(offered.get(family.equals("BLOCKER_INSERTION") ? "priorOrder" : "offered")),
                List.of(Map.of("type","CARD","id",s.a.getId()),Map.of("type","CARD","id",s.b.getId())));
        result.clear();
        Assert.assertEquals(items(value(terminal(s).get("result")).get("items")).size(), 2);
        Assert.assertFalse(start.containsKey("inputContext")); Assert.assertFalse(start.containsKey("abilityId"));
        close(s);
    }

    @DataProvider public Object[][] nativeReturns() { return new Object[][] {{"NULL_ORDER"},{"DEFER"},{"EMPTY"},{"DEFENDER"},{"NEGATIVE_ZERO"},{"NULL_AMOUNT"}}; }
    @Test(dataProvider="nativeReturns", groups={"UnitTest","fast"})
    public void preservesNativeSentinelsEmptyDefenderAndInvalidAmounts(String kind) {
        final boolean ordering = kind.equals("NULL_ORDER"); final Setup s = setup(!ordering);
        final CombatRequest request = ordering ? order(s, new CardCollection(s.a), CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER)
                : damage(s, new CardCollection(s.a), null);
        final Map<Card,Integer> map = new LinkedHashMap<>();
        if (kind.equals("DEFENDER")) { map.put(null, 7); }
        if (kind.equals("NEGATIVE_ZERO")) { map.put(s.a, -2); map.put(null, 0); }
        if (kind.equals("NULL_AMOUNT")) { map.put(s.a, 1); map.put(s.b, null); }
        final Object result = ordering || kind.equals("DEFER") ? null : map;
        Assert.assertSame(AiCombatRecorder.observeQuestion(s.ai, request, ordering ? "BLOCKER_ORDER" : "DAMAGE_ALLOCATION", true, () -> result), result);
        final var projection = (Map<?, ?>) terminal(s).get("result"); final var body = value(projection);
        Assert.assertEquals(body.get("kind"), ordering ? "NULL" : kind.equals("DEFER") ? "DEFER" : "MAP");
        if (kind.equals("NULL_AMOUNT")) {
            Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "UNSUPPORTED");
            Assert.assertEquals(items(body.get("entries")).size(), 1); Assert.assertNull(map.get(s.b));
        } else {
            Assert.assertEquals(projection.get("coverage"), "COMPLETE");
            if (kind.equals("EMPTY")) { Assert.assertEquals(items(body.get("entries")), List.of()); }
            if (kind.equals("DEFENDER")) { Assert.assertEquals(items(body.get("entries")), List.of(Map.of("recipient",Map.of("kind","DEFENDER"),"amount",7))); }
            if (kind.equals("NEGATIVE_ZERO")) { Assert.assertEquals(((Map<?, ?>) items(body.get("entries")).get(0)).get("amount"), -2); }
        }
        close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void receivedRemainingNullAndEmptyAndCallerStepRemainDistinct() {
        final Setup s = setup(true);
        final var absent = AiCombatCapture.beginQuestion(s.ai, damage(s, new CardCollection(s.a), null));
        Assert.assertNull(value(absent.requestProjection()).get("remaining")); absent.retire();
        final var present = AiCombatCapture.beginQuestion(s.ai, damage(s, new CardCollection(s.a), new CardCollection()));
        final var request = value(present.requestProjection());
        Assert.assertEquals(items(request.get("remaining")), List.of());
        Assert.assertEquals(request.get("damage"),7); Assert.assertEquals(request.get("step"),"NORMAL");
        Assert.assertEquals(request.get("side"),"ATTACKER"); present.retire(); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void exhaustedBudgetCannotProbeIteratorOrMapAndLateRetirementReadsNothing() {
        final Setup s = setup(true); final AtomicInteger reads = new AtomicInteger();
        final CardCollection guarded = new CardCollection() {
            @Override public int size() { throw new AssertionError("No size scan permitted"); }
            @Override public Iterator<Card> iterator() { reads.incrementAndGet(); throw new AssertionError("No budget for iterator"); }
        };
        final var capture = AiCombatCapture.beginQuestion(s.ai, damage(s, guarded, null));
        final var state = s.ai.inputContextState(); while (state.acquireWork()) { }
        Assert.assertEquals(capture.requestProjection().get("reason"), "BUDGET_EXHAUSTED");
        final Map<Card,Integer> map = new AbstractMap<>() {
            @Override public Set<Entry<Card,Integer>> entrySet() { throw new AssertionError("No budget for entrySet"); }
        };
        Assert.assertEquals(capture.resultProjection(map).get("reason"), "BUDGET_EXHAUSTED");
        capture.retire(); Assert.assertEquals(capture.resultProjection(map).get("reason"),"CLOSED");
        Assert.assertEquals(reads.get(),0); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void largeLiveIteratorStopsBeforeProbeWhenQuestionAllowanceEnds() {
        final Setup s = setup(false); final AtomicInteger probes = new AtomicInteger(), advances = new AtomicInteger();
        final CardCollection streaming = new CardCollection() {
            @Override public int size() { throw new AssertionError("No size scan"); }
            @Override public Iterator<Card> iterator() {
                return new Iterator<>() {
                    @Override public boolean hasNext() { probes.incrementAndGet(); return true; }
                    @Override public Card next() { advances.incrementAndGet(); return s.a; }
                };
            }
        };
        final var capture = AiCombatCapture.beginQuestion(s.ai, order(s, streaming, CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER));
        final var result = capture.requestProjection();
        Assert.assertEquals(result.get("coverage"),"PREFIX"); Assert.assertEquals(result.get("reason"),"QUESTION_LIMIT");
        final int before = probes.get(); final long work = s.ai.inputContextState().remainingWork();
        Assert.assertTrue(before < 128); Assert.assertTrue(advances.get() <= before);
        capture.requestProjection(); Assert.assertEquals(probes.get(),before); Assert.assertEquals(s.ai.inputContextState().remainingWork(),work);
        Assert.assertFalse(items(value(result).get("offered")).isEmpty()); capture.retire(); close(s);
    }

    @DataProvider public Object[][] bypasses() { return new Object[][] {{"OFF"},{"COPY"},{"PHASE"},{"DELEGATED"},{"LKI"},{"COMBAT"},{"SUBCLASS"},{"WRONG_ORIGIN"},{"ALIAS"},{"REPLACED"}}; }
    @Test(dataProvider="bypasses", groups={"UnitTest","fast"})
    public void unsupportedMetadataDoesNotReadCollectionsOrAllocateState(String cause) throws Exception {
        final Setup s = setup(false);
        final CardCollection guarded = new CardCollection() {
            @Override public Iterator<Card> iterator() { throw new AssertionError("Unsupported collection traversed"); }
        };
        Card subject = s.subject; Combat combat = s.combat; PlayerControllerAi ai = s.ai;
        if (cause.equals("OFF")) { s.game.setRecordAiDecisions(false); }
        if (cause.equals("COPY")) { s.game.markAsSimulationCopy(); }
        if (cause.equals("PHASE")) { s.game.getPhaseHandler().devModeSet(PhaseType.MAIN1,s.chooser); }
        if (cause.equals("DELEGATED")) { subject = s.a; }
        if (cause.equals("LKI")) { subject = forge.game.card.CardCopyService.getLKICopy(subject); }
        if (cause.equals("COMBAT")) { combat = new Combat(s.chooser); }
        if (cause.equals("SUBCLASS")) { ai = new PlayerControllerAi(s.game,s.chooser,s.chooser.getLobbyPlayer()) { }; }
        if (cause.equals("REPLACED")) { s.chooser.dangerouslySetController(new PlayerControllerAi(s.game,s.chooser,s.chooser.getLobbyPlayer())); }
        final var request = new CombatOrderingRequest(cause.equals("WRONG_ORIGIN") ? null : CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER,
                s.chooser,subject,combat,guarded,null);
        final var returned = new CardCollection(); final AtomicInteger callbacks = new AtomicInteger();
        final PlayerControllerAi receiver = ai;
        Assert.assertSame(AiCombatRecorder.observeQuestion(receiver,request,"BLOCKER_ORDER",!cause.equals("ALIAS"),() -> { callbacks.incrementAndGet(); return returned; }), returned);
        Assert.assertEquals(callbacks.get(),1); Assert.assertTrue(s.events.isEmpty());
        Assert.assertNull(field(s.ai,"inputContextState")); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nativeExceptionEscapesIdenticallyAndHasOneErrorTerminal() {
        final Setup s = setup(false); final RuntimeException failure = new IllegalStateException("native callback");
        final var request = order(s,new CardCollection(s.a),CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER);
        Assert.assertSame(Assert.expectThrows(RuntimeException.class,() -> AiCombatRecorder.observeQuestion(s.ai,request,"BLOCKER_ORDER",true,() -> { throw failure; })), failure);
        Assert.assertEquals(terminal(s).get("status"),"ERROR"); Assert.assertNull(terminal(s).get("result"));
        Assert.assertEquals(s.events.size(),2); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void actualOrderingWrapperUsesNativeSortAndInsertionWithoutHelperRoots() {
        final Setup s = setup(false); final CardCollection received = new CardCollection(List.of(s.a,s.b));
        final CardCollection expectedInput = new CardCollection(received);
        final CardCollection expected = AiBlockController.orderBlockers(s.subject,expectedInput);
        final var actual = s.ai.orderBlockersWithContext(s.subject,received,order(s,received,CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER));
        Assert.assertEquals(actual,expected); Assert.assertEquals(received,expectedInput);
        Assert.assertEquals(s.events.size(),2);
        final Card added = addCardToZone("Giant Spider",s.other,ZoneType.Battlefield);
        final var insertion = new CombatOrderingRequest(CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION,s.chooser,s.subject,s.combat,actual,added);
        final var inserted = s.ai.orderBlockerWithContext(s.subject,added,actual,insertion);
        final var withoutNew = new CardCollection(inserted); withoutNew.remove(added);
        Assert.assertEquals(withoutNew,actual); Assert.assertEquals(s.events.size(),4);
        close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void actualDamageWrapperKeepsNativeMapAndDoesNotRecordInternalOrdering() {
        final Setup s = setup(true); final CardCollection opposition = new CardCollection(List.of(s.a,s.b));
        s.combat.addAttacker(s.subject,s.other); s.combat.addBlocker(s.subject,s.a); s.combat.addBlocker(s.subject,s.b);
        final var request = damage(s,opposition,null);
        final var actual = s.ai.assignCombatDamageWithContext(s.subject,opposition,null,7,s.other,true,request);
        Assert.assertNotNull(actual); Assert.assertEquals(actual.values().stream().mapToInt(Integer::intValue).sum(),7);
        Assert.assertEquals(s.events.size(),2); Assert.assertEquals(s.events.get(0).data().get("choiceType"),"DAMAGE_ALLOCATION");
        Assert.assertEquals(value(terminal(s).get("result")).get("kind"),"MAP"); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void sampledOrderAndMapCaptureNeverOpensReceivedOrReturnedCollections() {
        final Setup s = setup(false,AiInputCaptureConfig.hashFour(7));
        final CardCollection guarded = new CardCollection() {
            @Override public Iterator<Card> iterator() { throw new AssertionError("Sampled graph traversal"); }
        };
        AiCombatCapture sampled = null;
        for (int i=0; i<16; i++) {
            final var next = AiCombatCapture.beginQuestion(s.ai,order(s,guarded,CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER));
            if (!next.admitted()) { sampled=next; break; } next.retire();
        }
        Assert.assertNotNull(sampled); final long work=s.ai.inputContextState().remainingWork();
        Assert.assertEquals(sampled.requestProjection().get("reason"),"ADMISSION_SAMPLED");
        Assert.assertEquals(sampled.resultProjection(guarded).get("reason"),"ADMISSION_SAMPLED");
        Assert.assertEquals(s.ai.inputContextState().remainingWork(),work); sampled.retire(); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void iteratorFailureIsVisibleAndCannotChangeTheNativeReturnedObject() {
        final Setup s=setup(false); final RuntimeException failure=new IllegalStateException("observer iterator");
        final CardCollection returned=new CardCollection() {
            @Override public Iterator<Card> iterator() { throw failure; }
        };
        final var request=order(s,new CardCollection(s.a),CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER);
        Assert.assertSame(AiCombatRecorder.observeQuestion(s.ai,request,"BLOCKER_ORDER",true,() -> returned),returned);
        Assert.assertSame(s.game.getEventObservationFailure(),failure);
        Assert.assertEquals(((Map<?,?>)terminal(s).get("result")).get("reason"),"CAPTURE_FAILED"); close(s);
    }

    private static final class Legacy extends PlayerControllerAi {
        final CardCollection sequence=new CardCollection(); final Map<Card,Integer> allocation=new LinkedHashMap<>();
        int calls; RuntimeException failure;
        Legacy(Setup s) { super(s.game,s.chooser,s.chooser.getLobbyPlayer()); }
        private void called() { calls++; if(failure!=null) {throw failure;} }
        @Override public CardCollection orderBlockers(Card a,CardCollection b) {called();return sequence;}
        @Override public CardCollection orderAttackers(Card a,CardCollection b) {called();return sequence;}
        @Override public CardCollection orderBlocker(Card a,Card b,CardCollection c) {called();return sequence;}
        @Override public Map<Card,Integer> assignCombatDamage(Card a,CardCollectionView b,CardCollectionView c,int n,forge.game.GameEntity d,boolean o) {called();return allocation;}
    }
    @DataProvider public Object[][] legacyCases() {return new Object[][] {{0,false},{1,false},{2,false},{3,false},{0,true},{1,true},{2,true},{3,true}};}
    @Test(dataProvider="legacyCases",groups={"UnitTest","fast"})
    public void unknownSubclassContextualWrappersPreserveOriginalVirtualDispatch(int family,boolean fail) {
        final Setup s=setup(family==3); final Legacy legacy=new Legacy(s);
        final CardCollection received=new CardCollection(s.a);
        if(fail) {legacy.failure=new IllegalStateException("legacy native");}
        final java.util.function.Supplier<Object> call=() -> switch(family) {
            case 0 -> legacy.orderBlockersWithContext(s.subject,received,order(s,received,CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER));
            case 1 -> legacy.orderAttackersWithContext(s.subject,received,order(s,received,CombatOrderingRequest.Origin.PHASE_ATTACKER_ORDER));
            case 2 -> legacy.orderBlockerWithContext(s.subject,s.b,received,order(s,received,CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION));
            default -> legacy.assignCombatDamageWithContext(s.subject,received,null,7,s.other,true,damage(s,received,null));
        };
        if(fail) {Assert.assertSame(Assert.expectThrows(RuntimeException.class,call::get),legacy.failure);}
        else {Assert.assertSame(call.get(),family==3?legacy.allocation:legacy.sequence);}
        Assert.assertEquals(legacy.calls,1); Assert.assertTrue(s.events.isEmpty()); close(s);
    }


    @Test(groups={"UnitTest","fast"})
    public void lateCombatInsertionAndFirstStrikeBlockerDamageHaveIndependentCallerRoles() {
        final Setup s=setup(false); s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DAMAGE,s.chooser,false);
        final var late=AiCombatCapture.beginQuestion(s.ai,order(s,new CardCollection(s.a),CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION));
        Assert.assertNotNull(late); late.retire();
        final PlayerControllerAi other=(PlayerControllerAi)s.other.getController();
        s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_FIRST_STRIKE_DAMAGE,s.chooser,false);
        final var request=new CombatDamageRequest(CombatDamageRequest.Origin.PHASE_BLOCKER_DAMAGE,s.other,s.a,s.combat,
                new CardCollection(s.subject),null,2,null,false,CombatDamageRequest.Step.FIRST_STRIKE);
        final var blocker=AiCombatCapture.beginQuestion(other,request); Assert.assertNotNull(blocker);
        final var received=value(blocker.requestProjection()); Assert.assertEquals(received.get("side"),"BLOCKER");
        Assert.assertEquals(received.get("step"),"FIRST_STRIKE"); Assert.assertNull(received.get("defender"));
        Assert.assertEquals(value(blocker.entry()).get("turnPlayerId"),s.chooser.getId()); blocker.retire(); close(s);
    }


    @DataProvider public Object[][] applications() {return new Object[][] {{"NULL"},{"SEQUENCE"},{"DEFER"},{"MAP"}};}
    @Test(dataProvider="applications",groups={"UnitTest","fast"})
    public void engineApplicationRequiresExactRequestCompatibleNativeKindAndThenRetires(String kind)throws Exception {
        final boolean ordering=kind.equals("NULL")||kind.equals("SEQUENCE");final Setup s=setup(!ordering);
        final CombatRequest request=ordering?order(s,new CardCollection(s.a),CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER):damage(s,new CardCollection(s.a),null);
        final Object returned=kind.equals("NULL")||kind.equals("DEFER")?null:kind.equals("MAP")?Map.of(s.a,2):new CardCollection(s.a);
        final var outcome=ordering?forge.game.event.CombatObservationContext.ApplicationOutcome.ORDER_APPLIED:kind.equals("DEFER")
                ?forge.game.event.CombatObservationContext.ApplicationOutcome.DAMAGE_DEFERRED:forge.game.event.CombatObservationContext.ApplicationOutcome.DAMAGE_MAP_APPLIED;
        AiCombatRecorder.observeQuestion(s.ai,request,ordering?"BLOCKER_ORDER":"DAMAGE_ALLOCATION",true,() -> {
            Assert.assertNull(s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Application(request,outcome),null));return returned;
        });
        final long remaining=s.ai.inputContextState().remainingWork();
        final CombatRequest equal=ordering?order(s,((CombatOrderingRequest)request).receivedOrder(),CombatOrderingRequest.Origin.PHASE_BLOCKER_ORDER)
                :damage(s,((CombatDamageRequest)request).opposition(),null);
        Assert.assertEquals(equal,request);Assert.assertNotSame(equal,request);
        Assert.assertNull(s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Application(equal,outcome),null));
        final var wrong=ordering?forge.game.event.CombatObservationContext.ApplicationOutcome.DAMAGE_MAP_APPLIED
                :kind.equals("DEFER")?forge.game.event.CombatObservationContext.ApplicationOutcome.DAMAGE_MAP_APPLIED:forge.game.event.CombatObservationContext.ApplicationOutcome.DAMAGE_DEFERRED;
        Assert.assertNull(s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Application(request,wrong),null));
        final var evidence=s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Application(request,outcome),null);
        Assert.assertNotNull(evidence);Assert.assertEquals(evidence.data().get("ordinal"),1);Assert.assertEquals(evidence.data().get("tag"),"ENGINE_APPLICATION");
        s.ai.combatEvidencePublicationReturned();
        Assert.assertNull(s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Application(request,outcome),null));
        final var end=s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Close(request,kind.equals("DEFER")
                ?forge.game.event.CombatObservationContext.CloseOutcome.DEFERRED:forge.game.event.CombatObservationContext.CloseOutcome.APPLIED),null);
        Assert.assertNotNull(end);s.ai.combatEvidencePublicationReturned();
        Assert.assertNull(field(s.ai,"pendingCombat"));Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        Assert.assertEquals(s.events.size(),2,"Engine evidence is not recursively emitted on EventBus");close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void lostStartStillRetiresAnActuallyDeferredDamageRequest()throws Exception {
        final Setup s=setup(true);final var request=damage(s,new CardCollection(s.a),null);
        final var recorder=s.ai.prepareCombatQuestion(request);final var capture=(AiCombatCapture)field(recorder,"capture");
        capture.finishNative();
        Assert.assertNull(s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Close(request,forge.game.event.CombatObservationContext.CloseOutcome.DEFERRED),null));
        Assert.assertNull(field(s.ai,"pendingCombat"));Assert.assertNull(field(capture,"request"));Assert.assertNull(field(recorder,"game"));close(s);
    }

}
