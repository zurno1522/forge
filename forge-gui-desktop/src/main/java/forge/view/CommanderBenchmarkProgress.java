package forge.view;

import forge.ai.AiController;
import forge.game.event.GameEventTurnBegan;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Best-effort observations from the original game thread, separate from child.jsonl. */
final class CommanderBenchmarkProgress implements AutoCloseable {
    private final String planDigest;
    private final String slot;
    private final Map<Integer, AiController.BenchmarkSearchActivity> activity;
    private BufferedWriter out;
    private long startNanos;
    private long writeNanos;

    CommanderBenchmarkProgress(Path output, String planDigest, String slot,
                               Map<Integer, AiController.BenchmarkSearchActivity> activity, boolean enabled) {
        this.planDigest = planDigest;
        this.slot = slot;
        this.activity = activity;
        if (enabled) {
            try {
                out = Files.newBufferedWriter(output.resolveSibling("progress.jsonl"), StandardOpenOption.CREATE_NEW);
            } catch (IOException | RuntimeException error) {
                disable(error);
            }
        }
    }

    void start(long now) {
        startNanos = now;
    }

    void turn(GameEventTurnBegan turn, Map<Long, Integer> playerSeats) {
        if (out == null) { return; }
        final long now = System.nanoTime();
        try {
            snapshot(now - startNanos, "TURN_BEGAN", turn.turnNumber(), playerSeats.get(turn.turnOwner().getId()));
            writeNanos += System.nanoTime() - now;
        } catch (IOException | RuntimeException error) {
            disable(error);
        }
    }

    void finish(long matchNanos) {
        if (out == null) { return; }
        try {
            snapshot(matchNanos, "MATCH_END", 0, 0);
        } catch (IOException | RuntimeException error) {
            disable(error);
        }
    }

    private void snapshot(long elapsed, String kind, int turn, int seat) throws IOException {
        final List<Map<String, Object>> rows = new ArrayList<>(activity.size());
        activity.forEach((id, counter) -> rows.add(Map.of("seat", id, "priorityCalls", counter.priorityCalls(),
                "search", counter.snapshot())));
        SimulationTraceWriter.appendJson(out, Map.of(
                "version", "COMMANDER_PROGRESS_V1", "planDigest", planDigest, "id", slot,
                "kind", kind, "turn", turn, "seat", seat, "elapsedNanos", elapsed,
                "priorWriteNanos", writeNanos, "activity", rows));
        out.newLine();
        out.flush();
    }

    private void disable(Exception error) {
        System.err.println("Commander progress recording stopped: " + error);
        close();
    }

    @Override
    public void close() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException | RuntimeException error) {
                System.err.println("Commander progress close failed: " + error);
            } finally {
                out = null;
            }
        }
    }
}
