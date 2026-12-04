package forge.ai;

import forge.game.Game;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Actual native references and shared original-player budget; no fake selector or legal-action scan. */
public class AiPriorityCaptureTest extends AITest {
    private record Fixture(Game game, Player player, Player other, PlayerControllerAi owner,
                           PriorityDecisionRequest request, SpellAbility first, SpellAbility second) { }

    private Fixture fixture(PhaseType phase, boolean own) {
        final Game game = initAndCreateGame(); final Player p = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController();
        game.getPhaseHandler().devModeSet(phase, own ? p : other); game.getPhaseHandler().setPriority(p);
        final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game,
                game.getPhaseHandler(), p, own ? p : other, phase);
        final var first = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility();
        final var second = addCardToZone("Shock", p, ZoneType.Hand).getFirstSpellAbility();
        return new Fixture(game, p, other, owner, request, first, second);
    }

    private Fixture fixture() { return fixture(PhaseType.MAIN1, false); }
    private AiPriorityCapture begin(Fixture f) { return AiPriorityCapture.begin(f.owner, f.request, null); }
    private String id(Fixture f) { return f.player.getId() + ":" + f.game.nextAiDecisionSequence(); }
    private AiPriorityCapture.Returned returned(Fixture f, AiPriorityCapture capture, List<SpellAbility> list) {
        return capture.returned(list, id(f), f.player.getId());
    }
    private Object field(Object object, String name) throws Exception {
        final var field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }
    private List<?> rows(Map<?, ?> projection) { return (List<?>) projection.get("value"); }
    private void close(Fixture f, AiPriorityCapture capture) { if (capture != null) { capture.retire(); } f.game.closeEventObservations(); }

    @DataProvider public Object[][] windows() {
        return new Object[][] {{PhaseType.UPKEEP, true, "OWN_PREMAIN_EMPTY"},
                {PhaseType.COMBAT_DECLARE_BLOCKERS, true, "OWN_COMBAT_EMPTY"},
                {PhaseType.COMBAT_DAMAGE, false, "OTHER_COMBAT_EMPTY"},
                {PhaseType.END_OF_TURN, false, "OTHER_END_EMPTY"}, {PhaseType.MAIN1, false, "OTHER_EMPTY"}};
    }
    @Test(dataProvider = "windows", groups = {"UnitTest", "fast"})
    public void entryBindsReceivedActorsAndFreezesFactsBeforeNativeMutation(PhaseType phase, boolean own, String window) {
        final Fixture f = fixture(phase, own); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        Assert.assertNotNull(capture); final var entry = capture.entry();
        f.game.getPhaseHandler().devModeSet(PhaseType.CLEANUP, f.other);
        Assert.assertEquals(entry.get("coverage"), "COMPLETE"); final var value = (Map<?, ?>) entry.get("value");
        Assert.assertEquals(value.get("phase"), phase.name()); Assert.assertEquals(value.get("window"), window);
        Assert.assertEquals(value.get("turnPlayerId"), (own ? f.player : f.other).getId());
        Assert.assertEquals(value.get("stackPresence"), "EMPTY");
        Assert.expectThrows(UnsupportedOperationException.class, () -> entry.clear()); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void ownMainNonemptyStackUsesReactiveWindowButEmptyStackKeepsLegacyFamily() throws Exception {
        final Fixture f = fixture(PhaseType.MAIN1, true); f.game.setRecordAiDecisions(true);
        Assert.assertNull(begin(f)); Assert.assertNull(field(f.owner, "inputContextState"));
        f.first.setActivatingPlayer(f.other); f.first.getTargets().add(f.player); f.game.getStack().add(f.first);
        Assert.assertFalse(f.game.getStack().isEmpty()); f.game.getPhaseHandler().setPriority(f.player);
        final var capture = begin(f); Assert.assertNotNull(capture);
        Assert.assertEquals(((Map<?, ?>) capture.entry().get("value")).get("window"), "STACK_PRIORITY"); close(f, capture);
    }

    @DataProvider public Object[][] bypasses() {
        return new Object[][] {{"OFF"}, {"COPY"}, {"CLOSED"}, {"INTERRUPTED"}, {"PLAIN"}, {"WRONG_GAME"},
                {"WRONG_PHASE"}, {"WRONG_CHOOSER"}, {"WRONG_TURN"}, {"NO_ORIGIN"}, {"PRIORITY"},
                {"PREGAME"}, {"OVER"}, {"TEAM"}, {"VARIANT"}, {"REPLACEMENT"}, {"FULL"}, {"HYBRID"}};
    }
    @Test(dataProvider = "bypasses", groups = {"UnitTest", "fast"})
    public void unsupportedIngressDoesNotAllocateStateOrConsumeAnAdmission(String cause) throws Exception {
        final Fixture f = fixture(); if (!cause.equals("OFF")) { f.game.setRecordAiDecisions(true); }
        var request = f.request;
        switch (cause) {
            case "COPY" -> f.game.markAsSimulationCopy();
            case "CLOSED" -> f.game.closeEventObservations();
            case "INTERRUPTED" -> Thread.currentThread().interrupt();
            case "PLAIN" -> request = null;
            case "PRIORITY" -> f.game.getPhaseHandler().setPriority(f.other);
            case "PREGAME" -> f.game.setAge(GameStage.Mulligan);
            case "OVER" -> f.game.setAge(GameStage.GameOver);
            case "FULL" -> f.owner.getAi().setUseSimulation(AIOption.USE_FULL_SIMULATION);
            case "HYBRID" -> f.owner.getAi().setUseSimulation(AIOption.USE_HYBRID_SIMULATION);
            case "TEAM" -> f.other.setTeam(f.player.getTeam());
            case "VARIANT" -> f.game.getRules().addAppliedVariant(GameType.Planechase);
            case "REPLACEMENT" -> f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer()));
            case "WRONG_GAME", "WRONG_PHASE", "WRONG_CHOOSER", "WRONG_TURN", "NO_ORIGIN" -> request = new PriorityDecisionRequest(
                    cause.equals("NO_ORIGIN") ? null : f.request.origin(), cause.equals("WRONG_GAME") ? null : f.game,
                    f.game.getPhaseHandler(), cause.equals("WRONG_CHOOSER") ? f.other : f.player,
                    cause.equals("WRONG_TURN") ? f.player : f.other, cause.equals("WRONG_PHASE") ? PhaseType.UPKEEP : f.request.phase());
            default -> { }
        }
        try {
            Assert.assertNull(AiPriorityCapture.begin(f.owner, request, null)); Assert.assertNull(field(f.owner, "inputContextState"));
        } finally { Thread.interrupted(); f.game.closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nullEmptyAndOrderedReturnsRemainDistinctWithoutCopyingTheNativeList() {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        Assert.assertNull(returned(f, capture, null).projection());
        final var empty = returned(f, capture, List.of());
        Assert.assertEquals(empty.projection().get("coverage"), "COMPLETE"); Assert.assertTrue(rows(empty.projection()).isEmpty());
        Assert.assertNotNull(empty.actions()); Assert.assertTrue(empty.actions().bindings().isEmpty());
        final List<SpellAbility> nativeList = new ArrayList<>(List.of(f.second, f.first));
        final var actual = returned(f, capture, nativeList); nativeList.clear();
        Assert.assertEquals(actual.projection().get("coverage"), "COMPLETE");
        Assert.assertEquals(rows(actual.projection()).size(), 2); Assert.assertSame(actual.actions().bindings().get(0).alias(), f.second);
        Assert.assertSame(actual.actions().bindings().get(1).alias(), f.first);
        Assert.assertEquals(actual.actions().selectedActions().get(0).get("abilityId"), f.second.getId());
        Assert.assertEquals(actual.actions().selectedActions().get(0).get("kind"), "SPELL");
        Assert.expectThrows(UnsupportedOperationException.class, () -> rows(actual.projection()).clear()); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void returnedBindingsKeepNativeLandSpellAndAbilityKindsAndLongSourceIds() {
        final Fixture f = fixture();
        final var landCard = addCardToZone("Mountain", f.player, ZoneType.Hand);
        final var land = new forge.game.spellability.LandAbility(landCard, landCard.getCurrentState());
        final Card source = new Card(1L << 42, f.game); source.setOwner(f.player); source.setController(f.player, 0);
        final var ability = new SpellAbility.EmptySa(forge.game.ability.ApiType.Cleanup, source);
        f.game.setRecordAiDecisions(true); final var capture = begin(f);
        final var result = returned(f, capture, List.of(land, f.first, ability));
        Assert.assertEquals(result.projection().get("coverage"), "COMPLETE");
        final var selected = result.actions().selectedActions();
        Assert.assertEquals(selected.stream().map(row -> row.get("kind")).toList(), List.of("LAND", "SPELL", "ABILITY"));
        Assert.assertEquals(selected.get(2).get("sourceId"), 1L << 42);
        Assert.assertEquals(selected.get(2).get("abilityId"), ability.getId()); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void infiniteNativeListStopsAtQuestionBoundWithoutSizeOrWholeCopyAndRefusesAllAliases() {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        final AtomicInteger probes = new AtomicInteger(), next = new AtomicInteger();
        final List<SpellAbility> infinite = new AbstractList<>() {
            @Override public int size() { throw new AssertionError("No native cardinality/copy allowed"); }
            @Override public SpellAbility get(int i) { throw new AssertionError("Use bounded native iteration"); }
            @Override public Iterator<SpellAbility> iterator() {
                return new Iterator<>() {
                    @Override public boolean hasNext() { probes.incrementAndGet(); return true; }
                    @Override public SpellAbility next() { next.incrementAndGet(); return f.first; }
                };
            }
        };
        final long work = f.owner.inputContextState().remainingWork(); final var result = returned(f, capture, infinite);
        Assert.assertEquals(result.projection().get("coverage"), "PREFIX"); Assert.assertEquals(result.projection().get("reason"), "QUESTION_LIMIT");
        Assert.assertFalse(rows(result.projection()).isEmpty()); Assert.assertTrue(rows(result.projection()).size() < AiPreparedActions.MAX_ACTIONS);
        Assert.assertTrue(next.get() < 64); Assert.assertTrue(probes.get() <= next.get() + 1); Assert.assertNull(result.actions());
        Assert.assertEquals(capture.remainingWork(), 0); Assert.assertEquals(f.owner.inputContextState().remainingWork(), work - 512);
        final var again = returned(f, capture, infinite); Assert.assertEquals(again.projection().get("coverage"), "UNAVAILABLE");
        Assert.assertEquals(next.get(), probes.get()); close(f, capture);
    }

    @DataProvider public Object[][] brokenReferences() { return new Object[][] {{"NULL", 0}, {"NULL", 1}, {"FOREIGN", 0}, {"FOREIGN", 1}, {"LKI", 0}, {"LKI", 1}}; }
    @Test(dataProvider = "brokenReferences", groups = {"UnitTest", "fast"})
    public void anUnboundMemberKeepsTheCapturedPrefixButNeverRegistersOnlyItsGoodSibling(String cause, int goodPrefix) {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        SpellAbility bad = null;
        if (!cause.equals("NULL")) {
            final Card card = new Card(1L << 42, cause.equals("FOREIGN") ? null : f.game);
            if (cause.equals("LKI")) { card.setLKICMC(0); }
            bad = new SpellAbility.EmptySa(forge.game.ability.ApiType.Cleanup, card);
        }
        final List<SpellAbility> list = new ArrayList<>(); if (goodPrefix == 1) { list.add(f.first); } list.add(bad); list.add(f.second);
        final var result = returned(f, capture, list);
        Assert.assertEquals(result.projection().get("coverage"), "PREFIX"); Assert.assertEquals(result.projection().get("reason"), "UNBOUND_REFERENCE");
        Assert.assertEquals(rows(result.projection()).size(), goodPrefix); Assert.assertNull(result.actions()); Assert.assertEquals(list.size(), goodPrefix + 2); close(f, capture);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sharedAdmissionAndGameShareAreNotResetByANewQuestion() {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var state = f.owner.inputContextState();
        final var first = begin(f); Assert.assertEquals(first.admission().get("ordinal"), 1L);
        returned(f, first, List.of(f.first)); final long after = state.remainingWork(); first.retire();
        final var second = begin(f); Assert.assertEquals(second.admission().get("ordinal"), 2L); Assert.assertEquals(state.remainingWork(), after);
        while (state.acquireWork()) { /* consume the original fixed share */ }
        Assert.assertEquals(second.entry().get("reason"), "BUDGET_EXHAUSTED");
        Assert.assertEquals(returned(f, second, List.of(f.second)).projection().get("reason"), "BUDGET_EXHAUSTED");
        Assert.assertEquals(second.remainingWork(), 512); close(f, second);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sampledAndOverflowedQuestionsReadNoEntryOrReturnedGraph() throws Exception {
        final Fixture f = fixture(); f.owner.configureInputCapture(AiInputCaptureConfig.hashFour(7)); f.game.setRecordAiDecisions(true);
        final var state = f.owner.inputContextState(); final long before = state.remainingWork(); AiPriorityCapture sample = null;
        for (int i = 0; i < 16; i++) { final var next = begin(f); if (next.admission().get("status").equals("SAMPLED_OUT")) { sample = next; break; } next.retire(); }
        Assert.assertNotNull(sample); final var spy = org.mockito.Mockito.spy(f.first);
        Assert.assertEquals(sample.entry().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(sample.unsupportedDiagnostics().get("reason"), "ADMISSION_SAMPLED");
        Assert.assertEquals(returned(f, sample, List.of(spy)).projection().get("reason"), "ADMISSION_SAMPLED");
        org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertEquals(state.remainingWork(), before); sample.retire();
        ((AtomicLong) field(field(state, "admission"), "ordinal")).set(Long.MAX_VALUE);
        final var overflow = begin(f); Assert.assertEquals(overflow.admission().get("status"), "COUNTER_OVERFLOW");
        Assert.assertEquals(returned(f, overflow, List.of(spy)).projection().get("reason"), "COUNTER_OVERFLOW");
        org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertEquals(state.remainingWork(), before); close(f, overflow);
    }

    @DataProvider public Object[][] fences() { return new Object[][] {{"RETIRE"}, {"CAPTURE_CLOSE"}, {"REPLACE"}, {"BRAIN"}, {"OFF"}, {"INTERRUPTED"}}; }
    @Test(dataProvider = "fences", groups = {"UnitTest", "fast"})
    public void lifetimeAndInterruptFencesReadNoFurtherAliasesAndRetirementDropsBorrowedReferences(String cause) throws Exception {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        final var spy = org.mockito.Mockito.spy(f.first);
        switch (cause) {
            case "RETIRE" -> capture.retire();
            case "CAPTURE_CLOSE" -> capture.closeCapture();
            case "REPLACE" -> f.player.dangerouslySetController(new PlayerControllerAi(f.game, f.player, f.player.getLobbyPlayer()));
            case "BRAIN" -> {
                final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true);
                brains.set(f.owner, new AiController(f.player, f.game));
            }
            case "OFF" -> f.game.setRecordAiDecisions(false);
            case "INTERRUPTED" -> Thread.currentThread().interrupt();
            default -> throw new AssertionError(cause);
        }
        try {
            final var result = returned(f, capture, List.of(spy)); Assert.assertNull(result.actions());
            Assert.assertEquals(result.projection().get("reason"), cause.equals("INTERRUPTED") ? "INTERRUPTED" : "CLOSED");
            org.mockito.Mockito.verifyNoInteractions(spy);
            if (cause.equals("CAPTURE_CLOSE")) { Assert.assertTrue(capture.open(), "Publication remains separately open"); }
        } finally { Thread.interrupted(); capture.retire(); }
        for (final String key : List.of("owner", "brain", "game", "request", "state")) { Assert.assertNull(field(capture, key)); }
        f.game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void anotherThreadCannotBorrowCoordinatorCaptureOrSpendItsSharedWork() throws Exception {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var capture = begin(f);
        final var spy = org.mockito.Mockito.spy(f.first); final long before = f.owner.inputContextState().remainingWork();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var result = executor.submit(() -> returned(f, capture, List.of(spy))).get(5, TimeUnit.SECONDS);
            Assert.assertEquals(result.projection().get("reason"), "UNSUPPORTED"); Assert.assertNull(result.actions());
            org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertEquals(f.owner.inputContextState().remainingWork(), before);
        } finally { executor.shutdownNow(); close(f, capture); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalGetterExpiryIsAnObservationFailureAndCannotBecomeANativeTimeout() {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true);
        final var ledger = new AiPriorityObservationAccounting(); final var scope = ledger.enter();
        final var capture = AiPriorityCapture.begin(f.owner, f.request, scope); final var spy = org.mockito.Mockito.spy(f.first);
        final Object limit = forge.util.AITimeoutTracker.arm(System.nanoTime() - 1, false);
        final forge.util.AITimeoutTracker.Expired failure;
        try { failure = Assert.expectThrows(forge.util.AITimeoutTracker.Expired.class, forge.util.AITimeoutTracker::check); }
        finally { forge.util.AITimeoutTracker.disarm(limit); }
        org.mockito.Mockito.doThrow(failure).when(spy).getHostCard();
        final List<SpellAbility> nativeList = List.of(spy); final var result = returned(f, capture, nativeList);
        Assert.assertEquals(result.projection().get("reason"), "CAPTURE_FAILED"); Assert.assertNull(result.actions());
        Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertSame(nativeList.get(0), spy);
        Assert.assertEquals(ledger.snapshot().counts().get("observationFailures"), 1L); close(f, capture);
    }
}
