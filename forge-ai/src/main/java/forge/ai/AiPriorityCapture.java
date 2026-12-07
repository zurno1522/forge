package forge.ai;

import forge.game.Game;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.ObservationPermission;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Borrowed coordinator-only reactive capture. Does not start a native callback or publish an event. */
final class AiPriorityCapture {
    static final int MAX_WORK = 512;
    private volatile PlayerControllerAi owner;
    private volatile AiController brain;
    private volatile Game game;
    private volatile PriorityDecisionRequest request;
    private volatile AiInputContext.State state;
    private final ObservationPermission recordingPermission;
    private final ObservationPermission controlPermission;
    private final AiPriorityObservationAccounting.Scope accounting;
    private final long nativeThread = Thread.currentThread().getId();
    private final Map<String, Object> admission;
    private int remaining = MAX_WORK;
    private String stopReason;
    private String reservationFailure;
    private volatile boolean retired;
    private volatile boolean captureClosed;

    private AiPriorityCapture(final PlayerControllerAi owner, final PriorityDecisionRequest request,
            final AiPriorityObservationAccounting.Scope accounting) {
        this.owner = owner; this.brain = owner.getAi(); this.game = request.game(); this.request = request; this.accounting = accounting;
        recordingPermission = game.getObservationPermission();
        controlPermission = request.chooser().getObservationControlPermission();
        state = owner.inputContextState();
        admission = state.nextAdmission();
        stopReason = switch ((String) admission.get("status")) {
            case "SAMPLED_OUT" -> "ADMISSION_SAMPLED";
            case "COUNTER_OVERFLOW" -> "COUNTER_OVERFLOW";
            default -> null;
        };
    }

    /** Fixed ingress/authority checks only; rejected questions allocate no State and take no ticket. */
    static AiPriorityCapture begin(final PlayerControllerAi owner, final PriorityDecisionRequest request,
            final AiPriorityObservationAccounting.Scope accounting) {
        if (request == null || owner == null || owner.getClass() != PlayerControllerAi.class
                || !owner.ownsInputContext() || Thread.currentThread().isInterrupted()) { return null; }
        final Player chooser = owner.getPlayer(); final Game game = chooser.getGame();
        if (!game.isRecordingAiDecisions() || game.isSimulationCopy() || game.getAge() != GameStage.Play
                || request.origin() != PriorityDecisionRequest.Origin.ENGINE_PRIORITY || request.game() != game
                || request.chooser() != chooser || request.phaseHandler() != game.getPhaseHandler()
                || request.phase() == null || request.phase() != game.getPhaseHandler().getPhase()
                || request.turnPlayer() != game.getPhaseHandler().getPlayerTurn()
                || request.turnPlayer() == null
                || game.getPhaseHandler().getPriorityPlayer() != chooser
                || owner.getAi().getClass() != AiController.class
                || owner.getAi().usesSimulation() || owner.getAi().usesHybridSimulation()
                || game.getPlayers().size() > AiInputContext.MAX_PLAYERS || !AiInputContext.supportsPerspective(chooser)) { return null; }
        if (!game.getPlayers().contains(request.turnPlayer())) { return null; }
        if (request.turnPlayer() == chooser && (request.phase() == PhaseType.MAIN1 || request.phase() == PhaseType.MAIN2)
                && game.getStack().isEmpty()) { return null; }
        final GameType type = game.getRules().getGameType();
        if (type != GameType.Constructed && type != GameType.Commander) { return null; }
        for (final GameType variant : GameType.values()) {
            if (variant != GameType.Constructed && variant != GameType.Commander && game.getRules().hasAppliedVariant(variant)) { return null; }
        }
        for (final Player other : game.getPlayers()) {
            if (other != chooser && chooser.sameTeam(other)) { return null; }
        }
        return new AiPriorityCapture(owner, request, accounting);
    }

    ObservationPermission recordingPermission() { return recordingPermission; }
    ObservationPermission controlPermission() { return controlPermission; }

