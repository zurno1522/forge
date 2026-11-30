package forge.ai;

import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.ToLongFunction;

/** Named, identity-based boundary footprints; never an all-instant heap peak. */
public final class BoundaryFootprint {
    public enum Family { JSON, INDEX, SHALLOW }
    public record Root(Object value, Family family) { }
    private record Pending(Object value, boolean listStorageSentinel, Family family) { }
    private static boolean sentinel(Object value, String type, String name) {
        try {
            var field = Class.forName(type, false, BoundaryFootprint.class.getClassLoader()).getDeclaredField(name);
            return field.trySetAccessible() && field.get(null) == value;
        } catch (ReflectiveOperationException error) { return false; }
    }
    private static boolean engine(Object value) {
        for (Class<?> type = value.getClass(); type != null; type = type.getSuperclass()) {
            String name = type.getName();
            if (name.startsWith("forge.game.") || name.equals("forge.ai.PlayerControllerAi")
                    || name.equals("forge.ai.AiController") || name.equals("forge.LobbyPlayer")) { return true; }
        }
        return false;
    }
    private static boolean immutableNumber(Object value) {
        Class<?> type = value.getClass();
        return type == Byte.class || type == Short.class || type == Integer.class || type == Long.class
                || type == Float.class || type == Double.class || type == BigInteger.class || type == BigDecimal.class
                || type.getNestHost() == AiDecisionEvent.class
                && type.getName().equals(AiDecisionEvent.class.getName() + "$FrozenNumber");
    }
    private static boolean allowed(Object value, Family family) {
        if (value instanceof Number && !immutableNumber(value)) {
            return family == Family.INDEX && (value.getClass() == AtomicLong.class || value.getClass() == AtomicInteger.class);
        }
        if (family == Family.INDEX && value.getClass() == Object.class
                && (sentinel(value, "java.util.HashSet", "PRESENT") || sentinel(value, "java.util.IdentityHashMap", "NULL_KEY"))) { return true; }
        if (value instanceof String || value instanceof Boolean || immutableNumber(value) || value.getClass().isArray()
                || value instanceof Map<?, ?> || value instanceof Collection<?> || value instanceof Map.Entry<?, ?>) { return true; }
        return family == Family.INDEX && (value.getClass() == AiActionReference.class || value instanceof Enum<?> || List.of("forge.ai.AiContextDisclosures$Proof",
                "forge.ai.AiInputAdmission", "forge.ai.AiInputCaptureConfig").contains(value.getClass().getName()));
    }
    public static Map<String, Object> measure(Map<String, Root> roots, ToLongFunction<Object> size, int limit) {
        return measure(roots, size, limit, null);
    }
    public static Map<String, Object> measure(Map<String, Root> roots, ToLongFunction<Object> size, int limit, OwnerFieldPolicy policy) {
        if (limit < 1 || roots.isEmpty()) { throw new IllegalArgumentException("Positive limit and named roots required"); }
        var membership = new IdentityHashMap<Object, BitSet>();
        var sizes = new IdentityHashMap<Object, Long>();
        var names = new ArrayList<>(roots.keySet());
        var perRoot = new LinkedHashMap<String, Object>();
        var issues = new ArrayList<Map<String, Object>>();
        try {
            for (int index = 0; index < names.size(); index++) {
                String name = names.get(index); Root root = roots.get(name);
                var seen = new IdentityHashMap<Object, Integer>();
                var fenced = new IdentityHashMap<Object, Boolean>();
                var opaque = new IdentityHashMap<Object, Boolean>();
                var borrowedMarkers = new IdentityHashMap<Object, Boolean>();
                var fieldFences = new LinkedHashMap<String, Long>();
                var classifications = new LinkedHashMap<String, Object>();
                var ownerCounts = new LinkedHashMap<String, Long>();
                var primitiveStates = new LinkedHashMap<String, List<Map<String, Object>>>();
                var pending = new ArrayDeque<Pending>();
                if (root.value != null) { pending.add(new Pending(root.value, false, root.family)); }
                long bytes = 0, edges = 0, references = 0, opaqueEdges = 0;
                try {
                    scan: while (!pending.isEmpty()) {
                        if (++references > limit) { issues.add(Map.of("root", name, "reason", "REFERENCE_LIMIT")); break; }
                        var itemAt = pending.removeFirst(); Object value = itemAt.value;
                        Family family = itemAt.family;
                        if (engine(value)) {
                            edges++; fenced.put(value, true);
                            if (family != Family.INDEX) { issues.add(Map.of("root", name, "reason", "ENGINE_REFERENCE", "type", value.getClass().getName())); }
                            continue;
                        }
                        boolean implementationSentinel = itemAt.listStorageSentinel && sentinel(value, "java.util.ImmutableCollections", "EMPTY");
                        var rules = policy == null || family != Family.INDEX ? null : policy.rules(value.getClass());
                        if (rules != null && !policy.valid(value.getClass())) {
                            issues.add(Map.of("root", name, "reason", "OWNER_SCHEMA_MISMATCH", "type", value.getClass().getName())); continue;
                        }
                        boolean borrowedMarker = family == Family.INDEX && borrowedMarkers.containsKey(value);
                        if (family != Family.SHALLOW && rules == null && !implementationSentinel && !borrowedMarker && !allowed(value, family)) {
                            issues.add(Map.of("root", name, "reason", "UNSUPPORTED_TYPE", "type", value.getClass().getName())); continue;
                        }
                        Integer previous = seen.get(value); int bit = 1 << family.ordinal();
                        if (previous != null && (previous & bit) != 0) { continue; }
                        seen.put(value, (previous == null ? 0 : previous) | bit);
                        if (seen.size() > limit) { issues.add(Map.of("root", name, "reason", "TRAVERSAL_LIMIT")); break; }
                        Long count = sizes.get(value);
                        if (count == null) { count = size.applyAsLong(value); if (count < 0) { throw new IllegalStateException("Negative object size"); } sizes.put(value, count); }
                        if (previous == null) { bytes += count; }
                        membership.computeIfAbsent(value, ignored -> new BitSet()).set(index);
                        if (family == Family.SHALLOW || borrowedMarker || value instanceof Enum<?>) { continue; }
                        Class<?> type = value.getClass();
                        var states = new LinkedHashMap<String, Object>();
                        if (rules != null) {
                            var description = new LinkedHashMap<String, Object>();
                            rules.forEach((field, rule) -> description.put(field, Map.of("type", rule.type(), "edge", rule.edge().name())));
                            classifications.put(type.getName(), description); ownerCounts.merge(type.getName(), 1L, Long::sum);
                            primitiveStates.computeIfAbsent(type.getName(), ignored -> new ArrayList<>()).add(states);
                        }
                        if (type.isArray()) {
                            if (!type.getComponentType().isPrimitive()) {
                                for (int i = 0; i < Array.getLength(value); i++) {
                                    if (++references > limit) { issues.add(Map.of("root", name, "reason", "REFERENCE_LIMIT")); break scan; }
                                    Object item = Array.get(value, i);
                                    if (item != null) {
                                        if (pending.size() >= limit) { issues.add(Map.of("root", name, "reason", "REFERENCE_QUEUE_LIMIT")); break scan; }
                                        pending.add(new Pending(item, false, family));
                                    }
                                }
                            }
                        } else {
                            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                                for (var field : current.getDeclaredFields()) {
                                    if (Modifier.isStatic(field.getModifiers()) || rules == null && field.getType().isPrimitive()) { continue; }
                                    if (!field.trySetAccessible()) { issues.add(Map.of("root", name, "reason", "INACCESSIBLE_FIELD", "field", field.toString())); continue; }
                                    try {
                                        if (++references > limit) { issues.add(Map.of("root", name, "reason", "REFERENCE_LIMIT")); break scan; }
                                        Object item = field.get(value);
                                        Family childFamily = family;
                                        if (rules != null) {
                                            var rule = rules.get(field.getName());
                                            if (rule.edge() == OwnerFieldPolicy.Edge.INLINE) { states.put(field.getName(), item); continue; }
                                            String label = type.getName() + "." + field.getName() + ":" + rule.edge().name();
                                            if (item != null && (rule.edge() == OwnerFieldPolicy.Edge.MARKER || rule.edge() == OwnerFieldPolicy.Edge.BORROWED_MARKER)) {
                                                if (item.getClass() != Object.class) { issues.add(Map.of("root", name, "reason", "MARKER_FIELD_MISMATCH", "field", label)); continue; }
                                                fieldFences.merge(label, 1L, Long::sum);
                                            }
                                            if (item != null && rule.edge() == OwnerFieldPolicy.Edge.BORROWED_IDENTITY_KEYS) {
                                                if (item.getClass() != IdentityHashMap.class) { issues.add(Map.of("root", name, "reason", "IDENTITY_MAP_MISMATCH", "field", label)); continue; }
                                                var tableField = IdentityHashMap.class.getDeclaredField("table");
                                                if (!tableField.trySetAccessible()) { issues.add(Map.of("root", name, "reason", "INACCESSIBLE_IDENTITY_TABLE", "field", label)); continue; }
                                                Object[] table = (Object[]) tableField.get(item);
                                                if (references + table.length / 2L > limit) { issues.add(Map.of("root", name, "reason", "IDENTITY_TABLE_LIMIT", "field", label)); break scan; }
                                                references += table.length / 2L;
                                                for (int slot = 0; slot < table.length; slot += 2) {
                                                    Object key = table[slot];
                                                    if (key != null) {
                                                        if (key.getClass() != Object.class) { issues.add(Map.of("root", name, "reason", "IDENTITY_KEY_MISMATCH", "field", label)); }
                                                        else { borrowedMarkers.put(key, true); }
                                                    }
                                                }
                                                fieldFences.merge(label, 1L, Long::sum);
                                            }
                                            if (item != null && (rule.edge() == OwnerFieldPolicy.Edge.WRITER_FENCE
                                                    || rule.edge() == OwnerFieldPolicy.Edge.SUBSCRIPTION_FENCE
                                                    || rule.edge() == OwnerFieldPolicy.Edge.DIAGNOSTIC_FENCE)) {
                                                opaqueEdges++; opaque.put(item, true); fieldFences.merge(label, 1L, Long::sum); continue;
                                            }
                                            if (item != null && rule.edge() == OwnerFieldPolicy.Edge.ENGINE && !engine(item)) {
                                                issues.add(Map.of("root", name, "reason", "ENGINE_FIELD_MISMATCH", "field", label)); continue;
                                            }
                                            if (item != null && (rule.edge() == OwnerFieldPolicy.Edge.ENGINE || rule.edge() == OwnerFieldPolicy.Edge.BORROWED_INDEX)) {
                                                fieldFences.merge(label, 1L, Long::sum);
                                            }
                                            childFamily = rule.edge() == OwnerFieldPolicy.Edge.JSON ? Family.JSON
                                                    : rule.edge() == OwnerFieldPolicy.Edge.SHALLOW || rule.edge() == OwnerFieldPolicy.Edge.MARKER
                                                    || rule.edge() == OwnerFieldPolicy.Edge.BORROWED_MARKER ? Family.SHALLOW : Family.INDEX;
                                        }
                                        boolean storage = current.getName().equals("java.util.ImmutableCollections$List12") && field.getName().equals("e1");
                                        if (item != null) {
                                            if (pending.size() >= limit) { issues.add(Map.of("root", name, "reason", "REFERENCE_QUEUE_LIMIT")); break scan; }
                                            pending.add(new Pending(item, storage, childFamily));
                                        }
                                    }
                                    catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
                                }
                            }
                        }
                    }
                    var row = new LinkedHashMap<String, Object>();
                    row.put("family", root.family.name()); row.put("visitedBytes", bytes);
                    row.put("referencesExamined", references);
                    row.put("excludedEngineIdentities", fenced.size()); row.put("excludedEngineEdges", edges);
                    if (policy != null) {
                        row.put("excludedOpaqueIdentities", opaque.size()); row.put("excludedOpaqueEdges", opaqueEdges);
                        row.put("fieldEdges", fieldFences); row.put("ownerFieldPolicies", classifications);
                        row.put("ownerInstanceCounts", ownerCounts); row.put("ownerPrimitiveStates", primitiveStates);
                        row.put("borrowedIdentityKeyMarkers", borrowedMarkers.size());
                    }
                    perRoot.put(name, row);
                } finally { pending.clear(); seen.clear(); fenced.clear(); opaque.clear(); borrowedMarkers.clear(); }
            }
            long union = 0, shared = 0; long[] exclusive = new long[names.size()];
            var multiplicities = new LinkedHashMap<String, Long>();
            for (var entry : membership.entrySet()) {
                long count = sizes.get(entry.getKey()); int n = entry.getValue().cardinality(); union += count;
                multiplicities.merge(Integer.toString(n), count, Long::sum);
                if (n > 1) { shared += count; } else { exclusive[entry.getValue().nextSetBit(0)] += count; }
            }
            boolean complete = issues.isEmpty();
            for (int i = 0; i < names.size(); i++) {
                @SuppressWarnings("unchecked") var row = (Map<String, Object>) perRoot.get(names.get(i));
                row.put("reachableBytes", complete ? row.get("visitedBytes") : null);
                row.put("exclusiveWithinDeclaredSetBytes", complete ? exclusive[i] : null);
            }
            var result = new LinkedHashMap<String, Object>();
            result.put("scope", "NAMED_BOUNDARY_REACHABILITY_NOT_TRANSIENT_PEAK"); result.put("complete", complete);
            result.put("unionBytes", complete ? union : null); result.put("sharedBytes", complete ? shared : null);
            result.put("partialVisitedUnionBytes", union); result.put("bytesByRootMultiplicity", complete ? multiplicities : null);
            result.put("roots", perRoot); result.put("issues", issues); return result;
        } finally { membership.clear(); sizes.clear(); }
    }
}
