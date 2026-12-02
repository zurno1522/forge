package forge.ai;

import forge.game.Game;
import forge.game.GameEntity;
import forge.game.GameType;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.combat.CombatRequest;
import forge.game.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** One borrowed native question. Never published, copied to workers, or given a separate game budget. */
final class AiCombatCapture {
    static final int MAX_WORK = 512;
    static final int MAX_ITEMS = 128;
    private volatile PlayerControllerAi owner;
    private volatile Game game;
    private volatile CombatRequest request;
    private volatile AiInputContext.State state;
    private final Map<String, Object> admission;
    private int remaining = MAX_WORK;
    private volatile boolean nativeFinished;
    private volatile boolean retired;
    private String stopReason;

    private AiCombatCapture(final PlayerControllerAi owner, final CombatRequest request) {
        this.owner = owner;
        this.game = owner.getPlayer().getGame();
        this.request = request;
        state = owner.inputContextState();
        admission = state.nextAdmission();
        stopReason = switch ((String) admission.get("status")) {
            case "SAMPLED_OUT" -> "ADMISSION_SAMPLED";
            case "COUNTER_OVERFLOW" -> "COUNTER_OVERFLOW";
            default -> null;
        };
    }

    /** Prechecks use fixed ingress metadata only. Unsupported questions consume no ticket/work. */
    static AiCombatCapture beginDeclaration(final PlayerControllerAi owner, final Player subject,
            final Combat combat, final CombatDeclarationRequest request) {
        final Player chooser = owner.getPlayer();
        final Game game = chooser.getGame();
        if (owner.getClass() != PlayerControllerAi.class || !owner.ownsInputContext()
                || !game.isRecordingAiDecisions() || Thread.currentThread().isInterrupted()
                || request == null || request.chooser() != chooser || request.subject() != subject
                || subject != chooser || request.combat() != combat || combat == null || request.origin() == null
                || game.getPhaseHandler().getCombat() != combat || game.getPlayers().size() > AiInputContext.MAX_PLAYERS
                || !AiInputContext.supportsPerspective(chooser)) { return null; }
        final GameType type = game.getRules().getGameType();
        if (type != GameType.Constructed && type != GameType.Commander) { return null; }
        for (final GameType variant : GameType.values()) {
            if (variant != GameType.Constructed && variant != GameType.Commander && game.getRules().hasAppliedVariant(variant)) { return null; }
        }
        for (final Player other : game.getPlayers()) {
            if (other != chooser && chooser.sameTeam(other)) { return null; }
        }
        final var phase = game.getPhaseHandler();
        if (request.origin() == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION) {
            if (phase.getPhase() != forge.game.phase.PhaseType.COMBAT_DECLARE_ATTACKERS
                    || phase.getPlayerTurn() != chooser || combat.getAttackingPlayer() != chooser) { return null; }
        } else if (phase.getPhase() != forge.game.phase.PhaseType.COMBAT_DECLARE_BLOCKERS) { return null; }
        return new AiCombatCapture(owner, request);
    }

    Map<String, Object> admission() { return admission; }
    int remainingWork() { return remaining; }
    boolean nativeFinished() { return nativeFinished; }
    void finishNative() { nativeFinished = true; }
    boolean matches(final CombatRequest value) { return !retired && request == value && open(); }

    boolean matchesDeclaration(final Player subject, final Combat combat, final CombatDeclarationRequest.Origin origin) {
        final CombatRequest current = request;
        return current instanceof CombatDeclarationRequest declaration && declaration.subject() == subject
                && declaration.combat() == combat && declaration.origin() == origin && open();
    }

    boolean open() {
        final PlayerControllerAi currentOwner = owner;
        final Game currentGame = game;
        return !retired && currentOwner != null && currentGame != null && currentGame.isRecordingAiDecisions()
                && currentOwner.ownsInputContext();
    }

    /** Release live references even when no final engine continuation was observed. No engine reads. */
    void retire() {
        retired = true;
        request = null;
        owner = null;
        game = null;
        state = null;
    }

    private String reason() {
        final PlayerControllerAi currentOwner = owner;
        final Game currentGame = game;
        if (retired || currentGame == null || !currentGame.isRecordingAiDecisions()
                || currentOwner == null || !currentOwner.ownsInputContext()) { return "CLOSED"; }
        if (Thread.currentThread().isInterrupted()) { return "INTERRUPTED"; }
        return stopReason == null ? "QUESTION_LIMIT" : stopReason;
    }

    /** Charge before every optional operation, never resetting/refunding either allowance. */
    private boolean work() {
        if (!open() || Thread.currentThread().isInterrupted() || stopReason != null) { return false; }
        if (remaining == 0) { stopReason = "QUESTION_LIMIT"; return false; }
        final AiInputContext.State currentState = state;
        if (currentState == null || retired) { return false; }
        if (!currentState.acquireWork()) { stopReason = "BUDGET_EXHAUSTED"; return false; }
        remaining--;
        return true;
    }

    boolean admitted() { return "ADMITTED".equals(admission.get("status")); }

    /** Atomic slot reservation, without consuming a new admission or poisoning smaller reads. */
    boolean reserveWorker() {
        final AiInputContext.State current = state;
        if (!open() || Thread.currentThread().isInterrupted() || stopReason != null
                || remaining < 5 || current == null || !current.acquireWork(5)) { return false; }
        remaining -= 5;
        return true;
    }

