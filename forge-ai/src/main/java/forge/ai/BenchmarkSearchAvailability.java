package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.spellability.SpellAbility;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Original-controller observations only. A live ability never crosses a progress snapshot. */
final class BenchmarkSearchAvailability {
    private final Map<String, Long> skipped = new TreeMap<>();
    private final Map<String, Long> attacks = new TreeMap<>();
    private final List<Return> returns = new ArrayList<>();
    private String bypass;
    private boolean expired;
    private Return current, pending;
    private SpellAbility proposed, selected;

    static final class Return {
        private final String route;
        private String selection = "UNOBSERVED", play = "UNOBSERVED";

        Return(String route) { this.route = route; }

        void played(boolean success) { play = success ? "SUCCEEDED" : "FAILED"; }
        void error() { play = "ERROR"; }

        Map<String, String> snapshot() {
            return Map.of("route", route, "selection", selection, "play", play);
        }
    }

    void begin() {
        clear();
        bypass = "BYPASS";
        expired = false;
    }

    void heuristic() {
        if ("BYPASS".equals(bypass)) { bypass = "INELIGIBLE"; }
    }

    void skip(String reason) { bypass = reason; }
    void skipAttack(String reason) { attacks.merge(reason, 1L, Long::sum); }

    void returned(String route, FlatMonteCarloPicker.Result result) {
        final Return row = new Return(route);
        returns.add(row);
        if (!"ATTACK".equals(route)) {
            current = row;
            proposed = result.choice;
        }
    }

    void expired() { expired = true; }

    void finish(List<SpellAbility> chosen, String failure) {
        final String interruption = failure != null ? failure : expired ? "AI_TIMEOUT" : null;
        if (current == null) {
            skipped.merge(interruption == null ? bypass : interruption, 1L, Long::sum);
        } else if (interruption != null) {
            current.selection = interruption;
        } else if (chosen == null || chosen.isEmpty()) {
            current.selection = proposed == null ? "PASS" : "DROPPED";
        } else {
            selected = chosen.get(0);
            current.selection = proposed == selected ? "SAME_ABILITY" : "OTHER_ABILITY";
            pending = current;
        }
        current = null;
        proposed = null;
    }

    Return execution(SpellAbility ability) {
        // Consume once, even on a mismatch. Never attribute a later use of the same object.
        final Return match = selected == ability ? pending : null;
        pending = null;
        selected = null;
        return match;
    }

    private void clear() {
        current = pending = null;
        proposed = selected = null;
    }

    Map<String, Object> drain() {
        final var snapshot = Map.<String, Object>of("prioritySkips", Map.copyOf(skipped),
                "attackSkips", Map.copyOf(attacks), "returns", returns.stream().map(Return::snapshot).toList());
        skipped.clear();
        attacks.clear();
        returns.clear();
        clear();
        return snapshot;
    }
}
