package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCopyService;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.player.Player;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Exercises real combat traversal and original-controller shared capture state, without a fake policy. */
public class AiCombatCaptureTest extends AITest {
    private record Setup(Game game, Player chooser, Player defender, PlayerControllerAi ai,
                         Combat combat, CombatDeclarationRequest request) { }

    private Setup setup() {
        final Game game = initAndCreateGame();
        final Player chooser = game.getPlayers().get(1), defender = game.getPlayers().get(0);
        final var ai = (PlayerControllerAi) chooser.getController();
        final Combat combat = new Combat(chooser);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, chooser);
        game.getPhaseHandler().setCombat(combat);
        return new Setup(game, chooser, defender, ai, combat,
                new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION, chooser, chooser, combat));
    }
    private AiCombatCapture begin(Setup s) {
        return AiCombatCapture.beginDeclaration(s.ai, s.chooser, s.combat, s.request);
    }
    private Object field(Object object, String name) throws Exception {
        final var f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    private List<?> edges(Map<?, ?> projection) { return (List<?>) projection.get("value"); }

    @Test(groups={"UnitTest", "fast"})
    public void nativeVisitorsPreserveActualRelationsBandOrderAndEarlyStopWithoutMutation() {
        final Setup s = setup();
        final Card a = addCardToZone("Grizzly Bears", s.chooser, ZoneType.Battlefield);
        final Card b = addCardToZone("Llanowar Elves", s.chooser, ZoneType.Battlefield);
        final Card c = addCardToZone("Runeclaw Bear", s.defender, ZoneType.Battlefield);
        s.combat.addAttacker(a, s.defender);
        s.combat.addAttacker(b, s.defender, s.combat.getBandOfAttacker(a));
        s.combat.addBlocker(a, c);
        final List<List<Object>> attacks = new ArrayList<>(), blocks = new ArrayList<>();
        Assert.assertTrue(s.combat.visitAttackAssignments(() -> true, (x,y) -> attacks.add(List.of(x,y))));
        Assert.assertEquals(attacks, List.of(List.of(a,s.defender),List.of(b,s.defender)));
        Assert.assertTrue(s.combat.visitBlockAssignments(() -> true, (x,y) -> blocks.add(List.of(x,y))));
        Assert.assertEquals(blocks, List.of(List.of(c,a),List.of(c,b)), "A band relation must expand to its actual edges");
        final AtomicInteger permission = new AtomicInteger(), visits = new AtomicInteger();
        Assert.assertFalse(s.combat.visitAttackAssignments(() -> permission.incrementAndGet() <= 10, (x,y) -> { visits.incrementAndGet(); return true; }));
        Assert.assertEquals(permission.get(), 11); Assert.assertEquals(visits.get(), 1);
        Assert.assertFalse(s.combat.visitBlockAssignments(() -> false, (x,y) -> { throw new AssertionError("Read past work fence"); }));
        Assert.assertEquals(s.combat.getAttackers().size(), 2); Assert.assertEquals(s.combat.getBlockers(a).size(), 1);
        final RuntimeException failure = new IllegalStateException("visitor");
        Assert.assertSame(Assert.expectThrows(RuntimeException.class, () -> s.combat.visitAttackAssignments(() -> true, (x,y) -> { throw failure; })), failure);
        s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void declarationSnapshotsFreezeEntryAndAssignmentWithoutAbilityOrStateFabrication() {
        final Setup s = setup(); s.game.setRecordAiDecisions(true);
        final AiCombatCapture capture = begin(s);
        Assert.assertNotNull(capture); Assert.assertEquals(capture.admission().get("ordinal"), 1L);
        final var entry = capture.entry(); final var before = capture.declarationRequest();
        final Card attacker = addCardToZone("Grizzly Bears", s.chooser, ZoneType.Battlefield);
        s.combat.addAttacker(attacker, s.defender);
        final var after = capture.declarationResult();
        Assert.assertEquals(((Map<?, ?>) entry.get("value")).get("phase"), "COMBAT_DECLARE_ATTACKERS");
        Assert.assertEquals(((Map<?, ?>) before.get("value")).keySet(), java.util.Set.of("assignment"));
        Assert.assertTrue(edges((Map<?, ?>) ((Map<?, ?>) before.get("value")).get("assignment")).isEmpty());
        final Map<?, ?> assignment = (Map<?, ?>) ((Map<?, ?>) after.get("value")).get("assignment");
        Assert.assertEquals(edges(assignment), List.of(Map.of("attacker", Map.of("type","CARD","id",attacker.getId()),
                "defender",Map.of("type","PLAYER","id",s.defender.getId()))));
        s.combat.removeFromCombat(attacker);
        Assert.assertEquals(edges(assignment).size(), 1, "Frozen result must not follow later native mutation");
        Assert.expectThrows(UnsupportedOperationException.class, () -> edges(assignment).clear());
        capture.retire(); s.game.closeEventObservations();
    }

    @DataProvider public Object[][] bypasses() {
        return new Object[][] {{"OFF"},{"COPY"},{"CLOSED"},{"INTERRUPTED"},{"MISMATCH"},{"PHASE"},{"TEAM"},{"VARIANT"},{"DELEGATED"},{"REPLACEMENT"}};
    }
    @Test(dataProvider="bypasses", groups={"UnitTest", "fast"})
    public void unsupportedIngressAllocatesNoStateAndConsumesNoAdmission(String cause) throws Exception {
        final Setup s = setup();
        if (!cause.equals("OFF")) { s.game.setRecordAiDecisions(true); }
        if (cause.equals("COPY")) { s.game.markAsSimulationCopy(); }
        if (cause.equals("CLOSED")) { s.game.closeEventObservations(); }
        if (cause.equals("INTERRUPTED")) { Thread.currentThread().interrupt(); }
        if (cause.equals("PHASE")) { s.game.getPhaseHandler().devModeSet(PhaseType.MAIN1, s.chooser); }
        if (cause.equals("VARIANT")) { s.game.getRules().addAppliedVariant(forge.game.GameType.Planechase); }
        if (cause.equals("TEAM")) { s.defender.setTeam(s.chooser.getTeam()); }
        if (cause.equals("REPLACEMENT")) { s.chooser.dangerouslySetController(new PlayerControllerAi(s.game,s.chooser,s.chooser.getLobbyPlayer())); }
        final CombatDeclarationRequest request = cause.equals("MISMATCH")
                ? new CombatDeclarationRequest(s.request.origin(),s.chooser,s.chooser,new Combat(s.chooser))
                : cause.equals("DELEGATED") ? new CombatDeclarationRequest(s.request.origin(),s.chooser,s.defender,s.combat) : s.request;
        try {
            Assert.assertNull(AiCombatCapture.beginDeclaration(s.ai, s.chooser, s.combat, request));
            Assert.assertNull(field(s.ai, "inputContextState"));
        } finally { Thread.interrupted(); s.game.closeEventObservations(); }
    }

    @Test(groups={"UnitTest", "fast"})
    public void oneSharedTicketAndBothWorkAllowancesApplyWithoutRefundOrReset() {
        final Setup s = setup(); s.game.setRecordAiDecisions(true);
        final var state = s.ai.inputContextState(); final long initial = state.remainingWork();
        final AiCombatCapture first = begin(s);
        while (first.remainingWork() > 0) { first.entry(); }
        Assert.assertEquals(first.entry().get("reason"), "QUESTION_LIMIT");
        Assert.assertEquals(state.remainingWork(), initial - AiCombatCapture.MAX_WORK);
        Assert.assertEquals(state.nextAdmission().get("ordinal"), 2L, "Legacy and combat must share the exact counter");
        first.retire();
        final AiCombatCapture next = begin(s);
        Assert.assertEquals(next.admission().get("ordinal"), 3L);
        Assert.assertEquals(next.remainingWork(), AiCombatCapture.MAX_WORK);
        while (state.acquireWork()) { /* exhaust only the original fixed share */ }
        Assert.assertEquals(next.entry().get("reason"), "BUDGET_EXHAUSTED");
        Assert.assertEquals(next.remainingWork(), AiCombatCapture.MAX_WORK);
        Assert.assertEquals(state.remainingWork(), 0L);
        next.retire(); s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void sampledAndOverflowedQuestionsReadNoOptionalGraphsAndUseNoWork() throws Exception {
        final Setup s = setup(); s.ai.configureInputCapture(AiInputCaptureConfig.hashFour(7)); s.game.setRecordAiDecisions(true);
        final var state = s.ai.inputContextState(); final long initial = state.remainingWork();
        AiCombatCapture sample = null;
        for (int i = 0; i < 16; i++) {
            final var next = begin(s);
            if (next.admission().get("status").equals("SAMPLED_OUT")) { sample = next; break; }
            next.retire();
        }
        Assert.assertNotNull(sample);
        Assert.assertEquals(sample.entry().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(sample.declarationRequest().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(sample.declarationResult().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(state.remainingWork(), initial); Assert.assertEquals(sample.remainingWork(), AiCombatCapture.MAX_WORK);
        sample.retire();
        ((AtomicLong) field(field(state,"admission"),"ordinal")).set(Long.MAX_VALUE);
        final var overflow = begin(s);
        Assert.assertEquals(overflow.admission().get("status"), "COUNTER_OVERFLOW");
        Assert.assertNull(overflow.admission().get("ordinal"));
        Assert.assertEquals(overflow.declarationRequest().get("reason"), "COUNTER_OVERFLOW");
        Assert.assertEquals(state.remainingWork(), initial);
        overflow.retire(); s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void largeCombatStopsAtQuestionLimitWithHonestCompleteItemPrefix() {
        final Setup s = setup();
        for (int i = 0; i < 60; i++) { s.combat.addAttacker(addCardToZone("Grizzly Bears",s.chooser,ZoneType.Battlefield),s.defender); }
        s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var projection = capture.assignment();
        Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "QUESTION_LIMIT");
        Assert.assertFalse(edges(projection).isEmpty()); Assert.assertTrue(edges(projection).size() < 60);
        for (Object edge : edges(projection)) { Assert.assertEquals(((Map<?, ?>) edge).keySet(), java.util.Set.of("attacker","defender")); }
        Assert.assertEquals(capture.remainingWork(), 0); Assert.assertEquals(s.combat.getAttackers().size(), 60);
        capture.retire(); s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void lkiBindingDoesNotBecomeAFabricatedCurrentCardReference() {
        final Setup s = setup();
        final Card live = addCardToZone("Grizzly Bears",s.chooser,ZoneType.Battlefield);
        s.combat.addAttacker(CardCopyService.getLKICopy(live),s.defender);
        s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var projection = capture.assignment();
        Assert.assertEquals(projection.get("coverage"), "PREFIX"); Assert.assertEquals(projection.get("reason"), "UNBOUND_REFERENCE");
        Assert.assertTrue(edges(projection).isEmpty());
        capture.retire(); s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void blockCaptureUsesActualDefendingSubjectAndIndependentAttackingTurn() {
        final Setup s = setup();
        final Card attacker = addCardToZone("Grizzly Bears",s.chooser,ZoneType.Battlefield);
        final Card blocker = addCardToZone("Runeclaw Bear",s.defender,ZoneType.Battlefield);
        s.combat.addAttacker(attacker,s.defender); s.combat.addBlocker(attacker,blocker);
        s.game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_BLOCKERS,s.chooser,false);
        final var request = new CombatDeclarationRequest(CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION,s.defender,s.defender,s.combat);
        s.game.setRecordAiDecisions(true);
        final var capture = AiCombatCapture.beginDeclaration((PlayerControllerAi) s.defender.getController(),s.defender,s.combat,request);
        Assert.assertNotNull(capture);
        Assert.assertEquals(((Map<?, ?>) capture.entry().get("value")).get("turnPlayerId"),s.chooser.getId());
        Assert.assertEquals(edges(capture.assignment()),List.of(Map.of("blocker",Map.of("type","CARD","id",blocker.getId()),
                "attacker",Map.of("type","CARD","id",attacker.getId()))));
        capture.retire(); s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void activeGetterFailureIsVisibleAndLateInterruptDoesNotSpendWork() {
        final Setup s = setup();
        final var failing = new java.util.concurrent.atomic.AtomicBoolean();
        final RuntimeException failure = new IllegalStateException("observed getter");
        final Card attacker = new Card(900000L,s.game) {
            @Override public Game getGame() { if (failing.get()) { throw failure; } return super.getGame(); }
        };
        attacker.setOwner(s.chooser); attacker.setController(s.chooser,0);
        s.combat.addAttacker(attacker,s.defender); s.game.setRecordAiDecisions(true);
        final var capture = begin(s); failing.set(true);
        Assert.assertEquals(capture.assignment().get("reason"),"CAPTURE_FAILED");
        Assert.assertSame(s.game.getEventObservationFailure(),failure);
        final long remaining = s.ai.inputContextState().remainingWork();
        Thread.currentThread().interrupt();
        try {
            Assert.assertEquals(capture.entry().get("reason"),"INTERRUPTED");
            Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        } finally { Thread.interrupted(); failing.set(false); capture.retire(); s.game.closeEventObservations(); }
    }

    @Test(groups={"UnitTest", "fast"}, timeOut=10000)
    public void retirementDuringAnAdmittedGetterDiscardsItsResultAndReleasesReferences() throws Exception {
        final Setup s = setup();
        final var entered = new java.util.concurrent.CountDownLatch(1);
        final var release = new java.util.concurrent.CountDownLatch(1);
        final var blocking = new java.util.concurrent.atomic.AtomicBoolean();
        final Card attacker = new Card(900001L,s.game) {
            @Override public Game getGame() {
                if (blocking.get()) {
                    entered.countDown();
                    try { if (!release.await(5,java.util.concurrent.TimeUnit.SECONDS)) { throw new IllegalStateException("test release missing"); } }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                }
                return super.getGame();
            }
        };
        attacker.setOwner(s.chooser); attacker.setController(s.chooser,0); s.combat.addAttacker(attacker,s.defender);
        s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var state = s.ai.inputContextState(); blocking.set(true);
        final var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(capture::assignment);
            Assert.assertTrue(entered.await(5,java.util.concurrent.TimeUnit.SECONDS));
            capture.retire(); final long remaining = state.remainingWork(); release.countDown();
            Assert.assertEquals(result.get(5,java.util.concurrent.TimeUnit.SECONDS).get("reason"),"CLOSED");
            Assert.assertEquals(state.remainingWork(),remaining); Assert.assertNull(s.game.getEventObservationFailure());
            for (String name : List.of("owner","game","request","state")) { Assert.assertNull(field(capture,name)); }
        } finally { release.countDown(); blocking.set(false); executor.shutdownNow(); s.game.closeEventObservations(); }
    }

    @Test(groups={"UnitTest", "fast"})
    public void requestIdentityNativeFinishAndRetirementHaveSeparateLifetimes() throws Exception {
        final Setup s = setup(); s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var equalRequest = new CombatDeclarationRequest(s.request.origin(),s.chooser,s.chooser,s.combat);
        Assert.assertEquals(equalRequest,s.request); Assert.assertFalse(capture.matches(equalRequest)); Assert.assertTrue(capture.matches(s.request));
        capture.finishNative(); Assert.assertTrue(capture.nativeFinished()); Assert.assertTrue(capture.matches(s.request));
        final long remaining = s.ai.inputContextState().remainingWork();
        capture.retire(); capture.retire();
        Assert.assertFalse(capture.matches(s.request)); Assert.assertEquals(capture.entry().get("reason"), "CLOSED");
        for (String name : List.of("owner","game","request","state")) { Assert.assertNull(field(capture,name)); }
        Assert.assertEquals(s.ai.inputContextState().remainingWork(),remaining);
        s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest", "fast"})
    public void recordingClosureAndControllerReplacementPreventFurtherOptionalWork() {
        final Setup s = setup(); s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var state = s.ai.inputContextState(); final long remaining = state.remainingWork();
        s.chooser.dangerouslySetController(new PlayerControllerAi(s.game,s.chooser,s.chooser.getLobbyPlayer()));
        Assert.assertEquals(capture.declarationRequest().get("reason"), "CLOSED");
        Assert.assertEquals(state.remainingWork(),remaining);
        s.game.closeEventObservations(); Assert.assertFalse(capture.open()); capture.retire();
    }

    private void revoke(Setup s, String kind) {
        switch (kind) {
            case "RECORDING" -> { s.game.setRecordAiDecisions(false); s.game.setRecordAiDecisions(true); }
            case "CONTROLLER" -> {
                s.chooser.dangerouslySetController(new PlayerControllerAi(s.game, s.chooser, s.chooser.getLobbyPlayer()));
                s.chooser.dangerouslySetController(s.ai);
            }
            case "DELEGATION" -> {
                s.chooser.addController(41L, s.defender, s.defender.getController(), false);
                s.chooser.removeController(41L, false);
            }
            case "COPY" -> s.game.markAsSimulationCopy();
            default -> throw new AssertionError(kind);
        }
    }

    @DataProvider public Object[][] revocations() {
        return new Object[][] {{"RECORDING"}, {"CONTROLLER"}, {"DELEGATION"}, {"COPY"}};
    }
    @Test(dataProvider = "revocations", groups = {"UnitTest", "fast"})
    public void oldCaptureCannotReviveAfterAuthorityRestorationOrCopyAndFreshQuestionUsesOriginalShare(String kind) {
        final Setup s = setup(); s.game.setRecordAiDecisions(true);
        final var capture = begin(s); final var state = s.ai.inputContextState();
        final long remaining = state.remainingWork();
        revoke(s, kind);
        Assert.assertFalse(capture.open(), "Old capture revived after " + kind);
        Assert.assertEquals(capture.entry().get("reason"), "CLOSED");
        Assert.assertEquals(state.remainingWork(), remaining);
        Assert.assertNull(s.game.getEventObservationFailure());
        final var fresh = begin(s);
        if (kind.equals("COPY")) { Assert.assertNull(fresh); }
        else {
            Assert.assertNotNull(fresh); Assert.assertTrue(fresh.open());
            Assert.assertSame(s.ai.inputContextState(), state);
            Assert.assertEquals(fresh.admission().get("ordinal"), 2L);
            Assert.assertEquals(state.remainingWork(), remaining, "New question reset/consumed optional share before a read");
            Assert.assertEquals(fresh.entry().get("coverage"), "COMPLETE");
            fresh.retire();
        }
        capture.retire(); s.game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualNoopRecordingAndControlChangesKeepCurrentPermission() {
        final Setup s = setup(); s.game.setRecordAiDecisions(true); final var capture = begin(s);
        s.game.setRecordAiDecisions(true); s.chooser.dangerouslySetController(s.ai);
        s.chooser.removeController(404L, false);
        Assert.assertTrue(capture.open());
        Assert.assertEquals(capture.entry().get("coverage"), "COMPLETE");
        capture.retire(); s.game.closeEventObservations();
    }

    @DataProvider public Object[][] blockedRevocations() {
        return new Object[][] {{"RECORDING", false}, {"RECORDING", true}, {"CONTROLLER", false}, {"CONTROLLER", true}};
    }
    @Test(dataProvider = "blockedRevocations", groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void authorityRevocationDuringAdmittedGetterCannotRestoreLateDataWorkOrHealth(String kind, boolean fail) throws Exception {
        final Setup s = setup();
        final var entered = new java.util.concurrent.CountDownLatch(1);
        final var release = new java.util.concurrent.CountDownLatch(1);
        final var blocking = new java.util.concurrent.atomic.AtomicBoolean();
        final var failure = new IllegalStateException("late optional getter");
        final Card card = new Card(900002L, s.game) {
            @Override public Game getGame() {
                if (blocking.get()) {
                    entered.countDown();
                    try { if (!release.await(5, java.util.concurrent.TimeUnit.SECONDS)) { throw new AssertionError("test release missing"); } }
                    catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IllegalStateException(error); }
                    if (fail) { throw failure; }
                }
                return super.getGame();
            }
        };
        card.setOwner(s.chooser); card.setController(s.chooser, 0);
        s.game.setRecordAiDecisions(true); final var capture = begin(s);
        final var state = s.ai.inputContextState(); blocking.set(true);
        final var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> capture.entity(card));
            Assert.assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
            revoke(s, kind); final long remaining = state.remainingWork(); release.countDown();
            Assert.assertEquals(result.get(5, java.util.concurrent.TimeUnit.SECONDS).get("reason"), "CLOSED");
            Assert.assertEquals(state.remainingWork(), remaining, "Optional work continued after revoked permission");
            Assert.assertNull(s.game.getEventObservationFailure(), "Late optional failure crossed the original cutoff");
        } finally { release.countDown(); blocking.set(false); executor.shutdownNow(); capture.retire(); s.game.closeEventObservations(); }
    }
}
