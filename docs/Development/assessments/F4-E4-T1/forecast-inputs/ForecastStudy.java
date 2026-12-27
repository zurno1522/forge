package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.combat.Combat;
import forge.game.player.Player;
import java.util.*;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** One explicit decision on one thread. No cards, games or players escape the hooks. */
final class ForecastStudy implements AutoCloseable {
    enum Kind { LIFE, DANGER, BOARD, BASELINE, TRIAL }
    enum Outcome { BLOCKING, EMPTY, ABORTED }
    record Piece(long id, long timestamp) {}
    record Question(Kind kind, long defender, boolean serious, boolean checkDiff, int payment,
                    List<Long> opponents, Set<Piece> excluded) {}
    record Visit(long opponent, Outcome outcome, Set<Piece> available, boolean nested) {}
    record Request(Question question, List<Visit> visits, boolean returned, boolean nested) {}
    record Counts(int requests, int distinctQuestions, int visits, int skipped, int empty, int aborted,
                  int blockerTrials, int distinctPools, int nestedRequests) {}
    private record Pool(long defender, long opponent, Set<Piece> available) {}

    private static final ThreadLocal<ForecastStudy> ACTIVE = new ThreadLocal<>();
    private final long gameId;
    final boolean copy;
    final boolean worker;
    private final List<Request> requests = new ArrayList<>();
    private final Map<Long, Integer> lookups = new HashMap<>();
    private final Map<Long, Integer> computations = new HashMap<>();
    private List<Visit> visits;
    private Set<Piece> available;
    private boolean predicting;
    private long predictionNanos;

    ForecastStudy(Game game) {
        if (ACTIVE.get() != null) { throw new IllegalStateException("decision already open"); }
        gameId = game.getId();
        copy = game.isSimulationCopy();
        worker = BenchmarkCombatTiming.active();
        ACTIVE.set(this);
    }

    @Override public void close() {
        if (ACTIVE.get() != this || visits != null) { throw new IllegalStateException("wrong decision"); }
        ACTIVE.remove();
    }

    long predictionNanos() { return predictionNanos; }
    List<Request> requests() { return List.copyOf(requests); }

    private static Set<Piece> pieces(Iterable<Card> cards) {
        if (cards == null) { return Set.of(); }
        Set<Piece> keys = new HashSet<>();
        for (Card c : cards) { keys.add(new Piece(c.getId(), c.getGameTimestamp())); }
        return Set.copyOf(keys);
    }

    static void rating(Player opponent, boolean computed) {
        ForecastStudy scope = ACTIVE.get();
        if (scope == null) { return; }
        if (opponent.getGame().getId() != scope.gameId) { throw new IllegalStateException("different game"); }
        (computed ? scope.computations : scope.lookups).merge(opponent.getId(), 1, Integer::sum);
    }

    Map<Long, Integer> lookups() { return Map.copyOf(lookups); }
    Map<Long, Integer> computations() { return Map.copyOf(computations); }

    static int remaining(Kind kind, Player ai, boolean serious, boolean diff, int payment,
                         CardCollection excluded, List<Player> opponents) {
        return request(kind, ai, serious, diff, payment, excluded, opponents,
                () -> ComputerUtil.runLife(ai, serious, diff, payment, excluded, opponents));
    }

    static int request(Kind kind, Player ai, boolean serious, boolean diff, int payment,
                       CardCollection excluded, List<Player> opponents, IntSupplier compute) {
        ForecastStudy scope = ACTIVE.get();
        if (scope == null) { return compute.getAsInt(); }
        if (scope.gameId != ai.getGame().getId()) { throw new IllegalStateException("different game"); }
        Question question = new Question(kind, ai.getId(), serious, diff, payment,
                opponents.stream().map(Player::getId).toList(), pieces(excluded));
        List<Visit> parent = scope.visits;
        scope.visits = new ArrayList<>();
        boolean returned = false;
        try {
            int value = compute.getAsInt();
            returned = true;
            return value;
        } finally {
            scope.requests.add(new Request(question, List.copyOf(scope.visits), returned, parent != null));
            scope.visits = parent;
        }
    }

    static Combat visit(Player opponent, Supplier<Combat> compute) {
        ForecastStudy scope = ACTIVE.get();
        if (scope == null) { return compute.get(); }
        boolean nested = scope.predicting;
        scope.predicting = true;
        Set<Piece> previous = scope.available;
        scope.available = null;
        Outcome outcome = Outcome.ABORTED;
        long start = nested ? 0 : System.nanoTime();
        try {
            Combat value = compute.get();
            outcome = value == null ? Outcome.EMPTY : Outcome.BLOCKING;
            return value;
        } finally {
            if (!nested) { scope.predictionNanos += System.nanoTime() - start; }
            scope.visits.add(new Visit(opponent.getId(), outcome, scope.available, nested));
            scope.predicting = nested;
            scope.available = previous;
        }
    }

    static void blockers(List<Card> cards) {
        ForecastStudy scope = ACTIVE.get();
        if (scope != null) { scope.available = pieces(cards); }
    }

    Counts counts() {
        Set<Question> questions = new HashSet<>();
        Set<Pool> pools = new HashSet<>();
        int outer = 0, attempted = 0, skipped = 0, empty = 0, aborted = 0, trials = 0;
        for (Request request : requests) {
            if (!request.nested) { outer++; }
            if (!request.nested && request.returned) {
                questions.add(request.question);
                skipped += request.question.opponents.size() - request.visits.size();
            }
            // A nested request during post-combat scoring can start a new outer timer.
            for (Visit visit : request.visits) {
                if (visit.nested) { continue; }
                attempted++;
                switch (visit.outcome) {
                    case EMPTY -> empty++;
                    case ABORTED -> aborted++;
                    case BLOCKING -> {
                        trials++;
                        if (!request.nested && request.returned) {
                            pools.add(new Pool(request.question.defender, visit.opponent,
                                    Objects.requireNonNull(visit.available)));
                        }
                    }
                }
            }
        }
        return new Counts(outer, questions.size(), attempted, skipped, empty, aborted,
                trials, pools.size(), requests.size() - outer);
    }
}
