package forge.view;

import forge.game.Game;
import forge.game.event.EventEmissionObserver;
import forge.game.event.GameEventGameRestarted;
import forge.game.event.GameEventTurnPhase;
import forge.game.player.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

/** One disposable original-game recording. No observer, clock, or output in the stock build. */
public final class TurnCapture implements AutoCloseable {
    private static final ThreadLocal<TurnCapture> ACTIVE = new ThreadLocal<>();
    private record Edge(int turn, int sequence, long nanos, String kind, String name, int seat) {}

    private final Game game;
    private final CommanderBenchmarkProgress progress;
    private final Map<Long, Integer> seats;
    private final EventEmissionObserver.Subscription phases;
    private final Edge[] edges;
    private final long thread = Thread.currentThread().getId();
    private final int[] actors = new int[2];
    private long origin;
    private int size, number, sequence, depth, planner, fallback;
    private boolean started, finished, invalid;

    TurnCapture(Game game, CommanderBenchmarkProgress progress, Map<Long, Integer> seats, int capacity) {
        if (ACTIVE.get() != null || game.isSimulationCopy()) {
            throw new IllegalStateException("expected one original game");
        }
        this.game = game;
        this.progress = progress;
        this.seats = Map.copyOf(seats);
        edges = new Edge[capacity];
        phases = game.observeEventEmission(event -> {
            if (ACTIVE.get() != this) { return; }
            if (event instanceof GameEventGameRestarted) { invalid = true; }
            if (event instanceof GameEventTurnPhase phase && number > 0) {
                add(System.nanoTime() - origin, "phase", phase.phase().name(), 0);
            }
        });
        ACTIVE.set(this);
    }

    private void add(long elapsed, String kind, String name, int seat) {
        if (invalid || finished || !started || size == edges.length) {
            invalid = true;
            return;
        }
        edges[size++] = new Edge(number, sequence++, elapsed, kind, name, seat);
    }

    static void start(CommanderBenchmarkProgress writer, long now) {
        var c = ACTIVE.get();
        if (c == null || c.progress != writer) { return; }
        if (c.started) { c.invalid = true; }
        c.origin = now;
        c.started = true;
    }

    static void turn(CommanderBenchmarkProgress writer, int turn, long elapsed) {
        var c = ACTIVE.get();
        if (c == null || c.progress != writer) { return; }
        if (turn != c.number + 1 || c.depth != 0) { c.invalid = true; }
        if (c.number > 0) { c.add(elapsed, "end", "-", 0); }
        c.number = turn;
        c.sequence = 0;
        c.add(elapsed, "start", "-", 0);
    }

    static void finish(CommanderBenchmarkProgress writer, long elapsed) {
        var c = ACTIVE.get();
        if (c == null || c.progress != writer) { return; }
        if (c.depth != 0 || c.number == 0) { c.invalid = true; }
        c.add(elapsed, "end", "-", 0);
        c.finished = true;
    }

    public static void enter(Game game, String action, Player player) {
        var c = ACTIVE.get();
        if (c == null || game != c.game || c.invalid) { return; }
        if (c.depth == c.actors.length || c.number == 0) { c.invalid = true; return; }
        int seat = player == null ? 0 : c.seats.getOrDefault(player.getId(), -1);
        c.actors[c.depth++] = seat;
        c.add(System.nanoTime() - c.origin, "enter", action, seat);
    }

    public static void leave(Game game, String action, boolean returned) {
        var c = ACTIVE.get();
        if (c == null || game != c.game || c.invalid) { return; }
        if (!returned || c.depth == 0) { c.invalid = true; return; }
        c.add(System.nanoTime() - c.origin, "exit", action, c.actors[--c.depth]);
    }

    public static boolean question(Game game, boolean planning, boolean answer) {
        var c = ACTIVE.get();
        if (c != null && game == c.game && !c.invalid) {
            if (planning) { c.planner++; } else { c.fallback++; }
        }
        return answer;
    }

    static TurnCapture operations(Game game, CommanderBenchmarkProgress progress, Map<Long, Integer> seats) {
        return new TurnCapture(game, progress, seats, 32768);
    }

    private static String digest(Path file) throws IOException {
        try {
            var hash = java.security.MessageDigest.getInstance("SHA-256");
            try (var input = new java.security.DigestInputStream(Files.newInputStream(file), hash)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return java.util.HexFormat.of().formatHex(hash.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    void writeBound(Path output) throws IOException {
        var path = output.resolveSibling("edges.txt");
        write(path);
        String binding = digest(output) + " " + digest(output.resolveSibling("progress.jsonl"))
                + " " + digest(path) + "\n";
        Files.writeString(output.resolveSibling("edges.sha256"), binding, StandardOpenOption.CREATE_NEW);
    }

    void write(Path path) throws IOException {
        if (invalid || !finished || game.getEventObservationFailure() != null || ACTIVE.get() != this) {
            throw new IllegalStateException("incomplete turn capture");
        }
        try (var out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
            out.write("CAPTURE " + game.getId() + " " + thread + " " + size + " " + planner + " " + fallback + "\n");
            for (int i = 0; i < size; i++) {
                var e = edges[i];
                out.write(e.turn + " " + e.sequence + " " + e.nanos + " " + e.kind + " " + e.name + " " + e.seat + "\n");
            }
        }
    }

    @Override public void close() {
        if (ACTIVE.get() != this) { throw new IllegalStateException("wrong capture owner"); }
        ACTIVE.remove();
        phases.close();
    }
}
