package forge.ai;

import forge.ai.simulation.GameCopier;
import forge.game.ObservationPermission;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.event.GameEventPlayerControl;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual engine permission owners and controller/copy lifecycle; capture integration is a later increment. */
public class AiObservationPermissionTest extends AITest {
    private Object field(Object value, String name) throws Exception { final var field = value.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(value); }

    @Test(groups = {"UnitTest", "fast"})
    public void tokenIsReadOnlyAndCannotReachItsOwnerOrAnEngineObject() {
        final var owner = new ObservationPermission.Owner(); final var token = owner.permission(); Assert.assertTrue(token.isOpen()); owner.close(); owner.close();
        Assert.assertFalse(token.isOpen()); Assert.assertSame(owner.permission(), token); Assert.assertFalse(ObservationPermission.closed().isOpen());
        for (var field : ObservationPermission.class.getDeclaredFields()) { if (!Modifier.isStatic(field.getModifiers())) { Assert.assertTrue(field.getType().isPrimitive()); } }
        Assert.assertEquals(java.util.Arrays.stream(ObservationPermission.class.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()) && !Modifier.isStatic(m.getModifiers())).map(java.lang.reflect.Method::getName).toList(), List.of("isOpen"));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void disabledAndUnconfiguredPlayIssuesNoOwnerOrAiInputStateThroughSetters() throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var controller = p.getController();
        game.setRecordAiDecisions(false); Assert.assertFalse(game.getObservationPermission().isOpen()); game.setRecordAiDecisions(false);
        p.dangerouslySetController(controller); p.removeController(999L, false); p.clearController();
        Assert.assertNull(field(game, "observationPermission")); Assert.assertNull(field(p, "observationControlPermission")); Assert.assertNull(field(controller, "inputContextState")); game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void disableReenableCreatesANewEpochWithoutReopeningOldTokensOrResettingIds() {
        final var game = initAndCreateGame(); game.setRecordAiDecisions(true); final var original = game.getObservationPermission(); final long sequence = game.nextAiDecisionSequence();
        game.setRecordAiDecisions(true); Assert.assertSame(game.getObservationPermission(), original); Assert.assertTrue(original.isOpen());
        game.setRecordAiDecisions(false); Assert.assertFalse(original.isOpen()); Assert.assertFalse(game.getObservationPermission().isOpen());
        game.setRecordAiDecisions(true); final var next = game.getObservationPermission(); Assert.assertTrue(next.isOpen()); Assert.assertNotSame(next, original); Assert.assertFalse(original.isOpen());
        Assert.assertEquals(game.nextAiDecisionSequence(), sequence + 1); game.closeEventObservations(); Assert.assertFalse(next.isOpen()); game.setRecordAiDecisions(true); Assert.assertFalse(game.getObservationPermission().isOpen());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void copyInvalidationDoesNotAffectTheOriginalGameOrPlayerTokens() {
        final var game = initAndCreateGame(); game.setRecordAiDecisions(true); final var original = game.getObservationPermission(); final var player = game.getPlayers().get(1); final var control = player.getObservationControlPermission();
        for (var p : game.getPlayers()) { fillLibrary(p, 20); }
        final var copy = new GameCopier(game).makeCopy(); Assert.assertTrue(copy.isSimulationCopy()); copy.setRecordAiDecisions(true); Assert.assertFalse(copy.getObservationPermission().isOpen());
        Assert.assertTrue(original.isOpen()); Assert.assertTrue(control.isOpen()); copy.closeEventObservations(); Assert.assertTrue(original.isOpen()); Assert.assertTrue(control.isOpen());
        game.markAsSimulationCopy(); Assert.assertFalse(original.isOpen()); game.setRecordAiDecisions(true); Assert.assertFalse(game.getObservationPermission().isOpen()); game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void closeRevokesBeforeCallbacksAndDoesNotHoldTheLifecycleLockAcrossThem() {
        final var game = initAndCreateGame(); game.setRecordAiDecisions(true); final var permission = game.getObservationPermission(); final var saw = new AtomicBoolean(); final var executor = Executors.newSingleThreadExecutor();
        game.observeEventEmission(new EventEmissionObserver() {
            public void capture(Event event) { }
            public void close() { try {
                Assert.assertFalse(permission.isOpen()); Assert.assertFalse(game.isRecordingAiDecisions());
                Assert.assertFalse(executor.submit(game::getObservationPermission).get(2, TimeUnit.SECONDS).isOpen()); saw.set(true);
            } catch (Exception failure) { throw new AssertionError(failure); } }
        });
        try { game.closeEventObservations(); Assert.assertTrue(saw.get()); } finally { executor.shutdownNow(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void eventSuppressedControlChangeAndRestoreInvalidateBeforeAnyCollectorCanObserve() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var master = game.getPlayers().get(0); final var original = p.getController();
        final var before = p.getObservationControlPermission(); final var events = new AtomicInteger(); game.observeEventEmission(e -> { if (e instanceof GameEventPlayerControl) { events.incrementAndGet(); } });
        p.addController(11L, master, master.getController(), false); Assert.assertFalse(before.isOpen()); Assert.assertSame(p.getController(), master.getController()); final var controlled = p.getObservationControlPermission();
        p.removeController(11L, false); Assert.assertFalse(controlled.isOpen()); Assert.assertSame(p.getController(), original); Assert.assertTrue(p.getObservationControlPermission().isOpen()); Assert.assertFalse(before.isOpen()); Assert.assertEquals(events.get(), 0); game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void noopsKeepPermissionWhileRealShadowedMapMutationConservativelyRevokesIt() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var master = game.getPlayers().get(0); final var controller = p.getController();
        final var initial = p.getObservationControlPermission(); p.removeController(999L, false); p.clearController(); p.dangerouslySetController(controller);
        Assert.assertSame(p.getObservationControlPermission(), initial); Assert.assertTrue(initial.isOpen());
        p.addController(11L, master, master.getController(), false); final var current = p.getObservationControlPermission();
        p.addController(11L, master, master.getController(), false); Assert.assertSame(p.getObservationControlPermission(), current); Assert.assertTrue(current.isOpen());
        p.addController(1L, p, controller, false); Assert.assertSame(p.getController(), master.getController()); Assert.assertFalse(current.isOpen());
        final var shadowed = p.getObservationControlPermission(); p.removeController(1L, false); Assert.assertSame(p.getController(), master.getController()); Assert.assertFalse(shadowed.isOpen()); game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void baseReplacementAndActualClearKeepNativeControllerAndEventOrder() {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0); final var original = p.getController();
        final var first = p.getObservationControlPermission(); p.dangerouslySetController(other.getController()); Assert.assertFalse(first.isOpen()); Assert.assertSame(p.getController(), other.getController());
        final var second = p.getObservationControlPermission(); p.dangerouslySetController(original); Assert.assertFalse(second.isOpen()); Assert.assertSame(p.getController(), original);
        final var order = new ArrayList<String>(); final ObservationPermission[] watched = {p.getObservationControlPermission()};
        game.observeEventEmission(e -> { if (e instanceof GameEventPlayerControl) { Assert.assertFalse(watched[0].isOpen()); order.add(p.getController() == original ? "ORIGINAL" : "CONTROLLED"); } });
        p.addController(2L, other, other.getController(), true); watched[0] = p.getObservationControlPermission(); p.clearController();
        Assert.assertEquals(order, List.of("CONTROLLED", "ORIGINAL")); Assert.assertSame(p.getController(), original); game.closeEventObservations();
    }
}