    String workerStopReason() { return Thread.currentThread().isInterrupted() ? "INTERRUPTED" : "BUDGET_EXHAUSTED"; }

    private <T> T read(final Supplier<T> getter) {
        if (!work()) { throw new Missing(reason()); }
        return getter.get();
    }

    private static final class Missing extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final String reason;
        Missing(final String reason) { super(null, null, false, false); this.reason = reason; }
    }

    private Map<String, Object> ref(final GameEntity entity) {
        if (!work()) { throw new Missing(reason()); }
        if (entity instanceof Card card) {
            if (read(card::getGame) != game || read(card::isLKI)) { throw new Missing("UNBOUND_REFERENCE"); }
            return Map.of("type", "CARD", "id", read(card::getId));
        }
        if (entity instanceof Player player) {
            if (read(player::getGame) != game || !read(() -> game.getPlayers().contains(player))) {
                throw new Missing("UNBOUND_REFERENCE");
            }
            return Map.of("type", "PLAYER", "id", read(player::getId));
        }
        throw new Missing("UNBOUND_REFERENCE");
    }

    static Map<String, Object> unavailable(final String reason) { return projection("UNAVAILABLE", null, reason); }
    private static Map<String, Object> projection(final String coverage, final Object value, final String reason) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("coverage", coverage); result.put("value", value); result.put("reason", reason);
        return AiDecisionEvent.freezeMap(result);
    }

    private Map<String, Object> capture(final Supplier<Map<String, Object>> body) {
        try {
            if (!work()) { return unavailable(reason()); }
            final Map<String, Object> result = body.get();
            return open() && !Thread.currentThread().isInterrupted() ? result : unavailable(reason());
        } catch (Missing missing) { return unavailable(missing.reason); }
        catch (RuntimeException failure) {
            final Game currentGame = game;
            if (currentGame != null && open()) { currentGame.recordEventObservationFailure(failure); }
            return unavailable(open() ? "CAPTURE_FAILED" : reason());
        }
    }

    Map<String, Object> entity(final GameEntity value) {
        return capture(() -> projection("COMPLETE", ref(value), null));
    }

    Map<String, Object> entry() {
        return capture(() -> {
            final var phase = read(game::getPhaseHandler);
            final int turn = read(phase::getTurn);
            final var current = read(phase::getPhase);
            final Player turnPlayer = read(phase::getPlayerTurn);
            final Map<String, Object> reference = ref(turnPlayer);
            if (current == null) { throw new Missing("UNBOUND_REFERENCE"); }
            return projection("COMPLETE", Map.of("turn", turn, "phase", current.name(), "turnPlayerId", reference.get("id")), null);
        });
    }

    Map<String, Object> declarationRequest() {
        return wrapAssignment(false);
    }

    Map<String, Object> declarationResult() {
        return wrapAssignment(true);
    }

    private Map<String, Object> wrapAssignment(final boolean result) {
        return capture(() -> {
            final Map<String, Object> assignment = assignment();
            if ("UNAVAILABLE".equals(assignment.get("coverage"))) { return assignment; }
            final Map<String, Object> value = new LinkedHashMap<>();
            if (result) { value.put("kind", "ASSIGNMENT"); }
            value.put("assignment", assignment);
            return projection((String) assignment.get("coverage"), value, (String) assignment.get("reason"));
        });
    }

    /** Assignment is traversed through charged native visitors, never copy-then-limit getters. */
    Map<String, Object> assignment() {
        return capture(() -> {
            final CombatDeclarationRequest declaration = (CombatDeclarationRequest) request;
            final Combat combat = declaration.combat();
            final boolean attack = declaration.origin() == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION;
            final Player subject = declaration.subject();
            final List<Object> edges = new ArrayList<>();
            final String[] stopped = {null};
            final boolean complete;
            if (attack) {
                complete = combat.visitAttackAssignments(this::work, (attacker, defender) -> {
                    try {
                        if (read(attacker::getController) != subject) { return true; }
                        final var edge = Map.of("attacker", ref(attacker), "defender", ref(defender));
                        if (!work()) { stopped[0] = reason(); return false; }
                        edges.add(edge);
                        if (edges.size() == MAX_ITEMS) { stopped[0] = "PREFIX_LIMIT"; return false; }
                        return true;
                    } catch (Missing missing) { stopped[0] = missing.reason; return false; }
                });
            } else {
                complete = combat.visitBlockAssignments(this::work, (blocker, attacker) -> {
                    try {
                        if (read(blocker::getController) != subject) { return true; }
                        final var edge = Map.of("blocker", ref(blocker), "attacker", ref(attacker));
                        if (!work()) { stopped[0] = reason(); return false; }
                        edges.add(edge);
                        if (edges.size() == MAX_ITEMS) { stopped[0] = "PREFIX_LIMIT"; return false; }
                        return true;
                    } catch (Missing missing) { stopped[0] = missing.reason; return false; }
                });
            }
            return projection(complete ? "COMPLETE" : "PREFIX", edges, complete ? null : stopped[0] == null ? reason() : stopped[0]);
        });
    }
}
