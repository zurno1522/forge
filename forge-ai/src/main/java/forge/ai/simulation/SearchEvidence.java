package forge.ai.simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded diagnostic trace of completed attempts. Indices belong to this picker invocation only. */
final class SearchEvidence {
    private static final int MAX_ATTEMPTS = 256;

    /** Clock readings relative to the attempt, retaining neither the controller nor the card. */
    static final class Boundaries {
        private static final int MAX_CHECKS = 256;
        private final long start;
        private final List<Map<String, Object>> checks = new ArrayList<>();
        private boolean truncated;
        long workerTimeouts;

        Boundaries(long start) { this.start = start; }

        void add(RolloutGuard.Site site, long now) {
            if (checks.size() == MAX_CHECKS) {
                truncated = true;
                return;
            }
            checks.add(Map.of("site", site, "offsetNanos", now - start, "workerTimeouts", workerTimeouts));
            workerTimeouts = 0;
        }
    }

    /** Counts only explicit follow-ups in playOut and playOutResponding, including opponent loops. */
    static final class Work {
        final long startOffsetNanos;
        int loops, choices, passes, submissions;
        boolean guarded;
        Boundaries boundaries;
        List<Map<String, Long>> copiedChoices;
        String failure;
        RolloutGuard.Site stopSite;

        Work(long startOffsetNanos) { this.startOffsetNanos = startOffsetNanos; }

        Map<String, Object> snapshot() {
            final Map<String, Object> row = Map.of("startOffsetNanos", startOffsetNanos, "loops", loops,
                    "choices", choices, "passes", passes, "submissions", submissions);
            if (copiedChoices != null) {
                final var measured = new LinkedHashMap<>(row);
                measured.put("copiedChoices", List.copyOf(copiedChoices));
                if (failure != null) { measured.put("failure", failure); }
                return measured;
            }
            if (!guarded) { return row; }
            final var extended = new LinkedHashMap<>(row);
            extended.put("stopSite", stopSite);
            if (boundaries != null) {
                extended.put("checks", List.copyOf(boundaries.checks));
                extended.put("checksTruncated", boundaries.truncated);
            }
            return extended;
        }
    }

    private record Attempt(int round, int candidate, long nanos, boolean scored, Work work) {
        Map<String, Object> snapshot() {
            final Map<String, Object> row = Map.of("round", round, "candidate", candidate, "nanos", nanos, "scored", scored);
            if (work == null) { return row; }
            final var result = new LinkedHashMap<>(row);
            result.put("work", work.snapshot());
            return result;
        }
    }

    Integer candidates, playCap;
    private final List<Attempt> attempts = new ArrayList<>();
    private Integer selected;
    private final List<Integer> pruned = new ArrayList<>();
    private boolean truncated;

    private final boolean measureWork;
    private final boolean operations;
    boolean measureCopiedChoices;

    SearchEvidence(boolean measureWork, boolean operations) {
        this.measureWork = measureWork;
        this.operations = operations;
    }

    Work begin(long offset, long start) {
        if (!measureWork || attempts.size() == MAX_ATTEMPTS) { return null; }
        Work work = new Work(offset);
        if (measureCopiedChoices) { work.copiedChoices = new ArrayList<>(); }
        if (operations) { work.boundaries = new Boundaries(start); }
        return work;
    }

    void record(int round, int candidate, long nanos, boolean scored, Work work) {
        if (attempts.size() == MAX_ATTEMPTS) {
            truncated = true;
            return;
        }
        attempts.add(new Attempt(round, candidate, nanos, scored, work));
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
