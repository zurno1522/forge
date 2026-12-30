package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.card.CardCollection;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Native timeout audit: cancellation is not a shared-state termination fence. */
public class AiEvaluationWorkerLifecycleTest extends AITest {
    @DataProvider
    public Object[][] expiry() { return new Object[][] {{false, true}, {true, false}, {true, true}}; }

    @Test(dataProvider = "expiry", groups = {"UnitTest", "fast"})
    public void nativeWorkerPreservesPriorApprovalWhenALaterEvaluationExpires(boolean expires, boolean copy) throws Throwable {
        final var game = initAndCreateGame();
        if (copy) { game.markAsSimulationCopy(); }
        final var player = game.getPlayers().get(1);
        fillLibrary(player, 20);
        final var firstCard = addCardToZone("Archivist", player, ZoneType.Battlefield);
        final var secondCard = addCardToZone("Archivist", player, ZoneType.Battlefield);
        firstCard.setSickness(false);
        secondCard.setSickness(false);
        final var first = Mockito.spy(firstCard.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        final var second = Mockito.spy(secondCard.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        first.setActivatingPlayer(player);
        second.setActivatingPlayer(player);
        // Isolate partial-list lifetime from the separate card AI's preference to
        // hold a tap-draw activation. The worker, accumulation and cost check are real.
        Mockito.doReturn(true).when(first).canPlay();
        final var brain = Mockito.spy(((PlayerControllerAi) player.getController()).getAi());
        Mockito.doReturn(AiPlayDecision.WillPlay).when(brain).canPlaySa(first);
        final Object token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        final AITimeoutTracker.Expired expired;
        try { expired = Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); }
        finally { AITimeoutTracker.disarm(token); }
        if (expires) { Mockito.doThrow(expired).when(second).canPlay(); }
        else { Mockito.doReturn(false).when(second).canPlay(); }
        final var activity = brain.observeBenchmarkSearch();
        activity.measureMainScans();
        final var method = AiController.class.getDeclaredMethod("collectMainPlays",
                List.class, FlatMonteCarloPicker.Config.class, List.class);
        method.setAccessible(true);
        try {
            final Object returned;
            try { returned = method.invoke(brain,
                    new ArrayList<>(List.of(first, second)), new FlatMonteCarloPicker.Config(), new ArrayList<>()); }
            catch (InvocationTargetException failure) { throw failure.getCause(); }
            final List<?> batch = (List<?>) returned;
            Assert.assertEquals(activity.drainMainScans(), copy ? Map.of() :
                    Map.of("entries", 1L, expires ? "expired" : "exhausted", 1L));
            Assert.assertEquals(batch.size(), 1);
            Assert.assertSame(batch.get(0), first, "Worker expiry retains actual approvals already accumulated");
            Assert.assertEquals(brain.copiedChoiceSignals().workerExpiries(), expires && copy ? 1L : 0L);
            Assert.assertEquals(brain.copiedWorkerTimeouts(), 0L);
            Assert.assertEquals(brain.copiedChoiceSignals().priorityExpiries(), 0L);
            Mockito.verify(second, Mockito.times(1)).canPlay();
            Assert.assertNull(first.getLastStateBattlefield());
            Assert.assertNull(second.getLastStateBattlefield());
            Assert.assertFalse(game.isRecordingAiDecisions());
        } finally { game.closeEventObservations(); }
    }

    @Test(dataProvider = "cancellation", groups = {"UnitTest", "fast"})
    public void workerFailuresDistinguishAnExceptionFromAnInterruptedWait(boolean copy) throws Throwable {
        final var game = initAndCreateGame();
        if (copy) { game.markAsSimulationCopy(); }
        final var player = game.getPlayers().get(1);
        final var brain = ((PlayerControllerAi) player.getController()).getAi();
        final var card = addCardToZone("Archivist", player, ZoneType.Battlefield);
        final var ability = Mockito.spy(card.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        ability.setActivatingPlayer(player);
        final var activity = brain.observeBenchmarkSearch();
        activity.measureMainScans();
        final var method = AiController.class.getDeclaredMethod("collectMainPlays",
                List.class, FlatMonteCarloPicker.Config.class, List.class);
        method.setAccessible(true);
        final var caller = Thread.currentThread();
        final var cancelled = new CountDownLatch(1);
        Mockito.doThrow(new IllegalStateException("worker failed")).doAnswer(call -> {
            caller.interrupt();
            try { new CountDownLatch(1).await(5, TimeUnit.SECONDS); }
            catch (InterruptedException expected) { cancelled.countDown(); }
            return false;
        }).doReturn(false).when(ability).canPlay();
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                final var before = brain.copiedChoiceSignals();
                Assert.assertEquals(method.invoke(brain, new ArrayList<>(List.of(ability)),
                        new FlatMonteCarloPicker.Config(), new ArrayList<>()), List.of());
                final String outcome = List.of("error", "interrupted", "exhausted").get(attempt);
                Assert.assertEquals(activity.drainMainScans(), copy ? Map.of() : Map.of("entries", 1L, outcome, 1L));
                Assert.assertEquals(brain.copiedChoiceSignals().since(before),
                        new AiController.CopiedChoiceSignals(0, 0, 0, copy && attempt == 0 ? 1 : 0, copy && attempt == 1 ? 1 : 0));
                if (attempt == 1) { Assert.assertEquals(cancelled.getCount(), 0L); }
            }
        } finally {
            game.closeEventObservations();
        }
    }

    @DataProvider
    public Object[][] cancellation() { return new Object[][] {{false}, {true}}; }

