package forge.ai;

/** Detached coordinator call evidence. No native object, root, bank, sink or provider is retained. */
final class AiPriorityEvaluation {
    enum Role { BEFORE_LAND, ETB, FINAL_HEURISTIC, REACTIVE_FALLBACK, REACTIVE_POOL }
    static final class Scope { }

    private final Scope owner;
    private final Role role;
    private Object bankScope;
    private int bankOrdinal;
    private boolean bound, observed, inputKnown, emptyInput, resultKnown, emptyResult, consumed;
    private AiPriorityWorkers.GetOutcome get;
    private AiPriorityWorkers.WorkerOutcome worker;
    private Boolean extraOffered;

    private AiPriorityEvaluation(final Scope owner, final Role role) { this.owner = owner; this.role = role; }

    static AiPriorityEvaluation begin(final AiPriorityCapture capture, final Scope owner, final Role role) {
        return owner != null && role != null && capture.coordinatorThread() && capture.reserveWork(3)
                ? new AiPriorityEvaluation(owner, role) : null;
    }

    Role role() { return role; }
    boolean ownedBy(final Scope scope) { return owner == scope; }
    boolean bindable() { return !consumed && !bound && !inputKnown && !resultKnown; }
    boolean bind(final Object scope, final int ordinal) {
        if (!bindable() || scope == null || scope.getClass() != Object.class || ordinal <= 0 || ordinal > AiPriorityWorkers.MAX_BANKS) { return false; }
        bound = true; bankScope = scope; bankOrdinal = ordinal; return true;
    }

    boolean observe(final Object scope, final int ordinal, final AiPriorityWorkers.GetOutcome value,
            final AiPriorityWorkers.WorkerOutcome terminal, final Boolean discovered) {
        if (consumed || observed || resultKnown || !bound || bankScope != scope || bankOrdinal != ordinal || value == null || terminal == null) { return false; }
        observed = true; get = value; worker = terminal; extraOffered = discovered; return true;
    }

    boolean inputEmpty(final boolean nonnull) {
        if (consumed || bound || inputKnown || resultKnown) { return false; }
        inputKnown = true; emptyInput = nonnull; return true;
    }

    boolean resultEmpty(final boolean empty) {
        if (consumed || resultKnown) { return false; }
        resultKnown = true; emptyResult = empty; return true;
    }

    private boolean normalEmpty() {
        return resultKnown && emptyResult && (inputKnown && emptyInput
                || observed && get == AiPriorityWorkers.GetOutcome.RETURNED && worker == AiPriorityWorkers.WorkerOutcome.RETURNED);
    }

    boolean preliminaryNormal() {
        if (consumed || role != Role.BEFORE_LAND && role != Role.ETB) { return false; }
        consumed = true; return normalEmpty();
    }

    private AiPriorityStages.Cause failure() {
        if (!observed) { return null; }
        return switch (get) {
            case INTERRUPTED -> AiPriorityStages.Cause.EVALUATION_INTERRUPTED;
            case TIMED_OUT -> AiPriorityStages.Cause.EVALUATION_TIMEOUT;
            case ERROR -> AiPriorityStages.Cause.EVALUATION_ERROR;
            case RETURNED -> worker == AiPriorityWorkers.WorkerOutcome.EXPIRED ? AiPriorityStages.Cause.EVALUATION_TIMEOUT : null;
        };
    }

    AiPriorityStages.Cause singleCause(final boolean preliminaryComplete) {
        if (consumed || role != Role.FINAL_HEURISTIC && role != Role.REACTIVE_FALLBACK) { return null; }
        consumed = true;
        if (!resultKnown || !emptyResult) { return null; }
        final var failed = failure();
        if (failed != null) { return failed; }
        if (!normalEmpty()) { return AiPriorityStages.Cause.UNKNOWN; }
        return role == Role.REACTIVE_FALLBACK ? AiPriorityStages.Cause.FALLBACK_NO_PLAY
                : preliminaryComplete ? AiPriorityStages.Cause.NO_APPROVED_CANDIDATES : AiPriorityStages.Cause.UNKNOWN;
    }

    AiPriorityStages.Cause poolCause(final boolean preliminaryComplete, final boolean counterSupplied,
            final boolean counterExtraSupplied, final boolean laterError, final boolean discovery) {
        if (consumed || role != Role.REACTIVE_POOL) { return null; }
        consumed = true;
        if (!resultKnown || !emptyResult || counterSupplied || counterExtraSupplied || laterError || Boolean.TRUE.equals(extraOffered)
                || discovery && !(inputKnown && emptyInput) && (!observed || worker == AiPriorityWorkers.WorkerOutcome.UNKNOWN || extraOffered == null)) {
            return AiPriorityStages.Cause.UNKNOWN;
        }
        final var failed = failure();
        return failed != null ? failed : normalEmpty() && preliminaryComplete
                ? AiPriorityStages.Cause.NO_APPROVED_CANDIDATES : AiPriorityStages.Cause.UNKNOWN;
    }
}
