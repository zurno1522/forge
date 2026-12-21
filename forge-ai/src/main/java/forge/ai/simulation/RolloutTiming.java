package forge.ai.simulation;

import java.util.LinkedHashMap;
import java.util.Map;

/** Exclusive stage times for one first attempt. All timestamps use the picker's monotonic clock. */
final class RolloutTiming {
    enum Stage { REVALIDATE, TARGET, SETUP, COPY, SHUFFLE, APPLY, FOLLOW_UP, SCORE, CLEANUP }

    private final long[] nanos = new long[Stage.values().length];
    private Stage current;
    private long start, last, offset, lastCheck, previousGap, lateBy;
    private int checks, transitions;
    private String site;
    private Stage interrupted;

    void begin(long now, long pickerStart) {
        start = last = now;
        offset = now - pickerStart;
        current = Stage.REVALIDATE;
    }

    void enter(Stage next) {
        if (current != next) {
            transition(next, System.nanoTime());
        }
    }

    void transition(Stage next, long now) {
        nanos[current.ordinal()] += now - last;
        last = now;
        current = next;
        if (next != null) { transitions++; }
    }

    // Reuse the actual check, including equality at the deadline. A first check has no preceding gap.
    void check(String location, long now, long deadline) {
        if (checks++ > 0) { previousGap = now - lastCheck; }
        lastCheck = now;
        site = location;
        lateBy = Math.max(0, now - deadline);
    }

    boolean active() {
        return current != null;
    }

    long interrupt(long pickerElapsed) {
        interrupted = current;
        final long elapsed = pickerElapsed - offset;
        transition(null, start + elapsed);
        return elapsed;
    }

    Map<String, Object> snapshot() {
        final Map<String, Long> durations = new LinkedHashMap<>();
        for (Stage stage : Stage.values()) { durations.put(stage.name(), nanos[stage.ordinal()]); }
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("nanos", durations);
        row.put("startOffsetNanos", offset);
        row.put("transitions", transitions);
        row.put("checks", checks);
        row.put("lastCheckSite", site);
        row.put("lastCheckNanos", checks == 0 ? null : lastCheck - start);
        row.put("previousGapNanos", checks < 2 ? null : previousGap);
        row.put("lateByNanos", checks == 0 ? null : lateBy);
        row.put("interruptedStage", interrupted);
        return row;
    }
}
