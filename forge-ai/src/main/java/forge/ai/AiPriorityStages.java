package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Coordinator-only typed facts. No native list, worker, task, callback or current-result history is retained. */
final class AiPriorityStages {
    static final int MAX_ROWS = 32;
    enum Branch { WAIT, BEFORE_LAND, LAND_RETURN, OWN_COMBO, COUNTER_RETURN, ETB_COUNTER_RETURN, DIRECT_COMBO, HEURISTIC, REACTIVE_SEARCH }
    enum SearchMode { RESPOND, BLOCKED, END_STEP }
    enum Fallback { NO_CONFIG, NO_BUDGET, SEARCH_ERROR, RECHECK_REFUSED, GUARD_REFUSED, HEURISTIC_ONLY }
    enum Cause { UNKNOWN, WAIT_FOR_MAIN, OWN_STACK_NO_RESPONSE, OWN_STACK_VETO, SEARCH_HOLD, FALLBACK_NO_PLAY,
        NO_APPROVED_CANDIDATES, EVALUATION_TIMEOUT, EVALUATION_INTERRUPTED, EVALUATION_ERROR }
    enum Point { POLICY_BRANCH, MUST_RESPOND, SEARCH_MODE, SEARCH_RESULT, TARGET_APPLICATION, FINAL_RECHECK, FALLBACK, OWN_STACK_VETO }

    private final AiPriorityCapture capture;
    private final boolean completeScope;
    private List<Map<String, Object>> rows;
    private String stopped;
    private Map<String, Object> frozen;

    private AiPriorityStages(final AiPriorityCapture capture, final boolean completeScope) {
        this.capture = capture; this.completeScope = completeScope;
    }

    static AiPriorityStages begin(final AiPriorityCapture capture, final boolean completeScope) {
        return capture.coordinatorThread() && capture.reserveWork(1) ? new AiPriorityStages(capture, completeScope) : null;
    }

    private boolean prepare(final int scalarWork) {
        if (!capture.coordinatorThread() || frozen != null || stopped != null) { return false; }
        if (rows != null && rows.size() == MAX_ROWS) { stopped = "PREFIX_LIMIT"; return false; }
        // Own list, body/row containers, scalar copies and row emission are reserved before allocation/read.
        if (!capture.reserveWork(4 + scalarWork + (rows == null ? 1 : 0))) {
            stopped = capture.unavailableReason(); return false;
        }
        if (rows == null) { rows = new ArrayList<>(); }
        return true;
    }

    private boolean append(final String point, final Map<String, Object> body) {
        if (!capture.open()) { stopped = "CLOSED"; return false; }
        rows.add(AiDecisionEvent.freezeMap(Map.of("point", point, "body", body)));
        return true;
    }

    boolean branch(final Branch value) {
        if (value == null || !prepare(1)) { return false; }
        return append("POLICY_BRANCH", Map.of("branch", value.name()));
    }

    boolean mustRespond(final boolean value) {
        return prepare(1) && append("MUST_RESPOND", Map.of("value", value));
    }

    boolean searchMode(final SearchMode value) {
        if (value == null || !prepare(1)) { return false; }
        return append("SEARCH_MODE", Map.of("mode", value.name()));
    }

    boolean searchResult(final FlatMonteCarloPicker.Result value) {
        if (value == null || !prepare(4)) { return false; }
        final String reason = value.reason;
        if (reason == null) { stopped = "UNBOUND_REFERENCE"; return false; }
        if (reason.length() > 256) { stopped = "PREFIX_LIMIT"; return false; }
        if (!reason.isEmpty() && !capture.reserveWork(reason.length())) { stopped = capture.unavailableReason(); return false; }
        for (int i = 0; i < reason.length(); i++) {
            final char current = reason.charAt(i);
            if (Character.isHighSurrogate(current)) {
                if (++i == reason.length() || !Character.isLowSurrogate(reason.charAt(i))) { stopped = "PREFIX_LIMIT"; return false; }
            } else if (Character.isLowSurrogate(current)) { stopped = "PREFIX_LIMIT"; return false; }
        }
        return append("SEARCH_RESULT", Map.of("hold", value.hold, "decidedByRollouts", value.decidedByRollouts, "reason", reason));
    }

    boolean targetApplication(final boolean accepted) {
        return prepare(1) && append("TARGET_APPLICATION", Map.of("outcome", accepted ? "ACCEPTED" : "REFUSED"));
    }

    boolean finalRecheck(final boolean accepted) {
        return prepare(1) && append("FINAL_RECHECK", Map.of("outcome", accepted ? "ACCEPTED" : "REFUSED"));
    }

    boolean fallback(final Fallback value) {
        if (value == null || !prepare(1)) { return false; }
        return append("FALLBACK", Map.of("reason", value.name()));
    }

    boolean ownStackVeto() { return prepare(1) && append("OWN_STACK_VETO", Map.of("applied", true)); }

    void failed() { if (capture.coordinatorThread() && frozen == null) { stopped = "CAPTURE_FAILED"; } }

    Map<String, Object> snapshot() {
        if (frozen != null) { return frozen; }
        if (!capture.coordinatorThread()) { return AiPriorityCapture.unavailable("UNSUPPORTED"); }
        if (!capture.open()) { return AiPriorityCapture.unavailable("CLOSED"); }
        if (stopped == null && rows != null && rows.size() == MAX_ROWS) { stopped = "PREFIX_LIMIT"; }
        if (rows == null && !completeScope && stopped == null) {
            frozen = AiPriorityCapture.unavailable("UNSUPPORTED"); return frozen;
        }
        // Freeze only our own capped rows. A later returned-list budget failure cannot rewrite these facts.
        if (stopped == null && !capture.reserveWork(1)) { stopped = capture.unavailableReason(); }
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("coverage", stopped == null && completeScope ? "COMPLETE" : "PREFIX");
        value.put("value", rows == null ? List.of() : rows);
        value.put("reason", stopped != null ? stopped : completeScope ? null : "UNSUPPORTED");
        frozen = AiDecisionEvent.freezeMap(value);
        rows = null;
        return frozen;
    }
}
