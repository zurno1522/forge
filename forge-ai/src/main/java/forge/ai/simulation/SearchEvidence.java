package forge.ai.simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded diagnostic trace of completed attempts. Indices belong to this picker invocation only. */
final class SearchEvidence {
    private static final int MAX_ATTEMPTS = 256;

    private record Attempt(int round, int candidate, long nanos, boolean scored) {
        Map<String, Object> snapshot() {
            return Map.of("round", round, "candidate", candidate, "nanos", nanos, "scored", scored);
        }
    }

    Integer candidates, playCap;
    private final List<Attempt> attempts = new ArrayList<>();
    private Integer selected;
    private final List<Integer> pruned = new ArrayList<>();
    private boolean truncated;

    void record(int round, int candidate, long nanos, boolean scored) {
        if (attempts.size() == MAX_ATTEMPTS) {
            truncated = true;
            return;
        }
        attempts.add(new Attempt(round, candidate, nanos, scored));
    }

    void select(int index, boolean[] eliminated) {
        selected = index;
        if (!truncated) {
            for (int i = 0; i < eliminated.length; i++) {
                if (eliminated[i]) { pruned.add(i); }
            }
        }
    }

    Map<String, Object> snapshot() {
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("candidates", candidates);
        row.put("playCap", playCap);
        row.put("selected", selected);
        row.put("pruned", List.copyOf(pruned));
        row.put("truncated", truncated);
        row.put("attempts", attempts.stream().map(Attempt::snapshot).toList());
        return row;
    }
}
