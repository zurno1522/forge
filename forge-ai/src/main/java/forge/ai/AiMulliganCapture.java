package forge.ai;

import forge.MulliganDefs.MulliganRule;
import forge.game.Game;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.ObservationPermission;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.mulligan.HoustonMulligan;
import forge.game.mulligan.LondonMulligan;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;
import forge.game.mulligan.OriginalMulligan;
import forge.game.mulligan.ParisMulligan;
import forge.game.mulligan.VancouverMulligan;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Inactive source core: one native pre-play question and its remaining continuation allowance. */
final class AiMulliganCapture {
    static final int MAX_WORK = 512;
    static final int MAX_ITEMS = 64;
    private final Object lifetime = new Object();
    private volatile PlayerControllerAi owner;
    private volatile AiController brain;
    private volatile Game game;
    private volatile MulliganDecisionRequest request;
    private volatile MulliganDecisionRequest.Identity requestIdentity;
    private volatile AiInputContext.State state;
    private final ObservationPermission recordingPermission;
    private final ObservationPermission controlPermission;
    private final Map<String, Object> admission;
    private final Map<String, Object> procedure;
    private final long chooserId;
    private final boolean bottom;
    private final long nativeThread = Thread.currentThread().getId();
    private final int cardsToReturn;
    private volatile boolean retired;
    private volatile boolean callbackClosed;
    private boolean entryClaimed;
    private boolean resultClaimed;
    private Map<String, Object> frozenHand;
    private Map<Long, Card> entryBindings;
    private int remaining = MAX_WORK;
    private String stopReason;

    private AiMulliganCapture(PlayerControllerAi owner, MulliganDecisionRequest request) {
        this.owner = owner; brain = owner.getAi(); game = owner.getPlayer().getGame(); this.request = request;
        requestIdentity = request.identity();
        recordingPermission = game.getObservationPermission();
        controlPermission = request.chooser().getObservationControlPermission();
        chooserId = request.chooser().getId();
        final MulliganProcedure nativeProcedure = request.procedure();
        // Required original-participant identity transport, not an optional hand/model observation.
        procedure = Map.of("rule", nativeProcedure.rule().name(), "firstMulliganFree", nativeProcedure.firstMulliganFree(),
                "timesMulliganed", nativeProcedure.timesMulliganed(), "firstPlayerId", nativeProcedure.firstPlayer().getId());
        bottom = request.kind() == MulliganDecisionRequest.Kind.BOTTOM;
        cardsToReturn = request.cardsToReturn();
        state = owner.inputContextState(); admission = state.nextAdmission();
        stopReason = switch ((String) admission.get("status")) {
            case "SAMPLED_OUT" -> "ADMISSION_SAMPLED";
            case "COUNTER_OVERFLOW" -> "COUNTER_OVERFLOW";
            default -> null;
        };
    }

    static AiMulliganCapture beginKeep(PlayerControllerAi owner, Player first, int count, MulliganDecisionRequest request) {
        return begin(owner, MulliganDecisionRequest.Kind.KEEP, first, count, null, request);
    }

    static AiMulliganCapture beginBottom(PlayerControllerAi owner, CardCollectionView hand, int count, MulliganDecisionRequest request) {
        return begin(owner, MulliganDecisionRequest.Kind.BOTTOM, null, count, hand, request);
    }

    static boolean supportsKeep(PlayerControllerAi owner, Player first, int count, MulliganDecisionRequest request) {
        return supported(owner, MulliganDecisionRequest.Kind.KEEP, first, count, null, request);
    }
    static boolean supportsBottom(PlayerControllerAi owner, CardCollectionView hand, int count, MulliganDecisionRequest request) {
        return supported(owner, MulliganDecisionRequest.Kind.BOTTOM, null, count, hand, request);
    }
    private static AiMulliganCapture begin(PlayerControllerAi owner, MulliganDecisionRequest.Kind kind,
            Player first, int count, CardCollectionView hand, MulliganDecisionRequest request) {
        return supported(owner, kind, first, count, hand, request) ? new AiMulliganCapture(owner, request) : null;
    }

