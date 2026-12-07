package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Real native AI entry/session, collaborator faults at actual call sites, default activation still off. */
public class AiPriorityNativeRecordingTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservationAccounting ledger, List<Map<String, Object>> parents) { }

    private Fixture fixture(boolean configured) {
        final Game game = initAndCreateGame(); final Player p = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); final var brain = owner.getAi();
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, p); brain.setFlatMonteCarloOverride(true);
        for (final Player player : game.getPlayers()) { fillLibrary(player, 20); }
        final var ledger = configured ? owner.configurePriorityCapture() : null;
        final List<Map<String, Object>> parents = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        return new Fixture(game, p, other, owner, brain, ledger, parents);
    }
    private PriorityDecisionRequest request(Fixture f) {
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, f.game.getPhaseHandler(),
                f.p, f.game.getPhaseHandler().getPlayerTurn(), f.game.getPhaseHandler().getPhase());
    }
    private void set(Object object, String field, Object value) throws Exception {
        final var declared = object.getClass().getDeclaredField(field); declared.setAccessible(true); declared.set(object, value);
    }
    private Object get(Object object, String field) throws Exception {
        final var declared = object.getClass().getDeclaredField(field); declared.setAccessible(true); return declared.get(object);
    }
    private AITimeoutTracker.Expired expired() {
        final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        try { return Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); }
        finally { AITimeoutTracker.disarm(token); }
    }
    private long count(Fixture f, String key) { return (Long) f.ledger.snapshot().counts().get(key); }
    private void close(Fixture f) {
        f.game.setRecordAiDecisions(false); f.game.closeEventObservations(); f.brain.retireRecordedActions();
        Assert.assertEquals(AITimeoutTracker.remainingNanos(), Long.MAX_VALUE, "Original native timer must be disarmed");
    }

    @Test(groups = {"UnitTest", "fast"})
    public void setupIsExplicitIdempotentAndAllocatesNoInputStateBeforeTheActualQuestion() throws Exception {
        final Fixture f = fixture(true); Assert.assertSame(f.owner.configurePriorityCapture(), f.ledger);
        Assert.assertNull(get(f.owner, "inputContextState")); Assert.assertEquals(count(f, "entered"), 0);
        final List<Long> terminalDeadlines = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { terminalDeadlines.add(AITimeoutTracker.remainingNanos()); } });
        f.game.setRecordAiDecisions(true);
        Assert.expectThrows(IllegalStateException.class, f.owner::configurePriorityCapture);
        Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(terminalDeadlines.size(), 1); Assert.assertNotEquals(terminalDeadlines.get(0).longValue(), Long.MAX_VALUE);
        Assert.assertEquals(parent.get("decisionSchemaVersion"), 2); Assert.assertEquals(parent.get("nativeReturn"), "NULL_LIST");
        Assert.assertEquals(parent.get("status"), "COMPLETED"); Assert.assertEquals(parent.get("passCause"), "WAIT_FOR_MAIN");
        Assert.assertEquals(((Map<?, ?>) parent.get("workerProcedures")).get("coverage"), "COMPLETE");
        Assert.assertEquals(((Map<?, ?>) parent.get("workerProcedures")).get("value"), List.of(), "The actual reached wait ran no worker");
        Assert.assertEquals(count(f, "callbackReturned"), 1); Assert.assertEquals(count(f, "callbackThrew"), 0);
        Assert.assertEquals(count(f, "prepared"), 1); Assert.assertEquals(count(f, "finished"), 1);
        Assert.assertNull(get(get(f.brain, "priorityObservation"), "active")); close(f);
    }

    @DataProvider public Object[][] inert() { return new Object[][] {{"UNCONFIGURED"}, {"OFF"}, {"COPY"}, {"PLAIN"}, {"NO_ORIGIN"}}; }
    @Test(dataProvider = "inert", groups = {"UnitTest", "fast"})
    public void unconfiguredOffCopiedAndUntypedCallsKeepTheOriginalWaitWithoutNewCapture(String cause) throws Exception {
        final Fixture f = fixture(!cause.equals("UNCONFIGURED"));
        if (!cause.equals("OFF")) { f.game.setRecordAiDecisions(true); }
        if (cause.equals("COPY")) { f.game.markAsSimulationCopy(); }
        final var received = cause.equals("NO_ORIGIN") ? new PriorityDecisionRequest(null, f.game, f.game.getPhaseHandler(), f.p, f.p, PhaseType.UPKEEP) : request(f);
        Assert.assertNull(cause.equals("PLAIN") ? f.owner.chooseSpellAbilityToPlay() : f.owner.chooseSpellAbilityToPlayWithContext(received));
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertNull(get(f.owner, "inputContextState"));
        if (f.ledger != null) { Assert.assertEquals(count(f, "entered"), 0); } close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void configuredOwnMainEmptyStackKeepsItsOriginalV1LandParentAndNeverEntersTheRootLedger() {
        final Fixture f = fixture(true); f.brain.setFlatMonteCarloOverride(false);
        f.game.getPhaseHandler().devModeSet(PhaseType.MAIN1, f.p);
        final var land = addCardToZone("Island", f.p, ZoneType.Hand); f.game.setRecordAiDecisions(true);
        final var selected = f.owner.chooseSpellAbilityToPlayWithContext(request(f));
        Assert.assertNotNull(selected); Assert.assertSame(selected.get(0).getHostCard(), land);
        Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(f.parents.get(0).get("decisionSchemaVersion"), 1);
        Assert.assertEquals(count(f, "entered"), 0); close(f);
    }

    @DataProvider public Object[][] unsupported() { return new Object[][] {{"FULL"}, {"HYBRID"}, {"BAD_REQUEST"}, {"TEAM"}}; }
    @Test(dataProvider = "unsupported", groups = {"UnitTest", "fast"})
    public void eligibleUnsupportedAuthorityStillRunsTheNativeWaitAndAccountsItsOmission(String cause) throws Exception {
        final Fixture f = fixture(true);
        if (cause.equals("FULL")) { f.brain.setUseSimulation(AIOption.USE_FULL_SIMULATION); }
        if (cause.equals("HYBRID")) { f.brain.setUseSimulation(AIOption.USE_HYBRID_SIMULATION); }
        if (cause.equals("TEAM")) { f.other.setTeam(f.p.getTeam()); }
        final var received = cause.equals("BAD_REQUEST") ? new PriorityDecisionRequest(request(f).origin(), f.game, null, f.other, null, null) : request(f);
        f.game.setRecordAiDecisions(true); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(received));
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertNull(get(f.owner, "inputContextState"));
        Assert.assertEquals(count(f, "entered"), 1); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
        Assert.assertEquals(count(f, "omittedClosed"), 0); Assert.assertEquals(count(f, "callbackReturned"), 1);
        Assert.assertEquals(count(f, "finished"), 1); close(f);
    }

    @DataProvider public Object[][] nativeFailures() { return new Object[][] {{"RUNTIME"}, {"ERROR"}, {"EXPIRED"}}; }
    @Test(dataProvider = "nativeFailures", groups = {"UnitTest", "fast"})
    public void originalNativeFailureIdentityAndOuterExpiryHaveDifferentOutcomes(String cause) throws Exception {
        final Fixture f = fixture(true); final var memory = org.mockito.Mockito.spy(f.brain.getCardMemory()); set(f.brain, "memory", memory);
        final Throwable failure = cause.equals("ERROR") ? new AssertionError("native policy") : cause.equals("EXPIRED") ? expired() : new IllegalStateException("native policy");
        org.mockito.Mockito.doThrow(failure).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        final List<Long> terminalDeadlines = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { terminalDeadlines.add(AITimeoutTracker.remainingNanos()); } });
        f.game.setRecordAiDecisions(true);
        if (cause.equals("EXPIRED")) { Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f))); }
        else { Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> f.owner.chooseSpellAbilityToPlayWithContext(request(f))), failure); }
        org.mockito.Mockito.verify(memory, org.mockito.Mockito.times(1)).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(terminalDeadlines.size(), 1);
        Assert.assertNotEquals(terminalDeadlines.get(0).longValue(), Long.MAX_VALUE, "Native terminal publication must precede original timer cleanup");
        Assert.assertEquals(parent.get("status"), cause.equals("EXPIRED") ? "AI_TIMEOUT" : "ERROR");
        Assert.assertEquals(parent.get("nativeReturn"), cause.equals("EXPIRED") ? "NULL_LIST" : "NOT_RETURNED");
        Assert.assertEquals(count(f, "callbackThrew"), cause.equals("EXPIRED") ? 0 : 1);
        Assert.assertEquals(count(f, "callbackReturned"), cause.equals("EXPIRED") ? 1 : 0);
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void observationErrorAfterNativeReturnCannotEmitASecondNativeErrorParent() {
        final Fixture f = fixture(true); final Error failure = new AssertionError("publication");
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { throw failure; } });
        f.game.setRecordAiDecisions(true);
        Assert.assertSame(Assert.expectThrows(Error.class, () -> f.owner.chooseSpellAbilityToPlayWithContext(request(f))), failure);
        Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED");
        Assert.assertEquals(count(f, "callbackReturned"), 1); Assert.assertEquals(count(f, "callbackThrew"), 0);
        Assert.assertEquals(count(f, "observationFailures"), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void secondaryPublicationErrorCannotReplaceTheOriginalNativeError() throws Exception {
        final Fixture f = fixture(true); final var memory = org.mockito.Mockito.spy(f.brain.getCardMemory()); set(f.brain, "memory", memory);
        final Error nativeFailure = new AssertionError("native"), secondary = new AssertionError("publication");
        org.mockito.Mockito.doThrow(nativeFailure).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { throw secondary; } }); f.game.setRecordAiDecisions(true);
        Assert.assertSame(Assert.expectThrows(Error.class, () -> f.owner.chooseSpellAbilityToPlayWithContext(request(f))), nativeFailure);
        Assert.assertEquals(nativeFailure.getSuppressed(), new Throwable[] {secondary}); Assert.assertEquals(f.parents.size(), 1);
        Assert.assertEquals(f.parents.get(0).get("status"), "ERROR"); Assert.assertEquals(count(f, "callbackThrew"), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualEarlyLegacyCaptureExpiryReturnsBeforeArmingAndStillPublishesATimeout() throws Exception {
        final Fixture f = fixture(true); f.game.getPhaseHandler().devModeSet(PhaseType.MAIN1, f.p);
        final var ability = addCardToZone("Lightning Bolt", f.p, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(f.p); ability.getTargets().add(f.other);
        f.game.getStack().add(ability); Assert.assertFalse(f.game.getStack().isEmpty()); f.game.getPhaseHandler().setPriority(f.p);
        final var stack = org.mockito.Mockito.spy(f.game.getStack()); set(f.game, "stack", stack);
        final var failure = expired(); final AtomicInteger probes = new AtomicInteger();
        org.mockito.Mockito.doAnswer(call -> { if (probes.incrementAndGet() == 4) { throw failure; } return call.callRealMethod(); }).when(stack).isEmpty();
        final List<Long> terminalDeadlines = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { terminalDeadlines.add(AITimeoutTracker.remainingNanos()); } });
        f.game.setRecordAiDecisions(true); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertEquals(probes.get(), 4); Assert.assertEquals(f.parents.size(), 1);
        Assert.assertEquals(terminalDeadlines, List.of(Long.MAX_VALUE), "The early native expiry must remain outside the armed session");
        Assert.assertEquals(f.parents.get(0).get("status"), "AI_TIMEOUT");
        Assert.assertEquals(((Map<?, ?>) f.parents.get(0).get("workerProcedures")).get("coverage"), "UNAVAILABLE"); Assert.assertEquals(count(f, "callbackReturned"), 1);
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalEntryExpiryIsHealthFailureWhileTheActualNativeWaitStillCompletes() throws Exception {
        final Fixture f = fixture(true); final var stack = org.mockito.Mockito.spy(f.game.getStack()); set(f.game, "stack", stack);
        final var failure = expired(); final AtomicInteger probes = new AtomicInteger();
        org.mockito.Mockito.doAnswer(call -> { if (probes.incrementAndGet() == 1) { throw failure; } return call.callRealMethod(); }).when(stack).isEmpty();
        f.game.setRecordAiDecisions(true); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(f.parents.size(), 1);
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertEquals(count(f, "observationFailures"), 1);
        Assert.assertEquals(count(f, "callbackThrew"), 0); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void gameClosureDoesNotWaitForBlockedNativePolicyAndLateReturnCannotPublishOrRewriteCutoff() throws Exception {
        final Fixture f = fixture(true); final var memory = org.mockito.Mockito.spy(f.brain.getCardMemory()); set(f.brain, "memory", memory);
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        org.mockito.Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); return call.callRealMethod(); })
                .when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        final var executor = Executors.newSingleThreadExecutor(); f.game.setRecordAiDecisions(true);
        try {
            final var callback = executor.submit(() -> {
                final var chosen = f.owner.chooseSpellAbilityToPlayWithContext(request(f));
                Assert.assertEquals(AITimeoutTracker.remainingNanos(), Long.MAX_VALUE); return chosen;
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); f.game.setRecordAiDecisions(false); f.game.closeEventObservations();
            final var cutoff = f.ledger.snapshot(); Assert.assertEquals(cutoff.counts().get("scopeComplete"), false);
            Assert.assertEquals(count(f, "finished"), 0); release.countDown(); Assert.assertNull(callback.get(5, TimeUnit.SECONDS));
            Assert.assertTrue(f.parents.isEmpty()); Assert.assertEquals(f.ledger.snapshot().counts(), cutoff.counts());
            Assert.assertNull(get(get(f.brain, "priorityObservation"), "active"));
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }

    @DataProvider public Object[][] subclasses() {
        return new Object[][] {{false, "NULL"}, {false, "LIST"}, {false, "ERROR"}, {true, "NULL"}, {true, "LIST"}, {true, "ERROR"}};
    }
    @Test(dataProvider = "subclasses", groups = {"UnitTest", "fast"})
    public void configuredOriginalSubclassesKeepVirtualReturnIdentityAndAreAccountedUnsupported(boolean controller, String kind) throws Exception {
        final Fixture f = fixture(false); final AtomicInteger calls = new AtomicInteger();
        final List<SpellAbility> actual = kind.equals("NULL") ? null : new ArrayList<>(); final Error failure = new AssertionError("custom policy");
        final PlayerControllerAi receiver;
        if (controller) {
            // Construct as an original controller (the normal constructor sees no previous controller).
            final var lobbyPlayer = f.p.getLobbyPlayer(); set(f.p, "controller", null);
            receiver = new PlayerControllerAi(f.game, f.p, lobbyPlayer) {
                @Override public List<SpellAbility> chooseSpellAbilityToPlay() { calls.incrementAndGet(); if (kind.equals("ERROR")) { throw failure; } return actual; }
            };
            f.p.dangerouslySetController(receiver);
        } else {
            receiver = f.owner;
            final AiController custom = new AiController(f.p, f.game) {
                @Override public List<SpellAbility> chooseSpellAbilityToPlay() { calls.incrementAndGet(); if (kind.equals("ERROR")) { throw failure; } return actual; }
            };
            set(receiver, "brains", custom);
        }
        final var ledger = receiver.configurePriorityCapture(); f.game.setRecordAiDecisions(true);
        if (kind.equals("ERROR")) { Assert.assertSame(Assert.expectThrows(Error.class, () -> receiver.chooseSpellAbilityToPlayWithContext(request(f))), failure); }
        else { Assert.assertSame(receiver.chooseSpellAbilityToPlayWithContext(request(f)), actual); }
        Assert.assertEquals(calls.get(), 1); Assert.assertTrue(f.parents.isEmpty());
        Assert.assertEquals(ledger.snapshot().counts().get("entered"), 1L);
        Assert.assertEquals(ledger.snapshot().counts().get("omittedUnsupported"), 1L);
        Assert.assertEquals(ledger.snapshot().counts().get("omittedClosed"), 0L);
        Assert.assertEquals(ledger.snapshot().counts().get("callbackThrew"), kind.equals("ERROR") ? 1L : 0L);
        close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualNativeReactiveSpellReturnKeepsAliasesAfterTheObservationFrameIsReleased() {
        final Fixture f = fixture(true); f.brain.setFlatMonteCarloOverride(false);
        f.game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, f.other); f.game.getPhaseHandler().setPriority(f.p);
        addCardToZone("Mountain", f.p, ZoneType.Battlefield); addCardToZone("Mountain", f.p, ZoneType.Battlefield);
        final var card = addCardToZone("Lightning Bolt", f.p, ZoneType.Hand); f.other.setLife(3, null);
        f.game.setRecordAiDecisions(true); final List<SpellAbility> actual = f.owner.chooseSpellAbilityToPlayWithContext(request(f));
        Assert.assertNotNull(actual); Assert.assertEquals(actual.size(), 1); Assert.assertSame(actual.get(0).getHostCard(), card);
        Assert.assertEquals(f.parents.size(), 1); final var parent = f.parents.get(0);
        Assert.assertEquals(parent.get("decisionSchemaVersion"), 2); Assert.assertEquals(parent.get("nativeReturn"), "NONNULL_LIST");
        Assert.assertEquals(parent.get("actionLinkCoverage"), "COMPLETE");
        final var selected = (Map<?, ?>) ((List<?>) parent.get("selectedActions")).get(0);
        Assert.assertEquals(selected.get("abilityId"), actual.get(0).getId()); Assert.assertEquals(selected.get("sourceId"), card.getId());
        final List<Map<String, Object>> actions = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiActionExecutionEvent action) { actions.add(action.data()); } });
        Assert.assertTrue(f.owner.playChosenSpellAbility(actual.get(0))); Assert.assertEquals(actions.size(), 2);
        Assert.assertEquals(actions.get(0).get("decisionId"), parent.get("decisionId"));
        Assert.assertEquals(actions.get(1).get("actionId"), selected.get("actionId")); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failedWindowClassificationRemainsUnaccountedInsteadOfClaimingZeroEligibleQuestions() throws Exception {
        final Fixture f = fixture(true); f.game.getPhaseHandler().devModeSet(PhaseType.MAIN1, f.p);
        final var ability = addCardToZone("Lightning Bolt", f.p, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(f.p); ability.getTargets().add(f.other);
        f.game.getStack().add(ability); f.game.getPhaseHandler().setPriority(f.p);
        final var stack = org.mockito.Mockito.spy(f.game.getStack()); set(f.game, "stack", stack);
        final var failure = new IllegalStateException("window observation"); final AtomicInteger probes = new AtomicInteger();
        org.mockito.Mockito.doAnswer(call -> { if (probes.incrementAndGet() == 1) { throw failure; } return call.callRealMethod(); }).when(stack).isEmpty();
        final var memory = org.mockito.Mockito.spy(f.brain.getCardMemory()); set(f.brain, "memory", memory);
        org.mockito.Mockito.doThrow(expired()).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        f.game.setRecordAiDecisions(true); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertSame(f.game.getEventObservationFailure(), failure);
        Assert.assertEquals(count(f, "entered"), 0); Assert.assertEquals(count(f, "observationFailures"), 1);
        Assert.assertEquals(f.ledger.snapshot().counts().get("scopeComplete"), false); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void closureDuringEntryProjectionReleasesTheBorrowedFrameBeforeTheGetterReturns() throws Exception {
        final Fixture f = fixture(true); final var stack = org.mockito.Mockito.spy(f.game.getStack()); set(f.game, "stack", stack);
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1); final AtomicInteger probes = new AtomicInteger();
        org.mockito.Mockito.doAnswer(call -> {
            if (probes.incrementAndGet() == 1) { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); }
            return call.callRealMethod();
        }).when(stack).isEmpty();
        final var executor = Executors.newSingleThreadExecutor(); f.game.setRecordAiDecisions(true);
        try {
            final var callback = executor.submit(() -> {
                final var chosen = f.owner.chooseSpellAbilityToPlayWithContext(request(f));
                Assert.assertEquals(AITimeoutTracker.remainingNanos(), Long.MAX_VALUE); return chosen;
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            final var observation = get(f.brain, "priorityObservation"); final var invocation = get(observation, "active");
            final var capture = get(invocation, "capture"); Assert.assertNotNull(capture);
            f.game.setRecordAiDecisions(false); f.game.closeEventObservations();
            Assert.assertNull(get(observation, "active")); Assert.assertNull(get(invocation, "capture")); Assert.assertNull(get(invocation, "recorder"));
            for (final String key : List.of("game", "owner", "brain", "request", "state")) { Assert.assertNull(get(capture, key)); }
            final var cutoff = f.ledger.snapshot(); release.countDown(); Assert.assertNull(callback.get(5, TimeUnit.SECONDS));
            Assert.assertTrue(f.parents.isEmpty()); Assert.assertEquals(f.ledger.snapshot().counts(), cutoff.counts());
        } finally { release.countDown(); executor.shutdownNow(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void replacedExactBrainCannotBorrowTheOldConfiguredSourceOrItsAdmissionState() throws Exception {
        final Fixture f = fixture(true); final var replacement = new AiController(f.p, f.game); set(f.owner, "brains", replacement);
        f.game.setRecordAiDecisions(true);
        Assert.assertNull(f.brain.chooseSpellAbilityToPlayWithContext(request(f)), "Original direct callback behavior still runs");
        Assert.assertTrue(f.parents.isEmpty()); Assert.assertNull(get(f.owner, "inputContextState"));
        Assert.assertEquals(count(f, "entered"), 1); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
        Assert.assertEquals(count(f, "callbackReturned"), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nestedNativeQuestionGetsNoSecondCaptureAndCannotPublishTheSupersededOuterGeneration() throws Exception {
        final Fixture f = fixture(true); final var memory = org.mockito.Mockito.spy(f.brain.getCardMemory()); set(f.brain, "memory", memory);
        final AtomicInteger callbacks = new AtomicInteger();
        org.mockito.Mockito.doAnswer(call -> {
            if (callbacks.incrementAndGet() == 1) { Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f))); }
            return call.callRealMethod();
        }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        f.game.setRecordAiDecisions(true); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertEquals(callbacks.get(), 2); Assert.assertTrue(f.parents.isEmpty());
        Assert.assertEquals(count(f, "entered"), 2); Assert.assertEquals(count(f, "callbackReturned"), 2);
        Assert.assertEquals(count(f, "finished"), 2); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
        Assert.assertEquals(count(f, "omittedClosed"), 1); Assert.assertEquals(count(f, "prepared"), 0);
        Assert.assertEquals(f.owner.inputContextState().nextAdmission().get("ordinal"), 2L, "Only the outer frame consumed a shared ticket");
        Assert.assertNull(get(get(f.brain, "priorityObservation"), "active")); close(f);
    }
}
