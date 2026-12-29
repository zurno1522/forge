package forge.ai.simulation;

import java.util.LinkedHashMap;
import java.util.Map;

/** Optional diagnostics for a single original-controller search. No game objects or labels retained. */
public final class PickerTiming {
    final RolloutTiming stages;
    final SearchEvidence evidence;
    private FlatMonteCarloPicker.Mode mode;
    private long requestedNanos;
    FlatMonteCarloPicker.TurnClock turnClock;
    private long chargedNanos;
    Long buildNanos, budgetNanos, limitNanos, firstNanos, checkNanos;
    Long firstLimitNanos;
    String firstStatus;
    String gate = "NOT_REACHED";
    private String reason;
    private int rollouts;
    private boolean decided;

    public static PickerTiming research() {
        final var timing = new PickerTiming(true, true, true);
        timing.evidence.measureCopiedChoices = true;
        return timing;
    }

    public PickerTiming() {
        this(false);
    }

    public PickerTiming(boolean profileStages) {
        this(profileStages, false);
    }

    public PickerTiming(boolean profileStages, boolean recordEvidence) {
        this(profileStages, recordEvidence, false);
    }

    public PickerTiming(boolean profileStages, boolean recordEvidence, boolean measureWork) {
        this(profileStages, recordEvidence, measureWork, false);
    }

    public PickerTiming(boolean profileStages, boolean recordEvidence, boolean measureWork, boolean operations) {
        if (operations && !measureWork) { throw new IllegalArgumentException("Operation timing requires work evidence"); }
        stages = profileStages || recordEvidence || measureWork ? new RolloutTiming() : null;
        evidence = recordEvidence || measureWork ? new SearchEvidence(measureWork, operations) : null;
    }

    void begin(FlatMonteCarloPicker.Mode mode, long requestedNanos) {
        this.mode = mode;
        this.requestedNanos = requestedNanos;
    }

    public void finish(FlatMonteCarloPicker.Result result) {
        reason = result.reason;
        if (turnClock != null) { chargedNanos = turnClock.charge(result); }
        // A propagated AI deadline or failure bypasses the normal end of the attempt.
        if (stages != null && stages.active()) {
            firstNanos = stages.interrupt(result.elapsedNanos);
            firstStatus = "deadline".equals(reason) ? "AI_DEADLINE" : "ERROR";
        }
        rollouts = result.rollouts;
        decided = result.decidedByRollouts;
    }

    /** A null duration means this checkpoint was never recorded, including early returns. */
    public Map<String, Object> snapshot() {
        final Map<String, Object> row = new LinkedHashMap<>();
        if (turnClock != null) {
            row.put("turnClock", Map.of("turnBudgetNanos", turnClock.allowance, "remainingNanos", turnClock.remaining,
                    "elapsedNanos", turnClock.elapsed, "chargedNanos", chargedNanos));
        }
        row.put("mode", mode);
        row.put("requestedNanos", requestedNanos);
        row.put("buildNanos", buildNanos);
        row.put("budgetNanos", budgetNanos);
        row.put("limitNanos", limitNanos);
        row.put("firstNanos", firstNanos);
        if (firstLimitNanos != null) { row.put("firstLimitNanos", firstLimitNanos); }
        row.put("firstStatus", firstStatus);
        row.put("checkNanos", checkNanos);
        if (stages != null) { row.put("stages", firstNanos == null ? null : stages.snapshot()); }
        if (evidence != null) { row.put("evidence", evidence.snapshot()); }
        row.put("gate", gate);
        row.put("reason", reason);
        row.put("rollouts", rollouts);
        row.put("decided", decided);
        return row;
    }
}