    /** Pure received metadata and fixed authority prechecks; unsupported questions never take a ticket. */
    private static boolean supported(PlayerControllerAi owner, MulliganDecisionRequest.Kind kind,
            Player first, int count, CardCollectionView hand, MulliganDecisionRequest request) {
        if (owner == null || request == null || owner.getClass() != PlayerControllerAi.class
                || request.kind() != kind || request.cardsToReturn() != count || request.hand() != hand
                || !owner.ownsInputContext() || Thread.currentThread().isInterrupted()) { return false; }
        final Player chooser = owner.getPlayer(); final Game game = chooser.getGame();
        final MulliganProcedure procedure = request.procedure();
        if (procedure == null || procedure.rule() == null || procedure.ruleInstance() == null
                || request.chooser() != chooser || procedure.subject() != chooser
                || procedure.firstPlayer() == null || procedure.firstPlayer().getGame() != game
                || !game.getPlayers().contains(procedure.firstPlayer())
                || !game.isRecordingAiDecisions() || game.isSimulationCopy() || game.getAge() != GameStage.Mulligan
                || owner.getAi().getClass() != AiController.class || owner.getAi().usesSimulation() || owner.getAi().usesHybridSimulation()
                || game.getPlayers().size() > AiInputContext.MAX_PLAYERS || !AiInputContext.supportsPerspective(chooser)) { return false; }
        final Class<?> actual = procedure.ruleInstance().getClass();
        final Class<?> expected = switch (procedure.rule()) {
            case Original -> OriginalMulligan.class;
            case Paris -> ParisMulligan.class;
            case Vancouver -> VancouverMulligan.class;
            case London -> LondonMulligan.class;
            case Houston -> HoustonMulligan.class;
        };
        if (actual != expected || !procedure.ruleInstance().matchesObservationProcedure(procedure)) { return false; }
        if (kind == MulliganDecisionRequest.Kind.KEEP) {
            if (request.origin() != MulliganDecisionRequest.Origin.SERVICE_KEEP || first != procedure.firstPlayer()
                    || procedure.rule() == MulliganRule.Houston) { return false; }
        } else if (hand == null || request.origin() != (procedure.rule() == MulliganRule.London
                ? MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM : procedure.rule() == MulliganRule.Houston
                ? MulliganDecisionRequest.Origin.HOUSTON_KEEP_BOTTOM : null) || request.origin() == null) { return false; }
        final GameType type = game.getRules().getGameType();
        if (type != GameType.Constructed && type != GameType.Commander) { return false; }
        for (GameType variant : GameType.values()) {
            if (variant != GameType.Constructed && variant != GameType.Commander && game.getRules().hasAppliedVariant(variant)) { return false; }
        }
        for (Player other : game.getPlayers()) { if (other != chooser && chooser.sameTeam(other)) { return false; } }
        return true;
    }

    Map<String, Object> admission() { return admission; }
    Map<String, Object> procedure() { return procedure; }
    long chooserId() { return chooserId; }
    int cardsToReturn() { return cardsToReturn; }
    int remainingWork() { return remaining; }
    /** Prepay the bounded optional policy row/body/scalars/copies/publication, without another ticket. */
    boolean policyEvidencePermit() {
        for (int i = 0; i < 8; i++) { if (!work()) { return false; } }
        return true;
    }
    boolean admitted() { return "ADMITTED".equals(admission.get("status")); }

    /** Publication/engine association is separate from optional callback capture. */
    boolean open() {
        final var currentOwner = owner; final var currentGame = game;
        return !retired && recordingPermission.isOpen() && controlPermission.isOpen()
                && currentOwner != null && currentGame != null && currentGame.isRecordingAiDecisions()
                && !currentGame.isSimulationCopy() && currentOwner.ownsInputContext() && currentOwner.getAi() == brain;
    }
    boolean sameQuestion(MulliganDecisionRequest actual) { return actual != null && requestIdentity == actual.identity(); }
    boolean matches(MulliganDecisionRequest actual) { return sameQuestion(actual) && open(); }
    void finishCallback() { synchronized (lifetime) { callbackClosed = true; request = null; entryBindings = null; } }
    boolean callbackClosed() { return callbackClosed; }

    /** No engine getter, wait or native callback under the lifetime lock. */
    void retire() {
        synchronized (lifetime) {
            retired = true; callbackClosed = true; request = null; requestIdentity = null; state = null;
            owner = null; brain = null; game = null; frozenHand = null; entryBindings = null;
        }
    }

