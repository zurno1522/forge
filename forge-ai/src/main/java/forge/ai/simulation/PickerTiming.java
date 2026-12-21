package forge.ai.simulation;

import java.util.LinkedHashMap;
import java.util.Map;

/** Optional diagnostics for a single original-controller search. No game objects or labels retained. */
public final class PickerTiming {
    private FlatMonteCarloPicker.Mode mode;
    private long requestedNanos;
    Long buildNanos, budgetNanos, limitNanos, firstNanos, checkNanos;
    String firstStatus;
    String gate = "NOT_REACHED";
    private String reason;
    private int rollouts;
    private boolean decided;

    void begin(FlatMonteCarloPicker.Mode mode, long requestedNanos) {
        this.mode = mode;
        this.requestedNanos = requestedNanos;
    }

    public void finish(FlatMonteCarloPicker.Result result) {
        reason = result.reason;
        rollouts = result.rollouts;
        decided = result.decidedByRollouts;
    }

    /** A null duration means this checkpoint was never recorded, including early returns. */
    public Map<String, Object> snapshot() {
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("mode", mode);
        row.put("requestedNanos", requestedNanos);
        row.put("buildNanos", buildNanos);
        row.put("budgetNanos", budgetNanos);
        row.put("limitNanos", limitNanos);
        row.put("firstNanos", firstNanos);
        row.put("firstStatus", firstStatus);
        row.put("checkNanos", checkNanos);
        row.put("gate", gate);
        row.put("reason", reason);
        row.put("rollouts", rollouts);
        row.put("decided", decided);
        return row;
    }
}
