package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.event.Event;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Real recorder, native controller and ingress lifetimes; injected callbacks test the recorder's unit contract. */
public class AiCombatRecorderTest extends AITest {
    private record Setup(Game game, Player chooser, Player other, PlayerControllerAi ai, Combat combat,
                         CombatDeclarationRequest request, AiObservationAccounting ledger, List<AiChoiceEvent> choices) { }
    private Setup setup(boolean attack) {
        final Game game = initAndCreateGame();
        final Player turn = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final Player chooser = attack ? turn : other;
        final var ai = (PlayerControllerAi) chooser.getController(); ai.configureInputCapture(); ai.configureCombatCapture();
        final Combat combat = new Combat(turn);
        game.getPhaseHandler().devModeSet(attack ? PhaseType.COMBAT_DECLARE_ATTACKERS : PhaseType.COMBAT_DECLARE_BLOCKERS, turn);
        game.getPhaseHandler().setCombat(combat);
        final var request = new CombatDeclarationRequest(attack ? CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION
                : CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,chooser,chooser,combat);
        final List<AiChoiceEvent> choices = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent c) { choices.add(c); } });
        game.setRecordAiDecisions(true);
        return new Setup(game,chooser,other,ai,combat,request,ai.observationAccounting(),choices);
    }
    private void close(Setup s) { s.ai.retireCombatCapture(); s.game.closeEventObservations(); s.ledger.close(); }
    private Map<?, ?> cell(Setup s, String boundary) { return (Map<?, ?>) ((Map<?, ?>) s.ledger.snapshot().get("boundaries")).get(boundary); }
    private Object field(Object o,String name) throws Exception {
        for(Class<?> type=o.getClass();type!=null;type=type.getSuperclass()) {
            try {final var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(name);
    }
    private AiCombatCapture pendingCapture(Setup s) throws Exception { return (AiCombatCapture) field(field(s.ai,"pendingCombat"),"capture"); }
    private void nativeCall(Setup s,boolean attack) {
        if (attack) { s.ai.declareAttackersWithContext(s.chooser,s.combat,s.request); }
        else { s.ai.declareBlockersWithContext(s.chooser,s.combat,s.request); }
    }

    @DataProvider public Object[][] restoredAuthority() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "restoredAuthority", groups = {"UnitTest", "fast"})
    public void nativeCallbackStillReturnsOnceButOldTerminalCannotPublishAfterRestoredAuthority(boolean controller) {
        final Setup s = setup(true); final var calls = new AtomicInteger(); final Object expected = new Object();
        final Object result = AiCombatRecorder.observeDeclaration(s.ai, s.chooser, s.combat, s.request, s.request.origin(), () -> {
            calls.incrementAndGet();
            if (controller) {
                s.chooser.dangerouslySetController(new PlayerControllerAi(s.game, s.chooser, s.chooser.getLobbyPlayer()));
                s.chooser.dangerouslySetController(s.ai);
            } else { s.game.setRecordAiDecisions(false); s.game.setRecordAiDecisions(true); }
            return expected;
        });
        Assert.assertSame(result, expected); Assert.assertEquals(calls.get(), 1);
        Assert.assertEquals(s.choices.size(), 1, "Old native terminal published under newly restored authority");
        Assert.assertEquals(s.choices.get(0).data().get("status"), "STARTED");
        final var counts = cell(s, "COMBAT_ATTACK_DECLARATION");
        Assert.assertEquals(counts.get("callbackReturned"), 1L); Assert.assertEquals(counts.get("terminalAttempts"), 0L);
        final var next = new CombatDeclarationRequest(s.request.origin(), s.chooser, s.chooser, s.combat);
        AiCombatRecorder.observeDeclaration(s.ai, s.chooser, s.combat, next, next.origin(), () -> { calls.incrementAndGet(); return null; });
        Assert.assertEquals(calls.get(), 2); Assert.assertEquals(s.choices.size(), 3);
        Assert.assertNotEquals(s.choices.get(1).data().get("choiceId"), s.choices.get(0).data().get("choiceId"));
        Assert.assertEquals(s.choices.get(2).data().get("status"), "COMPLETED");
        Assert.assertNull(s.game.getEventObservationFailure()); close(s);
    }

    @DataProvider public Object[][] declarations() { return new Object[][]{{true},{false}}; }
    @Test(dataProvider="declarations",groups={"UnitTest","fast"})
    public void exactNativeDeclarationsEmitDetachedSourceFreeStartAndNativeTerminal(boolean attack) throws Exception {
        final Setup s=setup(attack);
        if (attack) {
            final Card attacker=addCardToZone("Grizzly Bears",s.chooser,ZoneType.Battlefield); attacker.setSickness(false);
        }
        nativeCall(s,attack);
        final List<AiChoiceEvent> roots=s.choices.stream().filter(c -> Integer.valueOf(2).equals(c.data().get("choiceSchemaVersion")) && !"EVIDENCE".equals(c.data().get("status"))).toList();
        Assert.assertEquals(roots.size(),2);
        final var start=roots.get(0).data(); final var terminal=roots.get(1).data();
        Assert.assertEquals(start.keySet(),java.util.Set.of("choiceSchemaVersion","choiceId","status","choiceType","boundary","chooserPlayerId",
                "chooserKind","subject","origin","parentChoiceId","entry","admission","request"));
        Assert.assertEquals(start.get("chooserPlayerId"),s.chooser.getId()); Assert.assertNull(start.get("parentChoiceId"));
        Assert.assertEquals(terminal.get("status"),"COMPLETED"); Assert.assertEquals(terminal.get("choiceId"),start.get("choiceId"));
        Assert.assertEquals(((Map<?,?>)terminal.get("result")).get("coverage"),"COMPLETE");
        Assert.assertEquals(((Map<?,?>)start.get("admission")).get("ordinal"),1L);
        Assert.assertTrue(pendingCapture(s).nativeFinished()); Assert.assertTrue(pendingCapture(s).matches(s.request));
        final var counts=cell(s,attack ? "COMBAT_ATTACK_DECLARATION" : "COMBAT_BLOCK_DECLARATION");
        for(String name:List.of("entered","prepared","callbackStarted","callbackReturned","startAttempts","startReturned","terminalAttempts","terminalReturned","finished")) {
            Assert.assertEquals(counts.get(name),1L,name);
        }
        Assert.assertEquals(counts.get("omitted"),0L);
        final var frozen=terminal.get("result"); s.combat.endCombat(); Assert.assertSame(terminal.get("result"),frozen);
        close(s);
    }

    @DataProvider public Object[][] nativeFailures() { return new Object[][]{{false},{true}}; }
    @Test(dataProvider="nativeFailures",groups={"UnitTest","fast"})
    public void nativeExceptionIdentityIsPreservedAndErrorTerminalDoesNotClaimAResult(boolean error) {
        final Setup s=setup(true); final Throwable original=error ? new AssertionError("native") : new IllegalStateException("native");
        final AtomicInteger calls=new AtomicInteger();
        final Runnable action=() -> AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> {
            calls.incrementAndGet(); if (original instanceof Error e) {throw e;} throw (RuntimeException)original;
        });
        Assert.assertSame(Assert.expectThrows(original.getClass(),action::run),original); Assert.assertEquals(calls.get(),1);
        Assert.assertEquals(s.choices.size(),2); Assert.assertEquals(s.choices.get(1).data().get("status"),"ERROR");
        Assert.assertNull(s.choices.get(1).data().get("result"));
        Assert.assertEquals(cell(s,"COMBAT_ATTACK_DECLARATION").get("callbackThrew"),1L);
        Assert.assertNull(s.game.getEventObservationFailure()); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nestedIngressCannotReplaceAnActiveFrameOrTakeAnotherTicket() throws Exception {
        final Setup s=setup(true); final AtomicInteger inner=new AtomicInteger();
        s.game.observeEventEmission(event -> {
            if(event instanceof AiChoiceEvent c && Integer.valueOf(2).equals(c.data().get("choiceSchemaVersion")) && "STARTED".equals(c.data().get("status"))) {
                final var nested=new CombatDeclarationRequest(s.request.origin(),s.chooser,s.chooser,s.combat);
                AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,nested,nested.origin(),() -> {inner.incrementAndGet();return null;});
            }
        });
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> null);
        Assert.assertEquals(inner.get(),1); Assert.assertEquals(s.choices.size(),2);
        Assert.assertTrue(pendingCapture(s).matches(s.request));
        Assert.assertEquals(s.ai.inputContextState().nextAdmission().get("ordinal"),2L);
        final var counts=cell(s,"COMBAT_ATTACK_DECLARATION"); Assert.assertEquals(counts.get("entered"),2L);
        Assert.assertEquals(counts.get("prepared"),1L); Assert.assertEquals(counts.get("omittedUnsupported"),1L);
        Assert.assertEquals(counts.get("callbackReturned"),2L); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void subsequentNativeQuestionRetiresPriorAttemptWithoutInventingEngineClose() throws Exception {
        final Setup s=setup(true);
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> null);
        final var old=pendingCapture(s);
        final var next=new CombatDeclarationRequest(s.request.origin(),s.chooser,s.chooser,s.combat);
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,next,next.origin(),() -> null);
        Assert.assertEquals(s.choices.size(),4); Assert.assertFalse(old.matches(s.request));
        Assert.assertNull(field(old,"request")); Assert.assertTrue(pendingCapture(s).matches(next));
        Assert.assertNotEquals(s.choices.get(0).data().get("choiceId"),s.choices.get(2).data().get("choiceId"));
        Assert.assertFalse(s.choices.stream().anyMatch(c -> "EVIDENCE".equals(c.data().get("status")))); close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void closingAfterStartDoesNotCancelOrRepeatTheNativeCallbackAndEmitsNoLateTerminal() throws Exception {
        final Setup s=setup(true); final AtomicInteger calls=new AtomicInteger();
        final AiCombatCapture[] observed={null};
        s.game.observeEventEmission(event -> {
            if(event instanceof AiChoiceEvent c && "STARTED".equals(c.data().get("status"))) {
                try {observed[0]=pendingCapture(s);} catch(Exception e) {throw new IllegalStateException(e);}
                s.ai.retireCombatCapture(); s.game.closeEventObservations();
            }
        });
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> {calls.incrementAndGet();return null;});
        Assert.assertEquals(calls.get(),1); Assert.assertEquals(s.choices.size(),1);
        Assert.assertNull(field(observed[0],"request")); Assert.assertNull(field(s.ai,"pendingCombat"));
        Assert.assertEquals(cell(s,"COMBAT_ATTACK_DECLARATION").get("callbackReturned"),1L);
        Assert.assertEquals(cell(s,"COMBAT_ATTACK_DECLARATION").get("terminalAttempts"),0L); close(s);
    }

    private static final class LegacyAi extends PlayerControllerAi {
        int calls; Throwable failure;
        LegacyAi(Game game,Player player,forge.LobbyPlayer lobby) {super(game,player,lobby);}
        private void call(){calls++; if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}}
        @Override public void declareAttackers(Player p,Combat combat){call();}
        @Override public void declareBlockers(Player p,Combat combat){call();}
    }
    @DataProvider public Object[][] legacyCases() { return new Object[][]{{true,false},{false,false},{true,true},{false,true}}; }
    @Test(dataProvider="legacyCases",groups={"UnitTest","fast"})
    public void unsupportedSubclassUsesOriginalVirtualMethodExactlyOnceWithoutStateOrRoot(boolean attack,boolean fail) throws Exception {
        final var lobby=new LobbyPlayerAi("Legacy",null) {
            @Override public Player createIngamePlayer(Game game,long id) {
                final Player player=new Player(getName(),game,id);
                player.setFirstController(new LegacyAi(game,player,this)); return player;
            }
        };
        final var players=List.of(new forge.game.player.RegisteredPlayer(new forge.deck.Deck()).setPlayer(lobby),
                new forge.game.player.RegisteredPlayer(new forge.deck.Deck()).setPlayer(new LobbyPlayerAi("Other",null)));
        final var rules=new forge.game.GameRules(forge.game.GameType.Constructed);
        final Game game=new Game(players,rules,new forge.game.Match(rules,players,"Legacy dispatch"));
        final Player p=game.getPlayers().get(0); final LegacyAi legacy=(LegacyAi)p.getController();
        legacy.configureInputCapture(); legacy.configureCombatCapture();
        if(fail){legacy.failure=attack ? new IllegalStateException("legacy") : new AssertionError("legacy");}
        game.setAge(forge.game.GameStage.Play);
        game.getPhaseHandler().devModeSet(attack?PhaseType.COMBAT_DECLARE_ATTACKERS:PhaseType.COMBAT_DECLARE_BLOCKERS,p);
        final Combat combat=new Combat(p);game.getPhaseHandler().setCombat(combat);
        final var request=new CombatDeclarationRequest(attack?CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION
                :CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,p,p,combat);
        final List<Event> events=new ArrayList<>(); game.observeEventEmission(events::add);game.setRecordAiDecisions(true);
        final Runnable call=() -> {if(attack){legacy.declareAttackersWithContext(p,combat,request);}else{legacy.declareBlockersWithContext(p,combat,request);}};
        if(fail){Assert.assertSame(Assert.expectThrows(legacy.failure.getClass(),call::run),legacy.failure);}else{call.run();}
        Assert.assertEquals(legacy.calls,1); Assert.assertNull(field(legacy,"inputContextState"));
        Assert.assertFalse(events.stream().anyMatch(AiChoiceEvent.class::isInstance));
        final var counts=(Map<?,?>)((Map<?,?>)legacy.observationAccounting().snapshot().get("boundaries")).get(attack?"COMBAT_ATTACK_DECLARATION":"COMBAT_BLOCK_DECLARATION");
        Assert.assertEquals(counts.get("omittedUnsupported"),1L); Assert.assertEquals(counts.get(fail?"callbackThrew":"callbackReturned"),1L);
        legacy.retireCombatCapture();game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"})
    public void wrongMethodOriginIsOmittedBeforeTicketButCallbackStillRunsOnce() {
        final Setup s=setup(true); final AtomicInteger calls=new AtomicInteger();
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,() -> {calls.incrementAndGet();return null;});
        Assert.assertEquals(calls.get(),1);Assert.assertTrue(s.choices.isEmpty());
        Assert.assertEquals(s.ai.inputContextState().nextAdmission().get("ordinal"),1L);
        Assert.assertEquals(cell(s,"COMBAT_BLOCK_DECLARATION").get("omittedUnsupported"),1L);close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void nativeFailureStillEscapesUnchangedWhenErrorTerminalObservationAlsoThrows() {
        final Setup s=setup(true);final RuntimeException nativeFailure=new IllegalStateException("native");
        final Error observerFailure=new AssertionError("terminal observer");
        s.game.observeEventEmission(event -> {if(event instanceof AiChoiceEvent c && "ERROR".equals(c.data().get("status"))){throw observerFailure;}});
        Assert.assertSame(Assert.expectThrows(RuntimeException.class,() -> AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> {throw nativeFailure;})),nativeFailure);
        Assert.assertEquals(nativeFailure.getSuppressed(),new Throwable[]{observerFailure});close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void heuristicChildrenUsePlanningBasisAndTheMarkerIsRestoredAfterNativeReturn() {
        final Setup s=setup(true);final Card host=addCardToZone("Grizzly Bears",s.chooser,ZoneType.Battlefield);
        final var ability=forge.game.ability.AbilityFactory.getAbility("DB$ Draw | NumCards$ 1",host);ability.setActivatingPlayer(s.chooser);
        AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> s.ai.chooseNumber(ability,"up to",0,1));
        s.ai.chooseNumber(ability,"up to",0,1);
        final var legacy=s.choices.stream().filter(c -> Integer.valueOf(1).equals(c.data().get("choiceSchemaVersion")) && "STARTED".equals(c.data().get("status"))).toList();
        Assert.assertEquals(legacy.size(),2);
        Assert.assertEquals(((Map<?,?>)legacy.get(0).data().get("inputContext")).get("stateBasis"),"PLANNING_WORKING_STATE");
        Assert.assertEquals(((Map<?,?>)legacy.get(1).data().get("inputContext")).get("stateBasis"),"RULES_STATE");
        Assert.assertNull(legacy.get(0).data().get("parentChoiceId"),"No implicit V1 child association is invented");close(s);
    }

    @Test(groups={"UnitTest","fast"})
    public void interruptStopsOptionalReadsButKeepsTheNativeTerminalAndActualClose(){
        final Setup s=setup(true);final long[] work={0};
        try {
            AiCombatRecorder.observeDeclaration(s.ai,s.chooser,s.combat,s.request,s.request.origin(),() -> {
                work[0]=s.ai.inputContextState().remainingWork();Thread.currentThread().interrupt();return null;
            });
            Assert.assertEquals(s.choices.size(),2,"The already observed native callback still returned");
            final var terminal=s.choices.get(1).data();Assert.assertEquals(terminal.get("status"),"COMPLETED");
            Assert.assertEquals(((Map<?,?>)terminal.get("result")).get("reason"),"INTERRUPTED");
            Assert.assertEquals(s.ai.inputContextState().remainingWork(),work[0]);
            final var end=s.ai.captureCombatEvidence(new forge.game.event.CombatObservationContext.Close(s.request,
                    forge.game.event.CombatObservationContext.CloseOutcome.COMMITTED),null);
            Assert.assertNotNull(end);Assert.assertEquals(end.data().get("tag"),"ENGINE_CLOSE");
            Assert.assertNull(s.game.getEventObservationFailure());
        } finally {Thread.interrupted();close(s);}
    }

    @Test(groups={"UnitTest","fast"})
    public void evidenceReceiptsAreIndependentSaturatingAndDoNotBecomeCallbackTerminals() throws Exception {
        final AiObservationAccounting source=AiObservationAccounting.combatDiagnostics(),receipt=AiObservationAccounting.combatDiagnostics();
        source.evidenceAttempt();source.evidenceReturned();source.evidenceAttempt();receipt.collectorWriteEvidence();
        source.close();receipt.close();final var aggregate=AiObservationAccounting.combatDiagnostics();aggregate.merge(source.snapshot());aggregate.merge(receipt.snapshot());
        aggregate.reconcileReceipts();aggregate.close();final var snapshot=aggregate.snapshot();final var e=(Map<?,?>)snapshot.get("choiceEvidence");
        Assert.assertEquals(e.get("attempts"),2L);Assert.assertEquals(e.get("returned"),1L);Assert.assertEquals(e.get("collectorReceived"),1L);
        Assert.assertEquals(snapshot.get("collectorTerminals"),0L);Assert.assertEquals(snapshot.get("boundaries"),Map.of());
        final var overflow=AiObservationAccounting.combatDiagnostics();final var f=AiObservationAccounting.class.getDeclaredField("evidenceAttempts");f.setAccessible(true);f.setLong(overflow,Long.MAX_VALUE);
        overflow.evidenceAttempt();Assert.assertEquals(((Map<?,?>)overflow.snapshot().get("choiceEvidence")).get("attempts"),Long.MAX_VALUE);
        Assert.assertEquals(((Map<?,?>)overflow.snapshot().get("choiceEvidence")).get("overflowed"),true);
        overflow.close();final var frozen=overflow.snapshot();overflow.evidenceAttempt();overflow.evidenceReturned();overflow.collectorWriteEvidence();Assert.assertEquals(overflow.snapshot(),frozen);
        Assert.assertFalse(new AiObservationAccounting().snapshot().containsKey("choiceEvidence"));
    }
}