    private boolean readable() { return readable(false); }
    private boolean readable(boolean continuation) {
        final Game currentGame = game;
        if (!coordinatorThread() || !continuation && callbackClosed || !open() || currentGame == null) { return false; }
        if (Thread.currentThread().isInterrupted()) {
            if (stopReason == null) { stopReason = "INTERRUPTED"; }
            return false;
        }
        if (currentGame.getAge() != GameStage.Mulligan) { stopReason = "CLOSED"; return false; }
        return stopReason == null;
    }
    private String reason() {
        if (!coordinatorThread()) { return "UNSUPPORTED"; }
        if (callbackClosed || !open()) { return "CLOSED"; }
        if (Thread.currentThread().isInterrupted()) { return "INTERRUPTED"; }
        return stopReason == null ? "QUESTION_LIMIT" : stopReason;
    }
    private boolean work() {
        return work(false);
    }
    private boolean work(boolean continuation) {
        if (!readable(continuation)) { return false; }
        if (remaining == 0) { stopReason = "QUESTION_LIMIT"; return false; }
        final var currentState = state;
        if (currentState == null || !currentState.acquireWork()) { stopReason = "BUDGET_EXHAUSTED"; return false; }
        remaining--; return true;
    }
    private String continuationReason() {
        if (!coordinatorThread()) { return "UNSUPPORTED"; }
        if (!open()) { return "CLOSED"; }
        if (Thread.currentThread().isInterrupted()) { return "INTERRUPTED"; }
        return stopReason == null ? "QUESTION_LIMIT" : stopReason;
    }
    boolean continuationEvidencePermit() {
        for (int i = 0; i < 8; i++) { if (!work(true)) { return false; } }
        return true;
    }
    private <T> T continuationRead(Supplier<T> getter) {
        if (!work(true)) { throw new Missing(continuationReason()); }
        return getter.get();
    }
    /** Only actual routine arguments/returns; never reopens a callback hand/result or resolves a whole Game. */
    Map<String, Object> continuationCard(Card card) {
        try {
            if (!work(true)) { throw new Missing(continuationReason()); } // Projection container.
            final Map<String, Object> value;
            if (card == null) {
                if (!work(true)) { throw new Missing(continuationReason()); }
                value = Map.of("kind", "NULL_CARD");
            } else {
                if (!work(true)) { throw new Missing(continuationReason()); } // Reference binding slot.
                final Game expected = game;
                if (continuationRead(card::getGame) != expected || continuationRead(card::isLKI)) { throw new Missing("UNBOUND_REFERENCE"); }
                final long id = continuationRead(card::getId);
                if (!work(true) || !work(true)) { throw new Missing(continuationReason()); }
                value = Map.of("kind", "CARD", "card", Map.of("type", "CARD", "id", id));
            }
            if (!work(true)) { throw new Missing(continuationReason()); }
            return readable(true) ? projection("COMPLETE", value, null) : unavailable(continuationReason());
        } catch (Missing missing) { return unavailable(missing.reason); }
        catch (RuntimeException failure) {
            final Game original = game;
            if (original != null && readable(true)) { original.recordEventObservationFailure(failure); return unavailable("CAPTURE_FAILED"); }
            return unavailable(continuationReason());
        }
    }
    private <T> T read(Supplier<T> getter) {
        if (!work()) { throw new Missing(reason()); }
        return getter.get();
    }
    private void failed(RuntimeException failure) {
        final Game currentGame = game;
        if (currentGame != null && readable()) { currentGame.recordEventObservationFailure(failure); }
    }
    private static final class Missing extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final String reason;
        Missing(String reason) { super(null, null, false, false); this.reason = reason; }
    }
    static Map<String, Object> unavailable(String reason) { return projection("UNAVAILABLE", null, reason); }
    private static Map<String, Object> projection(String coverage, Object value, String reason) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("coverage", coverage); result.put("value", value); result.put("reason", reason);
        return AiDecisionEvent.freezeMap(result);
    }

    Map<String, Object> entry() {
        if (callbackClosed || !work()) { return unavailable(callbackClosed ? "CLOSED" : reason()); }
        return readable() ? projection("COMPLETE", Map.of("gameStage", "Mulligan"), null) : unavailable(reason());
    }

    /** One pre-mutation snapshot attempt. Retries cannot repair or rescan a later native hand. */
    Map<String, Object> hand() {
        if (!coordinatorThread()) { return unavailable("UNSUPPORTED"); }
        if (callbackClosed || !open()) { return unavailable("CLOSED"); }
        synchronized (lifetime) {
            if (retired || callbackClosed) { return unavailable("CLOSED"); }
            if (entryClaimed) { return frozenHand == null ? unavailable("CLOSED") : frozenHand; }
            if (resultClaimed) { return unavailable("CLOSED"); }
            entryClaimed = true;
        }
        final Map<String, Object> captured;
        Map<Long, Card> bindings = null;
        try {
            final var currentRequest = read(() -> request);
            final var currentOwner = read(() -> owner);
            if (currentRequest == null || currentOwner == null) { throw new Missing("CLOSED"); }
            final Iterable<Card> received = bottom ? currentRequest.hand() : read(() -> currentOwner.getPlayer().getCardsIn(ZoneType.Hand));
            if (!work()) { throw new Missing(reason()); }
            bindings = new LinkedHashMap<>();
            captured = cards(received, bindings, true);
        } catch (Missing missing) { return freezeHand(unavailable(missing.reason), null); }
        catch (RuntimeException failure) { failed(failure); return freezeHand(unavailable(readable() ? "CAPTURE_FAILED" : reason()), null); }
        return freezeHand(captured, bindings);
    }
    private Map<String, Object> freezeHand(Map<String, Object> captured, Map<Long, Card> bindings) {
        synchronized (lifetime) {
            // Only root-free tokens/flags under this lock; native getters may be paused outside it.
            if (retired || callbackClosed || !recordingPermission.isOpen() || !controlPermission.isOpen()) { return unavailable("CLOSED"); }
            frozenHand = captured; entryBindings = bindings; return captured;
        }
    }

    Map<String, Object> batchResult(CardCollectionView returned) {
        if (!bottom || !coordinatorThread()) { return Map.of("kind", "BATCH", "items", unavailable("UNSUPPORTED")); }
        final Map<Long, Card> bindings;
        synchronized (lifetime) {
            if (retired || callbackClosed || resultClaimed) {
                return returned == null ? Map.of("kind", "NULL_BATCH") : Map.of("kind", "BATCH", "items", unavailable("CLOSED"));
            }
            resultClaimed = true;
            bindings = entryBindings;
        }
        return returned == null ? Map.of("kind", "NULL_BATCH") : Map.of("kind", "BATCH", "items", cards(returned, bindings, false));
    }

    private boolean coordinatorThread() { return Thread.currentThread().getId() == nativeThread; }

    private Map<String, Object> ref(Card card, Map<Long, Card> bindings, boolean bindEntry) {
        if (!work()) { throw new Missing(reason()); }
        final Game expectedGame = game;
        if (card == null || read(card::getGame) != expectedGame || read(card::isLKI)) { throw new Missing("UNBOUND_REFERENCE"); }
        final long id = read(card::getId);
        if (!readable()) { throw new Missing(reason()); }
        // This prepaid reference-binding slot compares exact received instances, never global card-ID lookup.
        if (bindings != null) {
            final Card original = bindings.get(id);
            if (original != null && original != card) { throw new Missing("UNBOUND_REFERENCE"); }
            if (bindEntry) { bindings.put(id, card); }
        }
        return Map.of("type", "CARD", "id", id);
    }
    private Map<String, Object> cards(Iterable<Card> source, Map<Long, Card> bindings, boolean bindEntry) {
        if (!work()) { return unavailable(reason()); }
        final List<Object> items = new ArrayList<>();
        try {
            final Iterator<Card> cursor = read(source::iterator);
            while (read(cursor::hasNext)) {
                final Card current = read(cursor::next);
                final Map<String, Object> reference = ref(current, bindings, bindEntry);
                if (!work()) { throw new Missing(reason()); }
                items.add(reference);
                if (items.size() == MAX_ITEMS) { return readable() ? projection("PREFIX", items, "PREFIX_LIMIT") : unavailable(reason()); }
            }
            return readable() ? projection("COMPLETE", items, null) : unavailable(reason());
        } catch (Missing missing) {
            return !open() ? unavailable("CLOSED") : projection("PREFIX", items, missing.reason);
        } catch (RuntimeException failure) {
            failed(failure);
            return readable() ? projection("PREFIX", items, "CAPTURE_FAILED") : unavailable(reason());
        }
    }
}
