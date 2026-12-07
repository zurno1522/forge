package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual permission transitions around captured epochs and precharged detached identity reads. */
public class AiPriorityPermissionIntegrationTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiPriorityCapture capture, SpellAbility ability) { }
    private Fixture fixture(boolean capture) {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture(); game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        for (var player : game.getPlayers()) { fillLibrary(player, 20); }
        final var ability = addCardToZone("Lightning Bolt", p, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(p); game.setRecordAiDecisions(true);
        return new Fixture(game, p, other, owner, capture ? AiPriorityCapture.begin(owner, request(game, p), null) : null, ability);
    }
    private PriorityDecisionRequest request(Game game, Player p) {
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game, game.getPhaseHandler(), p, game.getPhaseHandler().getPlayerTurn(), game.getPhaseHandler().getPhase());
    }
    private void revoke(Fixture f, String kind) {
        switch (kind) {
            case "OFF" -> f.game.setRecordAiDecisions(false);
            case "REENABLE" -> { f.game.setRecordAiDecisions(false); f.game.setRecordAiDecisions(true); }
            case "COPY" -> f.game.markAsSimulationCopy();
            case "CONTROL" -> { f.p.addController(11L, f.other, f.other.getController(), false); f.p.removeController(11L, false); }
            case "BASE" -> { final var old = f.p.getController(); f.p.dangerouslySetController(f.other.getController()); f.p.dangerouslySetController(old); }
            case "CLOSE" -> f.game.closeEventObservations();
            default -> throw new AssertionError(kind);
        }
    }
    private void close(Fixture f) { if (f.capture != null) { f.capture.retire(); } f.game.closeEventObservations(); f.owner.getAi().retireRecordedActions(); }

    @DataProvider public Object[][] transitions() { return new Object[][] {{"OFF"}, {"REENABLE"}, {"COPY"}, {"CONTROL"}, {"BASE"}, {"CLOSE"}}; }
    @Test(dataProvider = "transitions", groups = {"UnitTest", "fast"})
    public void blockedIdentityReadCannotReachTheHostCommitOrHealthAfterActualRevocation(String kind) throws Exception {
        final var f = fixture(true); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final Object result = new Object();
        Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); return call.callRealMethod(); }).when(spy).getId();
        final var task = new FutureTask<>(() -> { bank.sink.enterWorker(); Assert.assertNull(bank.sink.beginAssessment(spy)); bank.sink.returned(); return result; });
        final var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(task); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); revoke(f, kind); Assert.assertFalse(f.capture.open()); release.countDown();
            Assert.assertSame(task.get(5, TimeUnit.SECONDS), result); Mockito.verify(spy, Mockito.never()).getHostCard();
            final var drain = pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
            Assert.assertEquals(drain.rows(), List.of()); Assert.assertEquals(drain.scalarReason(), "CLOSED"); Assert.assertFalse(drain.observationFailed());
            Assert.assertEquals(pool.snapshot().get("reason"), "CLOSED"); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); executor.shutdownNow(); pool.close(); close(f); }
    }

    @DataProvider public Object[][] lateCutoffs() { return new Object[][] {{"REENABLE"}, {"SCALAR_CUTOFF"}}; }
    @Test(dataProvider = "lateCutoffs", groups = {"UnitTest", "fast"})
    public void lateOptionalFailureAfterPermissionOrScalarCutoffIsDiscardedInsteadOfReported(String kind) throws Exception {
        final var f = fixture(true); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        Mockito.doAnswer(call -> { entered.countDown(); Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); throw new IllegalStateException("late identity"); }).when(spy).getId();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var future = executor.submit(() -> { bank.sink.enterWorker(); return bank.sink.beginAssessment(spy); });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS));
            if ("SCALAR_CUTOFF".equals(kind)) { bank.sink.stopScalarReads(); } else { revoke(f, kind); }
            release.countDown(); Assert.assertNull(future.get(5, TimeUnit.SECONDS));
            final var drain = pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
            Assert.assertFalse(drain.observationFailed()); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { release.countDown(); executor.shutdownNow(); pool.close(); close(f); }
    }

    @DataProvider public Object[][] restored() { return new Object[][] {{"REENABLE"}, {"CONTROL"}}; }
    @Test(dataProvider = "restored", groups = {"UnitTest", "fast"})
    public void nativeCallbackStillRunsOnceButOldEpochCannotPublishAndNewQuestionKeepsItsOriginalTicketSequence(String kind) throws Exception {
        final var f = fixture(false); f.game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, f.p); f.owner.getAi().setFlatMonteCarloOverride(true);
        final var brain = f.owner.getAi(); final var memory = Mockito.spy(brain.getCardMemory()); final var field = AiController.class.getDeclaredField("memory"); field.setAccessible(true); field.set(brain, memory);
        final var callbacks = new AtomicInteger(); Mockito.doAnswer(call -> { if (callbacks.incrementAndGet() == 1) { revoke(f, kind); } return call.callRealMethod(); }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        final List<Map<String, Object>> parents = new ArrayList<>(); f.game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        try {
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f.game, f.p))); Assert.assertTrue(parents.isEmpty()); Assert.assertEquals(callbacks.get(), 1);
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f.game, f.p))); Assert.assertEquals(callbacks.get(), 2); Assert.assertEquals(parents.size(), 1);
            Assert.assertEquals(((Map<?, ?>) parents.get(0).get("admission")).get("ordinal"), 2L); Assert.assertEquals(parents.get(0).get("passCause"), "WAIT_FOR_MAIN"); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void observedScalarInterruptionCannotResumeAfterNativeCodeClearsItsFlagAndTerminalFactsStayIndependent() throws Exception {
        final var f = fixture(true); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability); final Object result = new Object();
        final var executor = Executors.newSingleThreadExecutor();
        try {
            final var future = executor.submit(() -> { bank.sink.enterWorker(); Thread.currentThread().interrupt(); Assert.assertNull(bank.sink.beginAssessment(spy)); Thread.interrupted();
                Assert.assertNull(bank.sink.beginAssessment(spy)); bank.sink.returned(); return result; });
            Assert.assertSame(future.get(5, TimeUnit.SECONDS), result); Mockito.verifyNoInteractions(spy);
            final var drain = pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
            Assert.assertEquals(drain.scalarReason(), "INTERRUPTED"); Assert.assertEquals(drain.workerOutcome(), AiPriorityWorkers.WorkerOutcome.RETURNED); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { executor.shutdownNow(); pool.close(); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void scalarCutoffKeepsEarlierFactsAndStillObservesNativeTerminalWithoutAnotherGetter() throws Exception {
        final var f = fixture(true); final var pool = AiPriorityWorkers.begin(f.capture, true); final var bank = pool.bank(true); final var spy = Mockito.spy(f.ability);
        final var ready = new CountDownLatch(1); final var resume = new CountDownLatch(1); final var executor = Executors.newSingleThreadExecutor();
        try {
            final var future = executor.submit(() -> { bank.sink.enterWorker(); Assert.assertTrue(bank.sink.beginAssessment(f.ability).finish(AiPlayDecision.CantPlayAi)); ready.countDown();
                Assert.assertTrue(resume.await(5, TimeUnit.SECONDS)); Assert.assertNull(bank.sink.beginAssessment(spy)); bank.sink.returned(); return 7; });
            Assert.assertTrue(ready.await(5, TimeUnit.SECONDS)); bank.sink.stopScalarReads(); resume.countDown(); Assert.assertEquals(future.get(5, TimeUnit.SECONDS), Integer.valueOf(7)); Mockito.verifyNoInteractions(spy);
            final var drain = pool.finish(bank, AiPriorityWorkers.GetOutcome.RETURNED, false, null, null, null, null);
            Assert.assertEquals(drain.rows().size(), 1); Assert.assertEquals(drain.scalarReason(), "CLOSED"); Assert.assertEquals(drain.workerOutcome(), AiPriorityWorkers.WorkerOutcome.RETURNED); Assert.assertFalse(drain.scalarComplete());
        } finally { resume.countDown(); executor.shutdownNow(); pool.close(); close(f); }
    }
}
