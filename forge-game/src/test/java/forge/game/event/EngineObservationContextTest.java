package forge.game.event;

import com.google.common.eventbus.Subscribe;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.util.Lang;
import forge.util.Localizer;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Exercises the real Game observer/EventBus boundary without card policy or GUI setup. */
public class EngineObservationContextTest {
    @BeforeClass
    public void initializeLanguage() {
        Localizer.getInstance().initialize("en-US", "../forge-gui/res/languages/");
        Lang.createInstance("en-US");
    }

    private record ProbeEvent(String name) implements Event { }

    private record BorrowedContext(Object liveReference) implements EngineObservationContext {
        @Override public String toString() { throw new AssertionError("Context must not be formatted"); }
    }

    public static final class BusReceiver {
        private final Consumer<Object> receive;
        BusReceiver(Consumer<Object> receive) { this.receive = receive; }
        @Subscribe public void receive(Object value) { receive.accept(value); }
    }

    private static Game game() {
        // This unit needs actual Game dispatch and lifecycle, not players or card evaluation.
        final GameRules rules = new GameRules(GameType.Constructed);
        return new Game(List.of(), rules, new Match(rules, List.of(), "Observation boundary"));
    }

    @DataProvider
    public Object[][] routes() {
        return new Object[][] { { "PLAIN" }, { "CONTEXT" }, { "CONTEXT_ONLY" } };
    }

    private static void emit(Game game, String route, Event event, EngineObservationContext context) {
        switch (route) {
            case "PLAIN" -> game.fireEvent(event);
            case "CONTEXT" -> game.fireEvent(event, context);
            case "CONTEXT_ONLY" -> game.observeEngine(context);
            default -> throw new AssertionError(route);
        }
    }