    Map<String, Object> admission() { return admission; }
    int remainingWork() { return remaining; }
    boolean coordinatorThread() { return Thread.currentThread().getId() == nativeThread; }
    String unavailableReason() {
        return !coordinatorThread() || !open() || captureClosed || Thread.currentThread().isInterrupted()
                ? reason() : reservationFailure == null ? reason() : reservationFailure;
    }

    /** Source-point probes are a later increment; missing diagnostics cannot imply an empty observed pool. */
    Map<String, Object> unsupportedDiagnostics() {
        return unavailable(open() && !captureClosed && !Thread.currentThread().isInterrupted()
                && stopReason == null ? "UNSUPPORTED" : reason());
    }

    /** Publication may remain open after optional selection capture is closed. */
    boolean open() {
        final PlayerControllerAi currentOwner = owner; final Game currentGame = game;
        return !retired && currentOwner != null && currentGame != null && recordingPermission.isOpen()
                && controlPermission.isOpen() && currentGame.isRecordingAiDecisions()
                && !currentGame.isSimulationCopy() && currentOwner.ownsInputContext() && currentOwner.getAi() == brain;
    }

    boolean selectionOpen() { return open() && !captureClosed; }

    void closeCapture() { captureClosed = true; request = null; state = null; }

    /** No engine getters, callbacks or waits; safe at control/game cutoff. */
    void retire() { retired = true; closeCapture(); owner = null; brain = null; game = null; }

    private String reason() {
        if (!open() || captureClosed) { return "CLOSED"; }
        if (Thread.currentThread().isInterrupted()) { return "INTERRUPTED"; }
        if (Thread.currentThread().getId() != nativeThread) { return "UNSUPPORTED"; }
        return stopReason == null ? "QUESTION_LIMIT" : stopReason;
    }

    private boolean work() {
        return reserveWork(1);
    }

    /** Coordinator-only reservation for fixed, bounded typed scalar/container work. */
    boolean reserveWork(final int units) {
        if (units <= 0) { throw new IllegalArgumentException("Work reservation must be positive"); }
        if (!coordinatorThread()) { return false; }
        if (!open() || captureClosed || Thread.currentThread().isInterrupted()
                || stopReason != null) { reservationFailure = reason(); return false; }
        if (remaining < units) {
            reservationFailure = "QUESTION_LIMIT";
            if (units == 1) { stopReason = reservationFailure; }
            return false;
        }
        final AiInputContext.State current = state;
        if (current == null || retired) { reservationFailure = "CLOSED"; return false; }
        if (!current.acquireWork(units)) {
            reservationFailure = "BUDGET_EXHAUSTED";
            if (units == 1) { stopReason = reservationFailure; }
            return false;
        }
        remaining -= units; reservationFailure = null; return true;
    }

    private <T> T read(final Supplier<T> getter) {
        if (!work()) { throw new Missing(reason()); }
        return getter.get();
    }