    @Test(dataProvider = "cancellation", groups = {"UnitTest", "fast"})
    public void nativeCancellationDistinguishesCooperativeExitFromLateSharedAbilityCleanup(
            boolean ignoresCancellation) throws Throwable {
        if (ignoresCancellation && Runtime.version().feature() < 20) {
            throw new SkipException("This late-worker reproduction requires unsupported Thread.stop (JDK 20+)");
        }
        exerciseTimedNativeEvaluation(ignoresCancellation);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void copiedControllerCountsAnActualTimedOutWait() throws Throwable {
        exerciseTimedNativeEvaluation(false, true);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void copiedPriorityExpiryIsSeparateFromWorkerCompletion() {
        final var game = initAndCreateGame();
        game.markAsSimulationCopy();
        final var player = game.getPlayers().get(1);
        final var brain = Mockito.spy(((PlayerControllerAi) player.getController()).getAi());
        Mockito.doAnswer(call -> { AITimeoutTracker.check(); return false; }).when(brain).usesFullSimulation();
        final Object limit = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        try {
            Assert.assertNull(brain.chooseSpellAbilityToPlay());
            Assert.assertEquals(brain.copiedChoiceSignals().priorityExpiries(), 1L);
            Assert.assertEquals(brain.copiedWorkerTimeouts(), 0L);
            Assert.assertEquals(brain.copiedChoiceSignals().workerExpiries(), 0L);
        } finally {
            AITimeoutTracker.disarm(limit);
            game.closeEventObservations();
        }
    }

    void exerciseTimedNativeEvaluation(boolean ignoresCancellation) throws Throwable {
        exerciseTimedNativeEvaluation(ignoresCancellation, false);
    }

    private void exerciseTimedNativeEvaluation(boolean ignoresCancellation, boolean simulationCopy) throws Throwable {
        final var game = initAndCreateGame();
        if (simulationCopy) { game.markAsSimulationCopy(); }
        final var player = game.getPlayers().get(1);
        final var owner = (PlayerControllerAi) player.getController();
        owner.getAi().setFlatMonteCarloOverride(false);
        game.AI_TIMEOUT = 1;
        final var card = addCardToZone("Archivist", player, ZoneType.Battlefield);
        final var ability = Mockito.spy(card.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        ability.setActivatingPlayer(player);
        card.addSpellAbility(ability);
        Assert.assertTrue(card.getSpellAbilities().stream().anyMatch(a -> a == ability));
        // The actual native evaluation finally clears this state. The controlled
        // collaborator only blocks/returns false; it never performs the late write.
        ability.setLastStateBattlefield(new CardCollection(card));
        final var original = ability.getLastStateBattlefield();
        final var entered = new CountDownLatch(1);
        final var cancelled = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var worker = new AtomicReference<Thread>();
        Mockito.doAnswer(call -> {
            worker.set(Thread.currentThread());
            entered.countDown();
            while (release.getCount() != 0) {
                try { release.await(); }
                catch (InterruptedException interruption) {
                    cancelled.countDown();
                    if (!ignoresCancellation) {
                        if (simulationCopy) {
                            Thread.currentThread().interrupt();
                            AITimeoutTracker.check();
                        }
                        return false;
                    }
                }
            }
            return false;
        }).when(ability).canPlay();
        final var activity = owner.getAi().observeBenchmarkSearch();
        activity.measureMainScans();
        final var method = AiController.class.getDeclaredMethod("collectMainPlays",
                List.class, FlatMonteCarloPicker.Config.class, List.class);
        method.setAccessible(true);
        try {
            Assert.assertFalse(game.isRecordingAiDecisions());
            final Object returned;
            try { returned = method.invoke(owner.getAi(), new ArrayList<>(List.of(ability)), new FlatMonteCarloPicker.Config(), new ArrayList<>()); }
            catch (InvocationTargetException failure) { throw failure.getCause(); }
            Assert.assertEquals(activity.drainMainScans(), simulationCopy ? Map.of() :
                    Map.of("entries", 1L, "timedOut", 1L));
            Assert.assertEquals(returned, List.of(), "Timed get failure uses the native empty fallback");
            Assert.assertEquals(owner.getAi().copiedWorkerTimeouts(), simulationCopy ? 1L : 0L,
                    "Only a timeout on the copied controller belongs to rollout evidence");
            Assert.assertEquals(entered.getCount(), 0L, "Actual evaluator was entered");
            Assert.assertTrue(cancelled.await(5, TimeUnit.SECONDS), "Future.cancel requested interruption");
            Assert.assertNotSame(worker.get(), Thread.currentThread());
            Assert.assertEquals(worker.get().getName(), "Game AI Eval");
            if (ignoresCancellation) {
                Assert.assertTrue(worker.get().isAlive(), "Native helper returned before worker termination");
                Assert.assertSame(ability.getLastStateBattlefield(), original,
                        "Native finally has not yet run on the game-owned ability");
                release.countDown();
                worker.get().join(5000);
                Assert.assertFalse(worker.get().isAlive());
                Assert.assertNull(ability.getLastStateBattlefield(),
                        "Real native finally mutated the shared ability after caller return");
            } else {
                Assert.assertFalse(worker.get().isAlive(), "Cooperative evaluation exits during the existing join");
                Assert.assertNull(ability.getLastStateBattlefield());
            }
            Assert.assertEquals(owner.getAi().copiedChoiceSignals().workerExpiries(), 0L,
                    "An expiry after cancellation must not be published as a partial return");
            Assert.assertTrue(activity.drainMainScans().isEmpty(), "Late completion cannot publish into the next interval");
            Mockito.verify(ability, Mockito.times(1)).canPlay();
            Assert.assertFalse(game.isRecordingAiDecisions());
            Assert.assertNull(game.getEventObservationFailure());
        } finally {
            release.countDown();
            if (worker.get() != null) { worker.get().join(5000); Assert.assertFalse(worker.get().isAlive()); }
            game.closeEventObservations();
        }
    }
}
