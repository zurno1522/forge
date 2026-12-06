package forge.ai;

import forge.game.Game;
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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Actual callbacks and native evaluator thread, including suppression-free recording after cleanup. */
public class AiPlanningSuppressionTest extends AITest {
    private record Fixture(Game game, Player p, PlayerControllerAi owner, SpellAbility ability,
                           AiObservationAccounting ledger, List<AiChoiceEvent> choices) { }
    private Fixture fixture() {
        final Game game = initAndCreateGame(); final Player p = game.getPlayers().get(1);
        final var owner = (PlayerControllerAi) p.getController();
        final var ability = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(p);
        final var ledger = owner.configureObservationAccounting(); final List<AiChoiceEvent> choices = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent choice) { choices.add(choice); } });
        return new Fixture(game, p, owner, ability, ledger, choices);
    }
    private long count(Fixture f, String key) {
        long result = 0;
        for (final Object value : ((Map<?, ?>) f.ledger.snapshot().get("boundaries")).values()) { result += (Long) ((Map<?, ?>) value).get(key); }
        return result;
    }
    private void close(Fixture f) { f.game.setRecordAiDecisions(false); f.game.closeEventObservations(); f.ledger.close(); }
    private int actualChoice(Fixture f) { return AiNumberChoiceRecorder.range(f.p, f.ability, "CONTROLLER_NUMBER_RANGE", 0, 9, () -> 3); }
    @DataProvider public Object[][] outcomes() { return new Object[][] {{"RETURN"}, {"RUNTIME"}, {"ERROR"}}; }

    @Test(dataProvider = "outcomes", groups = {"UnitTest", "fast"})
    public void suppressedCallbackRunsOnceWithoutOptionalGettersAndUnmarkedCaptureStillWorks(String outcome) {
        final Fixture f = fixture(); final var spy = org.mockito.Mockito.spy(f.ability); final AtomicInteger calls = new AtomicInteger();
        final Throwable failure = outcome.equals("ERROR") ? new AssertionError("native callback") : new IllegalStateException("native callback");
        f.game.setRecordAiDecisions(true); final boolean previous = AiPlanningSuppression.enter(true);
        try {
            final java.util.function.Supplier<Integer> operation = () -> AiChoiceRecorder.observeInput(f.p, spy, "NUMBER_SELECTION", null,
                    "CONTROLLER_NUMBER_RANGE", "BEFORE_SELECTOR", () -> { throw new AssertionError("options must not be captured"); },
                    () -> { calls.incrementAndGet(); if (outcome.equals("ERROR")) { throw (Error) failure; } if (outcome.equals("RUNTIME")) { throw (RuntimeException) failure; } return 7; },
                    value -> { throw new AssertionError("selection must not be projected"); });
            if (outcome.equals("RETURN")) { Assert.assertEquals(operation.get(), Integer.valueOf(7)); }
            else { Assert.assertSame(Assert.expectThrows(failure.getClass(), operation::get), failure); }
        } finally { AiPlanningSuppression.restore(previous); }
        Assert.assertEquals(calls.get(), 1); org.mockito.Mockito.verifyNoInteractions(spy); Assert.assertTrue(f.choices.isEmpty());
        Assert.assertFalse(AiPlanningSuppression.active()); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
        Assert.assertEquals(actualChoice(f), 3); Assert.assertEquals(f.choices.size(), 2);
        Assert.assertEquals(count(f, "entered"), 2); Assert.assertEquals(count(f, "prepared"), 1);
        Assert.assertEquals(count(f, "callbackThrew"), outcome.equals("RETURN") ? 0 : 1);
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nestedUnmarkedWorkCannotLiftRestrictionAndOuterCleanupRestoresActualChoices() {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final boolean outer = AiPlanningSuppression.enter(true);
        try {
            final boolean inner = AiPlanningSuppression.enter(false);
            try { Assert.assertEquals(actualChoice(f), 3); }
            finally { AiPlanningSuppression.restore(inner); }
            Assert.assertEquals(actualChoice(f), 3); Assert.assertTrue(f.choices.isEmpty());
        } finally { AiPlanningSuppression.restore(outer); }
        Assert.assertEquals(actualChoice(f), 3); Assert.assertEquals(f.choices.size(), 2);
        Assert.assertEquals(count(f, "omittedUnsupported"), 2); Assert.assertEquals(count(f, "prepared"), 1); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void throwingTaskCannotSuppressTheNextActualChoiceOnTheSamePooledThread() throws Exception {
        final Fixture f = fixture(); f.game.setRecordAiDecisions(true); final var executor = Executors.newSingleThreadExecutor();
        final var failure = new IllegalStateException("native callback");
        try {
            final var first = executor.submit(() -> {
                final boolean previous = AiPlanningSuppression.enter(true);
                try { return AiNumberChoiceRecorder.range(f.p, f.ability, "CONTROLLER_NUMBER_RANGE", 0, 9, () -> { throw failure; }); }
                finally { AiPlanningSuppression.restore(previous); }
            });
            Assert.assertSame(Assert.expectThrows(ExecutionException.class, () -> first.get(5, TimeUnit.SECONDS)).getCause(), failure);
            Assert.assertEquals(executor.submit(() -> actualChoice(f)).get(5, TimeUnit.SECONDS), Integer.valueOf(3));
            Assert.assertEquals(f.choices.size(), 2); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
            Assert.assertEquals(count(f, "callbackThrew"), 1); Assert.assertEquals(count(f, "callbackReturned"), 1);
        } finally { executor.shutdownNow(); close(f); }
    }

    @DataProvider public Object[][] markerModes() { return new Object[][] {{true}, {false}}; }
    @Test(dataProvider = "markerModes", groups = {"UnitTest", "fast"})
    public void actualNativeEvaluationWorkerReceivesOnlyThePrimitiveRestriction(boolean suppressed) throws Exception {
        final Fixture f = fixture(); final var brain = f.owner.getAi();
        final var card = addCardToZone("Archivist", f.p, ZoneType.Battlefield);
        final var nativeAbility = card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow();
        final var ability = org.mockito.Mockito.spy(nativeAbility); final var question = org.mockito.Mockito.spy(f.ability);
        final AtomicReference<Thread> worker = new AtomicReference<>(); final AtomicBoolean seen = new AtomicBoolean(); final AtomicInteger calls = new AtomicInteger();
        org.mockito.Mockito.doAnswer(invocation -> {
            worker.set(Thread.currentThread()); seen.set(AiPlanningSuppression.active());
            Assert.assertEquals(AiNumberChoiceRecorder.range(f.p, question, "CONTROLLER_NUMBER_RANGE", 0, 9, () -> { calls.incrementAndGet(); return 3; }), Integer.valueOf(3));
            return false; // Native evaluator receives the actual callback's refusal.
        }).when(ability).canPlay();
        f.game.setRecordAiDecisions(true); final boolean previous = AiPlanningSuppression.enter(suppressed);
        try {
            final var method = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList", List.class, boolean.class, int.class);
            method.setAccessible(true);
            Assert.assertTrue(((List<?>) method.invoke(brain, new ArrayList<>(List.of(ability)), false, 1)).isEmpty());
        } finally { AiPlanningSuppression.restore(previous); }
        Assert.assertNotNull(worker.get()); Assert.assertNotSame(worker.get(), Thread.currentThread());
        Assert.assertEquals(worker.get().getName(), "Game AI Eval"); Assert.assertEquals(seen.get(), suppressed); Assert.assertEquals(calls.get(), 1);
        Assert.assertEquals(f.choices.size(), suppressed ? 0 : 2); Assert.assertEquals(count(f, "omittedUnsupported"), suppressed ? 1 : 0);
        Assert.assertEquals(count(f, "prepared"), suppressed ? 0 : 1);
        if (suppressed) { org.mockito.Mockito.verifyNoInteractions(question); }
        Assert.assertFalse(AiPlanningSuppression.active()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(dataProvider = "outcomes", groups = {"UnitTest", "fast"})
    public void actualReactiveNativeBodySuppressesChildrenAndRestoresBeforeParentAndLaterExecution(String outcome) throws Exception {
        final Fixture f = fixture(); final var brain = f.owner.getAi(); final var memory = org.mockito.Mockito.spy(brain.getCardMemory());
        final var field = AiController.class.getDeclaredField("memory"); field.setAccessible(true); field.set(brain, memory);
        f.game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, f.p); f.game.getPhaseHandler().setPriority(f.p); brain.setFlatMonteCarloOverride(true);
        // The wait branch is used; the question card has no Forecast ability.
        final var ledger = f.owner.configurePriorityCapture(); final var question = org.mockito.Mockito.spy(f.ability);
        final Throwable failure = outcome.equals("ERROR") ? new AssertionError("native") : new IllegalStateException("native");
        final AtomicInteger callbacks = new AtomicInteger(); final AtomicBoolean seen = new AtomicBoolean(); final List<Boolean> parentMarkers = new ArrayList<>();
        f.game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent) { parentMarkers.add(AiPlanningSuppression.active()); } });
        org.mockito.Mockito.doAnswer(invocation -> {
            seen.set(AiPlanningSuppression.active());
            AiNumberChoiceRecorder.range(f.p, question, "CONTROLLER_NUMBER_RANGE", 0, 9, () -> {
                callbacks.incrementAndGet(); if (outcome.equals("ERROR")) { throw (Error) failure; }
                if (outcome.equals("RUNTIME")) { throw (RuntimeException) failure; } return 3;
            });
            return invocation.callRealMethod();
        }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, f.game.getPhaseHandler(), f.p, f.p, PhaseType.UPKEEP);
        f.game.setRecordAiDecisions(true);
        if (outcome.equals("RETURN")) { Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request)); }
        else { Assert.assertSame(Assert.expectThrows(failure.getClass(), () -> f.owner.chooseSpellAbilityToPlayWithContext(request)), failure); }
        Assert.assertTrue(seen.get()); Assert.assertEquals(callbacks.get(), 1); Assert.assertEquals(parentMarkers, List.of(false));
        org.mockito.Mockito.verifyNoInteractions(question); Assert.assertTrue(f.choices.isEmpty()); Assert.assertEquals(count(f, "omittedUnsupported"), 1);
        Assert.assertFalse(AiPlanningSuppression.active()); Assert.assertEquals(ledger.snapshot().counts().get("prepared"), 1L);
        Assert.assertEquals(actualChoice(f), 3); Assert.assertEquals(f.choices.size(), 2); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }
}