    @Test
    public void preservesPlainContextualAndLegacyDispatchBeforeOriginalBusDelivery() {
        final Game game = game();
        final List<String> order = new ArrayList<>();
        final List<Object> bus = new ArrayList<>();
        final BorrowedContext context = new BorrowedContext(game);
        game.observeEventEmission(event -> order.add("legacy:" + ((ProbeEvent) event).name()));
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { order.add("plain:" + ((ProbeEvent) event).name()); }
            @Override public void capture(Event event, EngineObservationContext actual) {
                Assert.assertSame(actual, context);
                order.add("context:" + ((ProbeEvent) event).name());
            }
            @Override public void captureObservation(EngineObservationContext actual) {
                Assert.assertSame(actual, context);
                order.add("fact");
            }
        });
        game.subscribeToEvents(new BusReceiver(event -> {
            bus.add(event);
            order.add("bus:" + ((ProbeEvent) event).name());
        }));
        final ProbeEvent first = new ProbeEvent("first"), second = new ProbeEvent("second"), third = new ProbeEvent("third");

        game.fireEvent(first);
        game.fireEvent(second, context);
        game.observeEngine(context);
        game.fireEvent(third, null);
        game.observeEngine(null);

        Assert.assertEquals(order, List.of("legacy:first", "plain:first", "bus:first",
                "legacy:second", "context:second", "bus:second", "fact",
                "legacy:third", "plain:third", "bus:third"));
        Assert.assertEquals(bus.size(), 3);
        Assert.assertSame(bus.get(0), first);
        Assert.assertSame(bus.get(1), second);
        Assert.assertSame(bus.get(2), third);
        Assert.assertNull(game.getEventObservationFailure());
        game.closeEventObservations();
    }

    @Test(dataProvider = "routes")
    public void isolatesRuntimeFailureRemovesObserverAndPreservesFirstHealthError(String route) {
        final Game game = game();
        final RuntimeException failure = new IllegalStateException("capture"), closeFailure = new IllegalArgumentException("close");
        final AtomicInteger failedCalls = new AtomicInteger(), closes = new AtomicInteger(), healthyCalls = new AtomicInteger();
        final List<Object> bus = new ArrayList<>();
        game.subscribeToEvents(new BusReceiver(bus::add));
        game.observeEventEmission(new EventEmissionObserver() {
            private void fail() { failedCalls.incrementAndGet(); throw failure; }
            @Override public void capture(Event event) { fail(); }
            @Override public void captureObservation(EngineObservationContext context) { fail(); }
            @Override public void close() { closes.incrementAndGet(); throw closeFailure; }
        });
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { healthyCalls.incrementAndGet(); }
            @Override public void captureObservation(EngineObservationContext context) { healthyCalls.incrementAndGet(); }
        });
        final ProbeEvent event = new ProbeEvent("observed"), after = new ProbeEvent("after");

        emit(game, route, event, new BorrowedContext(game));
        game.fireEvent(after);
        game.recordEventObservationFailure(new IllegalStateException("later"));
        game.closeEventObservations();

        Assert.assertEquals(failedCalls.get(), 1, "Failed observer was invoked after removal");
        Assert.assertEquals(closes.get(), 1, "Failed observer was closed twice");
        Assert.assertEquals(healthyCalls.get(), 2, "Failure suppressed another observer");
        Assert.assertSame(game.getEventObservationFailure(), failure);
        Assert.assertEquals(failure.getSuppressed().length, 1);
        Assert.assertSame(failure.getSuppressed()[0], closeFailure);
        Assert.assertEquals(bus.size(), route.equals("CONTEXT_ONLY") ? 1 : 2);
        Assert.assertSame(bus.get(bus.size() - 1), after);
        if (!route.equals("CONTEXT_ONLY")) { Assert.assertSame(bus.get(0), event); }
    }

    @Test
    public void doesNotSelfSuppressWhenCloseRethrowsTheCaptureFailure() {
        final Game game = game();
        final RuntimeException failure = new IllegalStateException("same object");
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { throw failure; }
            @Override public void close() { throw failure; }
        });

        game.fireEvent(new ProbeEvent("failure"), new BorrowedContext(game));

        Assert.assertSame(game.getEventObservationFailure(), failure);
        Assert.assertEquals(failure.getSuppressed().length, 0);
        game.closeEventObservations();
    }

    @Test(dataProvider = "routes")
    public void preservesExistingErrorPropagationRatherThanTurningItIntoRuntimeHealth(String route) {
        final Game game = game();
        final AssertionError failure = new AssertionError("observer error");
        final List<Object> bus = new ArrayList<>();
        game.subscribeToEvents(new BusReceiver(bus::add));
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { throw failure; }
            @Override public void captureObservation(EngineObservationContext context) { throw failure; }
        });

        final AssertionError actual = Assert.expectThrows(AssertionError.class,
                () -> emit(game, route, new ProbeEvent("error"), new BorrowedContext(game)));

        Assert.assertSame(actual, failure);
        Assert.assertTrue(bus.isEmpty(), "EventBus dispatch continued after the propagated Error");
        Assert.assertNull(game.getEventObservationFailure());
        game.closeEventObservations();
    }

    @Test
    public void subscriptionAndAuthoritativeCloseFenceBothPathsWithoutClosingTheRulesBus() {
        final Game game = game();
        final AtomicInteger removedCalls = new AtomicInteger(), activeCalls = new AtomicInteger(), closes = new AtomicInteger();
        final List<Object> bus = new ArrayList<>();
        game.subscribeToEvents(new BusReceiver(bus::add));
        final EventEmissionObserver.Subscription removed = game.observeEventEmission(event -> removedCalls.incrementAndGet());
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { activeCalls.incrementAndGet(); }
            @Override public void captureObservation(EngineObservationContext context) { activeCalls.incrementAndGet(); }
            @Override public void close() { closes.incrementAndGet(); }
        });
        final BorrowedContext context = new BorrowedContext(game);
        removed.close();
        game.fireEvent(new ProbeEvent("before"), context);
        game.observeEngine(context);
        game.closeEventObservations();
        game.closeEventObservations();
        game.observeEventEmission(event -> { throw new AssertionError("Registration after close became live"); });
        final ProbeEvent after = new ProbeEvent("after");
        game.fireEvent(after, context);
        game.observeEngine(context);
        removed.close();

        Assert.assertEquals(removedCalls.get(), 0);
        Assert.assertEquals(activeCalls.get(), 2);
        Assert.assertEquals(closes.get(), 1);
        Assert.assertEquals(bus.size(), 2);
        Assert.assertSame(bus.get(1), after);
        Assert.assertNull(game.getEventObservationFailure());
    }

    @Test
    public void doesNotPassBorrowedContextToDeferredUiDelivery() {
        final Game game = game();
        final List<Runnable> queued = new ArrayList<>();
        final List<Object> delivered = new ArrayList<>();
        game.subscribeToEvents(new BusReceiver(value -> queued.add(() -> delivered.add(value))));
        final BorrowedContext context = new BorrowedContext(game);
        final ProbeEvent event = new ProbeEvent("ui");

        game.fireEvent(event, context);
        game.observeEngine(context);
        game.closeEventObservations();
        Assert.assertTrue(delivered.isEmpty());
        Assert.assertEquals(queued.size(), 1, "Context or extra event escaped to the UI queue");
        queued.forEach(Runnable::run);

        Assert.assertEquals(delivered.size(), 1);
        Assert.assertSame(delivered.get(0), event);
    }

    @Test
    public void observersAndRetirementRemainLocalToTheirGame() {
        final Game original = game(), copy = game();
        copy.markAsSimulationCopy();
        final AtomicInteger originalCalls = new AtomicInteger(), copyCalls = new AtomicInteger();
        original.observeEventEmission(event -> originalCalls.incrementAndGet());
        copy.observeEventEmission(event -> copyCalls.incrementAndGet());

        copy.fireEvent(new ProbeEvent("copy"), new BorrowedContext(copy));
        copy.observeEngine(new BorrowedContext(copy));
        copy.closeEventObservations();
        original.fireEvent(new ProbeEvent("original"), new BorrowedContext(original));

        Assert.assertEquals(originalCalls.get(), 1);
        Assert.assertEquals(copyCalls.get(), 1);
        Assert.assertNull(original.getEventObservationFailure());
        original.closeEventObservations();
    }
}
