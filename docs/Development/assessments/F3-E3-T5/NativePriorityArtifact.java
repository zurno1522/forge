package forge.view;

import forge.ai.AITest;
import forge.ai.AiCardMemory;
import forge.ai.AiController;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.event.GameEventGameFinished;
import forge.game.event.GameEventGameStarted;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Controlled native boundaries; administrative draws/timeouts are not wall-clock timeout evidence. */
public final class NativePriorityArtifact extends AITest {
    public static void main(String[] args) throws Exception { new NativePriorityArtifact().run(Path.of(args[0])); }
    private void set(Object object, Class<?> type, String name, Object value) throws Exception {
        final var field = type.getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }
    private Object get(Object object, Class<?> type, String name) throws Exception {
        final var field = type.getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }
    private AITimeoutTracker.Expired expired() {
        final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        try { return org.testng.Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); }
        finally { AITimeoutTracker.disarm(token); }
    }
    private void run(Path root) throws Exception {
        initializeModel();
        for (final String kind : new String[] {"wait", "outer-expiry", "native-error", "budget-prefix", "unsupported", "observation-expiry", "evaluation-error", "evaluation-expiry"}) {
            final Path folder = root.resolve(kind); Files.createDirectories(folder);
            final Game game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
            final var ai = (PlayerControllerAi) p.getController();
            final boolean evaluation = kind.startsWith("evaluation-");
            final AiController brain = evaluation ? org.mockito.Mockito.spy(ai.getAi()) : ai.getAi();
            if (evaluation) { set(ai, PlayerControllerAi.class, "brains", brain); }
            for (final var participant : game.getMatch().getPlayers()) { participant.getDeck().setName("Native reactive diagnostic " + kind); }
            for (final var player : game.getPlayers()) { fillLibrary(player, 20); }
            final boolean prefix = kind.equals("budget-prefix"); brain.setFlatMonteCarloOverride(!prefix && !evaluation);
            game.getPhaseHandler().devModeSet(prefix || evaluation ? PhaseType.END_OF_TURN : PhaseType.UPKEEP, prefix || evaluation ? other : p);
            game.getPhaseHandler().setPriority(p);
            if (prefix) {
                addCardToZone("Mountain", p, ZoneType.Battlefield); addCardToZone("Mountain", p, ZoneType.Battlefield);
                addCardToZone("Lightning Bolt", p, ZoneType.Hand); other.setLife(3, null);
            }
            final var fault = kind.equals("native-error") || kind.equals("evaluation-error") ? new IllegalStateException("controlled native policy error") : expired();
            if (evaluation) {
                final var card = addCardToZone("Archivist", p, ZoneType.Battlefield); card.setSickness(false);
                org.mockito.Mockito.doThrow(fault).when(brain).canPlaySa(org.mockito.Mockito.any());
            }
            if (kind.equals("outer-expiry") || kind.equals("native-error")) {
                final var memory = org.mockito.Mockito.spy(brain.getCardMemory()); set(brain, AiController.class, "memory", memory);
                org.mockito.Mockito.doThrow(fault).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
            } else if (prefix) {
                final var memory = org.mockito.Mockito.spy(brain.getCardMemory()); set(brain, AiController.class, "memory", memory);
                org.mockito.Mockito.doAnswer(call -> {
                    final Object state = get(ai, PlayerControllerAi.class, "inputContextState");
                    ((AtomicLong) get(state, state.getClass(), "remaining")).set(6);
                    return call.callRealMethod();
                }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
            } else if (kind.equals("observation-expiry")) {
                final var stack = org.mockito.Mockito.spy(game.getStack()); set(game, Game.class, "stack", stack); final AtomicInteger probes = new AtomicInteger();
                org.mockito.Mockito.doAnswer(call -> { if (probes.incrementAndGet() == 1) { throw fault; } return call.callRealMethod(); }).when(stack).isEmpty();
            }
            try (var run = SimulationTraceRun.open(folder.resolve("full.jsonl").toString(), folder.resolve("decisions.jsonl").toString(),
                    game.getRules(), game.getMatch().getPlayers(), "GAMES", 1, null, null, null, 51L, prefix || evaluation ? "HEURISTIC" : "FLAT_MC")) {
                final var collector = run.beginGame(game, null, null, null);
                game.fireEvent(new GameEventShuffle(p.getView())); game.fireEvent(new GameEventGameStarted(game.getRules().getGameType(), p, game.getPlayers()));
                final var phase = game.getPhaseHandler();
                final var request = new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, game,
                        kind.equals("unsupported") ? null : phase, p, phase.getPlayerTurn(), phase.getPhase());
                Throwable nativeFailure = null;
                try {
                    final var result = ai.chooseSpellAbilityToPlayWithContext(request);
                    if (prefix) { if (result == null || result.size() != 1 || !ai.playChosenSpellAbility(result.get(0))) { throw new AssertionError("Expected actual native spell execution"); } }
                    else if (result != null) { throw new AssertionError("Expected actual null return"); }
                } catch (RuntimeException failure) {
                    if (!kind.equals("native-error") || failure != fault) { throw failure; } nativeFailure = failure;
                }
                if (kind.equals("native-error") && nativeFailure == null) { throw new AssertionError("Native exception was replaced/swallowed"); }
                if (kind.equals("observation-expiry") && game.getEventObservationFailure() != fault) { throw new AssertionError("Missing observer health failure"); }
                SimulateMatch.finishAsDraw(game); game.fireEvent(new GameEventGameFinished());
                if (kind.equals("observation-expiry")) {
                    final var failure = org.testng.Assert.expectThrows(SimulationTraceRun.TraceFailure.class, () -> run.finishGame(collector, "NORMAL", null));
                    if (failure.getCause().getCause() != fault) { throw new AssertionError("Wrong primary observation failure"); }
                    run.finishAborted();
                } else { run.finishGame(collector, nativeFailure == null ? "TIMEOUT" : "EXCEPTION", nativeFailure); run.finishNormal(); }
            } finally { game.closeEventObservations(); }
            System.out.println("Native fixture completed: " + kind);
        }
    }
}