    private static final class Missing extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String reason;
        private Missing(final String reason) { super(null, null, false, false); this.reason = reason; }
    }

    static Map<String, Object> unavailable(final String reason) { return projection("UNAVAILABLE", null, reason); }

    private static Map<String, Object> projection(final String coverage, final Object value, final String reason) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("coverage", coverage); result.put("value", value); result.put("reason", reason);
        return AiDecisionEvent.freezeMap(result);
    }

    private void failed(final RuntimeException failure) {
        final Game current = game;
        if (current != null && open()) {
            if (accounting != null) { accounting.failure(); }
            current.recordEventObservationFailure(failure);
        }
    }

    void observationFailure(final RuntimeException failure) { failed(failure); }

    Map<String, Object> entry() {
        try {
            final PriorityDecisionRequest received = read(() -> request);
            if (received == null || received.turnPlayer() == null) { throw new Missing("UNBOUND_REFERENCE"); }
            final int turn = read(received.phaseHandler()::getTurn);
            final long turnPlayer = read(received.turnPlayer()::getId);
            final var stack = read(game::getStack);
            final boolean empty = read(stack::isEmpty);
            if (!work()) { throw new Missing(reason()); }
            final String window = window(received.phase(), received.turnPlayer() == received.chooser(), empty);
            final var value = Map.of("turn", turn, "phase", received.phase().name(), "turnPlayerId", turnPlayer,
                    "stackPresence", empty ? "EMPTY" : "NONEMPTY", "window", window);
            return open() && !captureClosed && !Thread.currentThread().isInterrupted()
                    ? projection("COMPLETE", value, null) : unavailable(reason());
        } catch (Missing missing) { return unavailable(missing.reason); }
        catch (RuntimeException failure) { failed(failure); return unavailable(open() ? "CAPTURE_FAILED" : "CLOSED"); }
    }

    private static String window(final PhaseType phase, final boolean own, final boolean empty) {
        if (!empty) { return "STACK_PRIORITY"; }
        if (own && phase.ordinal() < PhaseType.MAIN1.ordinal()) { return "OWN_PREMAIN_EMPTY"; }
        if (phase.ordinal() >= PhaseType.COMBAT_BEGIN.ordinal() && phase.ordinal() <= PhaseType.COMBAT_END.ordinal()) {
            return own ? "OWN_COMBAT_EMPTY" : "OTHER_COMBAT_EMPTY";
        }
        return !own && phase == PhaseType.END_OF_TURN ? "OTHER_END_EMPTY" : "OTHER_EMPTY";
    }

    record Returned(Map<String, Object> projection, AiPreparedActions actions) { }

    /** Observe the original list once with charged probes. Prefixes never enroll a subset of aliases. */
    Returned returned(final List<SpellAbility> nativeList, final String decisionId, final long playerId) {
        if (nativeList == null) { return new Returned(null, null); }
        if (!work()) { return new Returned(unavailable(reason()), null); }
        final List<Map<String, Object>> rows = new ArrayList<>();
        if (!work()) { return new Returned(unavailable(reason()), null); }
        final AiPreparedActions.Builder builder = new AiPreparedActions.Builder(decisionId, playerId);
        try {
            final var iterator = read(nativeList::iterator);
            while (rows.size() < AiPreparedActions.MAX_ACTIONS) {
                if (!read(iterator::hasNext)) {
                    if (!work()) { throw new Missing(reason()); }
                    final var input = builder.finish();
                    return open() && !captureClosed && !Thread.currentThread().isInterrupted()
                            ? new Returned(projection("COMPLETE", rows, null), input)
                            : new Returned(unavailable(reason()), null);
                }
                final SpellAbility ability = read(iterator::next);
                if (ability == null) { throw new Missing("UNBOUND_REFERENCE"); }
                final long abilityId = read(ability::getId);
                final Card source = read(ability::getHostCard);
                if (source == null || read(source::getGame) != game || read(source::isLKI)) { throw new Missing("UNBOUND_REFERENCE"); }
                final long sourceId = read(source::getId);
                final String kind = read(ability::isLandAbility) ? "LAND" : read(ability::isSpell) ? "SPELL" : "ABILITY";
                if (!work()) { throw new Missing(reason()); }
                final var row = Map.<String, Object>of("abilityId", abilityId, "sourceId", sourceId, "kind", kind);
                if (!work()) { throw new Missing(reason()); }
                if (!builder.add(abilityId, sourceId, kind, ability)) { throw new Missing("UNBOUND_REFERENCE"); }
                rows.add(row);
            }
            return new Returned(projection("PREFIX", rows, "PREFIX_LIMIT"), null);
        } catch (Missing missing) { return new Returned(projection("PREFIX", rows, missing.reason), null); }
        catch (RuntimeException failure) {
            failed(failure); return new Returned(projection("PREFIX", rows, open() ? "CAPTURE_FAILED" : "CLOSED"), null);
        } finally { builder.refuse(); }
    }
}
