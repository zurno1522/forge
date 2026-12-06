package forge.ai;

import forge.game.spellability.SpellAbility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded coordinator observations, not a legal-action list or a retained native candidate pool. */
final class AiPriorityCandidates {
    static final int MAX_ROWS = 64;
    // Identity getters, fixed scalars, own containers and row emission; charged before optional reads.
    private static final int ROW_WORK = 13;
    enum Point { PRE_FILTER, HEURISTIC, COUNTER_EXTRA, SEARCH_OFFERED, FINAL_RECHECK }
    enum Check { PASS, FAIL, NOT_REACHED, UNKNOWN }

    private final AiPriorityCapture capture;
    private final boolean completeScope;
    private List<Map<String, Object>> rows;
    private String stopped;
    private Map<String, Object> frozen;

    private AiPriorityCandidates(final AiPriorityCapture capture, final boolean completeScope) {
        this.capture = capture; this.completeScope = completeScope;
    }

    static AiPriorityCandidates begin(final AiPriorityCapture capture, final boolean completeScope) {
        return capture.coordinatorThread() && capture.reserveWork(1) ? new AiPriorityCandidates(capture, completeScope) : null;
    }

    private boolean active() {
        if (!capture.coordinatorThread() || frozen != null || stopped != null) { return false; }
        if (!capture.selectionOpen() || Thread.currentThread().isInterrupted()) { stopped = capture.unavailableReason(); return false; }
        return true;
    }

    private boolean room() {
        if (!active()) { return false; }
        if (rows != null && rows.size() == MAX_ROWS) { stopped = "PREFIX_LIMIT"; return false; }
        return true;
    }

    private boolean reserve(final int work) {
        if (!capture.reserveWork(work)) { stopped = capture.unavailableReason(); return false; }
        return true;
    }

    boolean record(final SpellAbility ability, final Point point, final AiPlayDecision opinion,
            final Check canPlay, final Check canTarget, final Check canPay) {
        if (point == null || canPlay == null || canTarget == null || canPay == null || !room()
                || !reserve(ROW_WORK + (rows == null ? 1 : 0))) { return false; }
        try {
            Long abilityId = null, sourceId = null;
            if (ability != null) {
                final long id = ability.getId(); if (!active()) { return false; }
                final var host = ability.getHostCard(); if (!active()) { return false; }
                if (host != null) {
                    final long hostId = host.getId(); if (!active()) { return false; }
                    abilityId = id; sourceId = hostId;
                }
            }
            if (!active()) { return false; }
            if (rows == null) { rows = new ArrayList<>(); }
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("ordinal", rows.size() + 1); row.put("abilityId", abilityId); row.put("sourceId", sourceId);
            row.put("point", point.name()); row.put("opinion", opinion == null ? null : opinion.name());
            row.put("checks", Map.of("canPlay", canPlay.name(), "canTarget", canTarget.name(), "canPay", canPay.name()));
            final var detached = AiDecisionEvent.freezeMap(row);
            if (!active()) { return false; }
            rows.add(detached); return true;
        } catch (RuntimeException failure) { failed(failure); return false; }
    }

    /** Only actual picker arguments, with bounded charged iterator probes; no size/count/copy or validation scan. */
    void offered(final Iterable<SpellAbility> approved, final Iterable<SpellAbility> extras) {
        if (offered(approved)) { offered(extras); }
    }

    private boolean offered(final Iterable<SpellAbility> values) {
        if (!room() || !reserve(1)) { return false; }
        try {
            if (values == null) { stopped = "UNBOUND_REFERENCE"; return false; }
            final var iterator = values.iterator();
            while (room() && reserve(1)) {
                final boolean more = iterator.hasNext(); if (!active()) { return false; }
                if (!more) { return true; }
                if (!reserve(1)) { return false; }
                final var ability = iterator.next(); if (!active()) { return false; }
                if (!record(ability, Point.SEARCH_OFFERED, null, Check.UNKNOWN, Check.UNKNOWN, Check.UNKNOWN)) { return false; }
            }
        } catch (RuntimeException failure) { failed(failure); }
        return false;
    }

    void failed(final RuntimeException failure) {
        if (capture.coordinatorThread() && frozen == null) {
            stopped = capture.selectionOpen() ? "CAPTURE_FAILED" : capture.unavailableReason();
            if (capture.selectionOpen()) { capture.observationFailure(failure); }
        }
    }

    Map<String, Object> snapshot() {
        if (frozen != null) { return frozen; }
        if (!capture.coordinatorThread()) { return AiPriorityCapture.unavailable("UNSUPPORTED"); }
        if (!capture.selectionOpen() || Thread.currentThread().isInterrupted()) { return AiPriorityCapture.unavailable(capture.unavailableReason()); }
        if (stopped == null && rows != null && rows.size() == MAX_ROWS) { stopped = "PREFIX_LIMIT"; }
        if (rows == null && !completeScope && stopped == null) {
            frozen = AiPriorityCapture.unavailable("UNSUPPORTED"); return frozen;
        }
        if (stopped == null) { reserve(1); }
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("coverage", stopped == null && completeScope ? "COMPLETE" : "PREFIX");
        value.put("value", rows == null ? List.of() : rows);
        value.put("reason", stopped != null ? stopped : completeScope ? null : "UNSUPPORTED");
        frozen = AiDecisionEvent.freezeMap(value); rows = null; return frozen;
    }
}
