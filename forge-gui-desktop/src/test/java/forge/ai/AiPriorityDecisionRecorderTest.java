package forge.ai;

import forge.game.Game;
import forge.game.event.GameEventSpellAbilityCast;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Actual existing tracker, Game delivery and native execution; new producer remains disconnected. */
public class AiPriorityDecisionRecorderTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiController brain,
                           AiActionTracker tracker, PriorityDecisionRequest request, SpellAbility first, SpellAbility second,
                           List<Map<String, Object>> parents, List<Map<String, Object>> executions,
                           AiPriorityObservationAccounting ledger, AiPriorityObservationAccounting.Scope scope) { }

    private Fixture fixture() { return fixture(false); }

    private Fixture fixture(boolean nativeError) { return fixture(nativeError, null); }

    private Fixture fixture(boolean nativeError, AiInputCaptureConfig config) {
        final Game game = initAndCreateGame(); final Player p = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); final var brain = owner.getAi();
        if (config != null) { owner.configureInputCapture(config); }
        addCardToZone("Mountain", p, ZoneType.Battlefield); addCardToZone("Mountain", p, ZoneType.Battlefield);
        final var first = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility();
        final var second = addCardToZone("Shock", p, ZoneType.Hand).getFirstSpellAbility();
        for (final var ability : List.of(first, second)) { ability.setActivatingPlayer(p); ability.getTargets().add(other); }
        game.AI_FLAT_MONTE_CARLO = false; game.setRecordAiDecisions(true);
        // Establish the existing real tracker via its unchanged legacy publisher.
        brain.publishDecision(new AiDecisionRecorder(game, p, game.nextAiDecisionSequence()), null, "COMPLETED", null);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, other); game.getPhaseHandler().setPriority(p);
        final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, other, PhaseType.MAIN1);
        final List<Map<String, Object>> parents = new ArrayList<>(), executions = new ArrayList<>();
        game.observeEventEmission(event -> {
            if (event instanceof AiDecisionEvent d && Integer.valueOf(2).equals(d.data().get("decisionSchemaVersion"))) { parents.add(d.data()); }
            if (event instanceof AiActionExecutionEvent action) { executions.add(action.data()); }
        });
        final var ledger = new AiPriorityObservationAccounting(); final var scope = ledger.enter(); scope.callbackStarted(); if (nativeError) { scope.callbackThrew(); } else { scope.callbackReturned(); }
        return new Fixture(game, p, other, owner, brain, brain.actionTracker(), request, first, second, parents, executions, ledger, scope);
    }

    private AiPriorityDecisionRecorder recorder(Fixture f, AiActionTracker tracker) {
        return new AiPriorityDecisionRecorder(f.game, f.p.getId(), f.game.nextAiDecisionSequence(),
                AiPriorityCapture.begin(f.owner, f.request, f.scope), tracker, f.scope);
    }
    private AiPriorityDecisionRecorder recorder(Fixture f) { return recorder(f, f.tracker); }
    private void close(Fixture f) { f.scope.exit(); f.ledger.close(); f.brain.retireRecordedActions(); f.game.closeEventObservations(); }
    private Map<?, ?> projection(Map<String, Object> parent, String key) { return (Map<?, ?>) parent.get(key); }

    @DataProvider public Object[][] outcomes() { return new Object[][] {{"NULL"}, {"EMPTY"}, {"ERROR"}, {"TIMEOUT"}, {"PREFIX"}}; }
    @Test(dataProvider = "outcomes", groups = {"UnitTest", "fast"})
    public void parentSeparatesActualReturnStatusCardinalityAndUnknownSourceDiagnostics(String outcome) {
        final Fixture f = fixture(outcome.equals("ERROR")); final var recorder = recorder(f);
        final List<SpellAbility> actual = outcome.equals("EMPTY") ? List.of() : outcome.equals("PREFIX") ? java.util.Arrays.asList((SpellAbility) null) : null;
        final var status = outcome.equals("ERROR") ? AiPriorityDecisionRecorder.Status.ERROR
                : outcome.equals("TIMEOUT") ? AiPriorityDecisionRecorder.Status.AI_TIMEOUT : AiPriorityDecisionRecorder.Status.COMPLETED;
        recorder.publish(actual, status); recorder.publish(List.of(f.first), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(parent.get("status"), status.name());
        Assert.assertEquals(parent.get("nativeReturn"), outcome.equals("ERROR") ? "NOT_RETURNED" : actual == null ? "NULL_LIST" : "NONNULL_LIST");
        Assert.assertEquals(parent.get("passCause"), actual != null || outcome.equals("ERROR") ? null : outcome.equals("TIMEOUT") ? "AI_TIMEOUT" : "UNKNOWN");
        Assert.assertFalse(parent.containsKey("inputContext")); Assert.assertFalse(parent.containsKey("observation"));
        Assert.assertEquals(projection(parent, "entry").get("coverage"), "COMPLETE");
        for (final String field : List.of("candidates", "stages", "workerProcedures")) {
            Assert.assertEquals(projection(parent, field).get("coverage"), "UNAVAILABLE");
            Assert.assertEquals(projection(parent, field).get("reason"), "UNSUPPORTED");
        }
        Assert.assertTrue(((List<?>) parent.get("selectedActions")).isEmpty());
        Assert.assertEquals(parent.get("actionLinkCoverage"), outcome.equals("ERROR") || outcome.equals("PREFIX") ? "UNAVAILABLE" : "COMPLETE");
        if (outcome.equals("PREFIX")) {
            Assert.assertEquals(projection(parent, "returnedActions").get("coverage"), "PREFIX");
            Assert.assertTrue(((List<?>) projection(parent, "returnedActions").get("value")).isEmpty());
        } else if (actual == null) { Assert.assertNull(parent.get("returnedActions")); }
        close(f);
        for (final String key : List.of("entered", "prepared", "finished", "callbackStarted", "publicationAttempts", "publicationReturned")) {
            Assert.assertEquals(f.ledger.snapshot().counts().get(key), 1L, key);
        }
        Assert.assertEquals(f.ledger.snapshot().counts().get("callbackThrew"), outcome.equals("ERROR") ? 1L : 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("callbackReturned"), outcome.equals("ERROR") ? 0L : 1L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void synchronousObserverExecutesSelectedSpellBeforeDeliveryReturnsWithUnknownTargetOrigin() {
        final Fixture f = fixture(); final var recorder = recorder(f); final AtomicReference<Map<String, Object>> provenance = new AtomicReference<>();
        f.game.observeEventEmission(event -> {
            if (event instanceof AiDecisionEvent d && Integer.valueOf(2).equals(d.data().get("decisionSchemaVersion"))) {
                Assert.assertTrue(f.owner.playChosenSpellAbility(f.first));
                Assert.assertEquals(f.executions.size(), 2, "The actual synchronous execution must already be linked");
                Assert.assertEquals(f.executions.get(0).get("decisionId"), d.data().get("decisionId"));
            }
            if (event instanceof GameEventSpellAbilityCast) { provenance.set(f.brain.getTargetChoiceProvenance(f.game.getStack().peekAbility())); }
        });
        final List<SpellAbility> actual = new ArrayList<>(List.of(f.first)); recorder.publish(actual, AiPriorityDecisionRecorder.Status.COMPLETED); actual.clear();
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(parent.get("actionLinkCoverage"), "COMPLETE"); Assert.assertEquals(((List<?>) parent.get("selectedActions")).size(), 1);
        Assert.assertEquals(f.executions.size(), 2); Assert.assertEquals(f.executions.get(1).get("status"), "SUCCEEDED");
        Assert.assertEquals(f.executions.get(1).get("decisionId"), parent.get("decisionId"));
        Assert.assertNotNull(provenance.get()); final var group = (Map<?, ?>) ((List<?>) provenance.get().get("abilities")).get(0);
        Assert.assertNull(((List<?>) group.get("targetChoices")).get(0));
        f.game.getStack().resolveStack(); Assert.assertEquals(f.other.getLife(), 17); close(f);
    }

    @DataProvider public Object[][] registrationFailures() { return new Object[][] {{"PREPARE"}, {"COMMIT"}, {"REFUSE"}, {"NO_TRACKER"}}; }
    @Test(dataProvider = "registrationFailures", groups = {"UnitTest", "fast"})
    public void failedRegistrationPublishesOnlyTheDetachedUnavailableLinkVariant(String cause) {
        final Fixture f = fixture(); final var source = org.mockito.Mockito.spy(f.tracker);
        final RuntimeException failure = new IllegalStateException("optional action registration");
        if (cause.equals("PREPARE")) { org.mockito.Mockito.doThrow(failure).when(source).prepareSelected(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(AiPreparedActions.class)); }
        if (cause.equals("COMMIT")) { org.mockito.Mockito.doThrow(failure).when(source).commitSelected(org.mockito.ArgumentMatchers.any()); }
        if (cause.equals("REFUSE")) { org.mockito.Mockito.doReturn(null).when(source).commitSelected(org.mockito.ArgumentMatchers.any()); }
        recorder(f, cause.equals("NO_TRACKER") ? null : source).publish(List.of(f.first, f.second), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(parent.get("nativeReturn"), "NONNULL_LIST"); Assert.assertEquals(parent.get("status"), "COMPLETED");
        Assert.assertEquals(projection(parent, "returnedActions").get("coverage"), "COMPLETE");
        Assert.assertEquals(((List<?>) projection(parent, "returnedActions").get("value")).size(), 2);
        Assert.assertEquals(parent.get("actionLinkCoverage"), "UNAVAILABLE"); Assert.assertTrue(((List<?>) parent.get("selectedActions")).isEmpty());
        Assert.assertNull(f.tracker.begin(f.first)); Assert.assertNull(f.tracker.begin(f.second));
        if (cause.equals("PREPARE") || cause.equals("COMMIT")) { Assert.assertSame(f.game.getEventObservationFailure(), failure); }
        close(f); Assert.assertEquals(f.ledger.snapshot().counts().get("omittedFailure"), 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("prepared"), 1L);
    }

    @DataProvider public Object[][] emissionErrors() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "emissionErrors", groups = {"UnitTest", "fast"})
    public void fatalEmissionPreservesTheErrorAndStartedOwnershipButRemovesUnstartedAliases(boolean startFirst) throws Exception {
        final Fixture f = fixture(); final var recorder = recorder(f); final Error failure = new AssertionError("fatal observer");
        final AtomicReference<AiActionTracker.Attempt> attempt = new AtomicReference<>();
        f.game.observeEventEmission(event -> {
            if (event instanceof AiDecisionEvent d && Integer.valueOf(2).equals(d.data().get("decisionSchemaVersion"))) {
                if (startFirst) { attempt.set(f.tracker.begin(f.first)); }
                throw failure;
            }
        });
        Assert.assertSame(Assert.expectThrows(Error.class, () -> recorder.publish(List.of(f.first, f.second), AiPriorityDecisionRecorder.Status.COMPLETED)), failure);
        Assert.assertEquals(f.parents.size(), 1); Assert.assertNull(f.tracker.begin(f.second));
        for (final String key : List.of("game", "tracker")) {
            final var field = AiPriorityDecisionRecorder.class.getDeclaredField(key); field.setAccessible(true); Assert.assertNull(field.get(recorder));
        }
        if (startFirst) { Assert.assertNotNull(attempt.get()); Assert.assertNotNull(f.brain.getActionReference(f.first)); f.tracker.finish(attempt.get(), "FAILED", "TEST_FINISHED"); }
        else { Assert.assertNull(f.tracker.begin(f.first)); }
        close(f); Assert.assertEquals(f.ledger.snapshot().counts().get("publicationAttempts"), 1L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("publicationReturned"), 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("observationFailures"), 1L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("callbackThrew"), 0L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void staleGenerationDropsPublicationBeforeAnyReturnedAbilityGetter() {
        final Fixture f = fixture(); final var recorder = recorder(f); final var spy = org.mockito.Mockito.spy(f.first);
        f.tracker.abandonPending("NEXT_SELECTION"); recorder.publish(List.of(spy), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertTrue(f.parents.isEmpty()); org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertNull(f.tracker.begin(f.first));
        close(f); Assert.assertEquals(f.ledger.snapshot().counts().get("prepared"), 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("omittedClosed"), 1L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void reentrantAndOtherThreadPublicationCannotRetireOrRepublishTheCurrentParent() throws Exception {
        final Fixture f = fixture(); final var recorder = recorder(f); final var spy = org.mockito.Mockito.spy(f.first);
        final var executor = Executors.newSingleThreadExecutor();
        try { executor.submit(() -> recorder.publish(List.of(spy), AiPriorityDecisionRecorder.Status.COMPLETED)).get(5, TimeUnit.SECONDS); }
        finally { executor.shutdownNow(); }
        Assert.assertTrue(f.parents.isEmpty()); org.mockito.Mockito.verifyNoInteractions(spy);
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent d && Integer.valueOf(2).equals(d.data().get("decisionSchemaVersion"))) { recorder.publish(null, AiPriorityDecisionRecorder.Status.ERROR); } });
        recorder.publish(List.of(f.first), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(f.parents.size(), 1); Assert.assertNotNull(f.tracker.begin(f.first)); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void subscriberRuntimeFailureStaysVisibleWithoutReclassifyingNativeReturnOrClaimingAReceipt() {
        final Fixture f = fixture(); final var recorder = recorder(f); final var failure = new IllegalStateException("subscriber");
        f.game.observeEventEmission(event -> {
            if (event instanceof AiDecisionEvent d && Integer.valueOf(2).equals(d.data().get("decisionSchemaVersion"))) { throw failure; }
        });
        recorder.publish(List.of(f.first), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(f.parents.size(), 1); Assert.assertSame(f.game.getEventObservationFailure(), failure);
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertNotNull(f.tracker.begin(f.first));
        close(f); Assert.assertEquals(f.ledger.snapshot().counts().get("publicationReturned"), 1L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("collectorReceived"), 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("callbackThrew"), 0L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void closureDuringAGetterPreventsLateParentOrAliasCommitAndLeavesNativeListIntact() {
        final Fixture f = fixture(); final var recorder = recorder(f); final var spy = org.mockito.Mockito.spy(f.first);
        org.mockito.Mockito.doAnswer(call -> { f.game.setRecordAiDecisions(false); return f.first.getHostCard(); }).when(spy).getHostCard();
        final List<SpellAbility> actual = new ArrayList<>(List.of(spy, f.second));
        recorder.publish(actual, AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertEquals(actual, List.of(spy, f.second));
        Assert.assertNull(f.tracker.begin(f.first)); Assert.assertNull(f.game.getEventObservationFailure());
        close(f); Assert.assertEquals(f.ledger.snapshot().counts().get("prepared"), 0L);
        Assert.assertEquals(f.ledger.snapshot().counts().get("omittedClosed"), 1L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sampledParentPublishesOnlyFixedNativeFactsWithoutReturnedTraversalOrRegistration() {
        final Fixture f = fixture(false, AiInputCaptureConfig.hashFour(7)); AiPriorityCapture sample = null;
        for (int i = 0; i < 16; i++) {
            final var capture = AiPriorityCapture.begin(f.owner, f.request, f.scope);
            if (capture.admission().get("status").equals("SAMPLED_OUT")) { sample = capture; break; }
            capture.retire();
        }
        Assert.assertNotNull(sample); final var spy = org.mockito.Mockito.spy(f.first);
        final var recorder = new AiPriorityDecisionRecorder(f.game, f.p.getId(), f.game.nextAiDecisionSequence(), sample, f.tracker, f.scope);
        final long before = f.owner.inputContextState().remainingWork();
        recorder.publish(List.of(spy), AiPriorityDecisionRecorder.Status.COMPLETED);
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(parent.get("status"), "COMPLETED"); Assert.assertEquals(parent.get("nativeReturn"), "NONNULL_LIST");
        Assert.assertEquals(parent.get("actionLinkCoverage"), "UNAVAILABLE");
        for (final String key : List.of("entry", "returnedActions", "candidates", "stages", "workerProcedures")) {
            Assert.assertEquals(projection(parent, key).get("reason"), "ADMISSION_SAMPLED");
        }
        org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before);
        Assert.assertNull(f.tracker.begin(f.first)); close(f);
    }
}
