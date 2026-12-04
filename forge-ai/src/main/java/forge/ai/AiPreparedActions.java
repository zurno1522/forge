package forge.ai;

import forge.game.spellability.SpellAbility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Already captured aliases/metadata, borrowed by the existing action protocol; never a native return list. */
final class AiPreparedActions {
    static final int MAX_ACTIONS = 64;
    private final List<Binding> bindings;
    private final List<Map<String, Object>> selected;

    static final class Binding {
        private final Map<String, Object> identity;
        private final SpellAbility alias;
        private final AiTargetProvenance provenance = new AiTargetProvenance();
        Map<String, Object> identity() { return identity; }
        SpellAbility alias() { return alias; }
        AiTargetProvenance provenance() { return provenance.snapshot(); }

        private Binding(final String decisionId, final long playerId, final int index,
                final long abilityId, final long sourceId, final String kind, final SpellAbility alias) {
            this.alias = alias;
            final Map<String, Object> value = new LinkedHashMap<>();
            value.put("executionSchemaVersion", 1); value.put("decisionId", decisionId); value.put("playerId", playerId);
            value.put("actionId", decisionId + ":" + index); value.put("abilityId", abilityId);
            value.put("sourceId", sourceId); value.put("kind", kind);
            identity = AiDecisionEvent.freezeMap(value);
        }
    }

    private AiPreparedActions(final List<Binding> owned) {
        bindings = List.copyOf(owned); // Only our own capped builder collection, never a caller's native list.
        final List<Map<String, Object>> rows = new ArrayList<>();
        for (final Binding binding : bindings) {
            final Map<String, Object> row = new LinkedHashMap<>();
            for (final String field : List.of("actionId", "abilityId", "sourceId", "kind")) { row.put(field, binding.identity.get(field)); }
            rows.add(AiDecisionEvent.freezeMap(row));
        }
        selected = List.copyOf(rows);
    }

    List<Map<String, Object>> selectedActions() { return selected; }
    List<Binding> bindings() { return bindings; }

    /** Native coordinator only. Capture charges before enrollment; no optional engine getters run here. */
    static final class Builder {
        private final String decisionId;
        private final long playerId;
        private final List<Binding> entries = new ArrayList<>();
        private boolean closed;

        Builder(final String decisionId, final long playerId) {
            final String prefix = playerId + ":";
            if (decisionId == null || !decisionId.startsWith(prefix)) { throw new IllegalArgumentException("Invalid selected-action parent"); }
            final String suffix = decisionId.substring(prefix.length());
            if (!Long.toString(Long.parseLong(suffix)).equals(suffix)) { throw new IllegalArgumentException("Invalid native decision sequence"); }
            this.decisionId = decisionId; this.playerId = playerId;
        }

        boolean add(final long abilityId, final long sourceId, final String kind, final SpellAbility alias) {
            if (closed) { return false; }
            if (entries.size() == MAX_ACTIONS || alias == null
                    || !("LAND".equals(kind) || "SPELL".equals(kind) || "ABILITY".equals(kind))) {
                refuse(); return false;
            }
            entries.add(new Binding(decisionId, playerId, entries.size(), abilityId, sourceId, kind, alias));
            return true;
        }

        void refuse() { entries.clear(); closed = true; }

        AiPreparedActions finish() {
            if (closed) { return null; }
            try { return new AiPreparedActions(entries); }
            finally { refuse(); }
        }
    }
}
