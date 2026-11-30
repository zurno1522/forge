package forge.ai;

import java.util.LinkedHashMap;
import java.util.Map;

/** Independent byte/alias, field-schema, edge-family and opaque-fence assertions. */
public final class OwnerMemoryChecks {
    private static int checks;
    private static void require(boolean yes, String message) { if (!yes) { throw new AssertionError(message); } checks++; }
    private static final class Holder {
        Object index, json, fence; long sequence = 7;
    }
    private static Map<String, OwnerFieldPolicy.Rule> rules() {
        return new LinkedHashMap<>(Map.of(
                "index", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.INDEX),
                "json", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.JSON),
                "fence", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.SUBSCRIPTION_FENCE),
                "sequence", new OwnerFieldPolicy.Rule("long", OwnerFieldPolicy.Edge.INLINE)));
    }
    private static Map<String, Object> graph(Holder holder, Map<String, OwnerFieldPolicy.Rule> fields) {
        return BoundaryFootprint.measure(Map.of("owner", new BoundaryFootprint.Root(holder, BoundaryFootprint.Family.INDEX)),
                BoundaryMemoryAgent.instrumentation::getObjectSize, 10000, new OwnerFieldPolicy(Map.of(Holder.class, fields)));
    }
    public static void main(String[] args) {
        Holder holder = new Holder(); byte[] bytes = new byte[19]; holder.index = bytes; holder.json = bytes;
        holder.fence = new Object() { @Override public String toString() { throw new AssertionError("Do not stringify fence"); } };
        var report = graph(holder, rules());
        require(Boolean.TRUE.equals(report.get("complete")), "Typed holder incomplete");
        long expected = BoundaryMemoryAgent.instrumentation.getObjectSize(holder) + BoundaryMemoryAgent.instrumentation.getObjectSize(bytes);
        require(report.get("unionBytes").equals(expected), "Shared different-family child counted twice or fence traversed");
        var root = (Map<?, ?>) ((Map<?, ?>) report.get("roots")).get("owner");
        require(root.get("excludedOpaqueIdentities").equals(1) && root.get("excludedOpaqueEdges").equals(1L), "Opaque field fence missing");
        var missing = rules(); missing.remove("sequence");
        require(Boolean.FALSE.equals(graph(holder, missing).get("complete")) && graph(holder, missing).get("unionBytes") == null,
                "Unclassified primitive field silently accepted");
        var retyped = rules(); retyped.put("index", new OwnerFieldPolicy.Rule("java.util.Map", OwnerFieldPolicy.Edge.INDEX));
        require(Boolean.FALSE.equals(graph(holder, retyped).get("complete")), "Retyped field silently accepted");
        var wrongInline = rules(); wrongInline.put("sequence", new OwnerFieldPolicy.Rule("long", OwnerFieldPolicy.Edge.INDEX));
        require(Boolean.FALSE.equals(graph(holder, wrongInline).get("complete")), "Primitive edge misclassified");
        var engine = new forge.game.MemoryEngineSentinel();
        holder.index = Map.of("engine", engine); holder.json = holder.index;
        var mixed = graph(holder, rules());
        require(Boolean.FALSE.equals(mixed.get("complete")) && mixed.get("unionBytes") == null, "Index visit bypassed stricter JSON validation");
        holder.json = null;
        require(Boolean.TRUE.equals(graph(holder, rules()).get("complete")), "Index engine fence rejected");
        var engineRule = rules(); engineRule.put("index", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.ENGINE));
        holder.index = engine;
        require(Boolean.TRUE.equals(graph(holder, engineRule).get("complete")), "Typed engine field rejected");
        holder.index = "not-engine";
        require(Boolean.FALSE.equals(graph(holder, engineRule).get("complete")), "Engine field accepted non-engine referent");
        holder.index = new java.util.concurrent.atomic.AtomicLong(3); holder.json = holder.index;
        require(Boolean.FALSE.equals(graph(holder, rules()).get("complete")), "Raw mutable Number granted JSON trust");
        var ordinary = BoundaryFootprint.measure(Map.of("owner", new BoundaryFootprint.Root(holder, BoundaryFootprint.Family.INDEX)),
                BoundaryMemoryAgent.instrumentation::getObjectSize, 10000);
        require(Boolean.FALSE.equals(ordinary.get("complete")), "Typed adapter leaked into default traversal");
        holder.index = bytes; holder.json = bytes;
        var aliased = BoundaryFootprint.measure(Map.of("owner", new BoundaryFootprint.Root(holder, BoundaryFootprint.Family.INDEX),
                "consumer", new BoundaryFootprint.Root(bytes, BoundaryFootprint.Family.JSON)),
                BoundaryMemoryAgent.instrumentation::getObjectSize, 10000, new OwnerFieldPolicy(Map.of(Holder.class, rules())));
        require(aliased.get("unionBytes").equals(expected) && aliased.get("sharedBytes").equals(BoundaryMemoryAgent.instrumentation.getObjectSize(bytes)),
                "Cross-root owner/consumer sharing incorrect");
        var markerRules = rules(); markerRules.put("index", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.BORROWED_IDENTITY_KEYS));
        Object marker = new Object(); var identities = new java.util.IdentityHashMap<Object, Object>(); identities.put(marker, "origin");
        holder.index = identities; holder.json = null;
        require(Boolean.TRUE.equals(graph(holder, markerRules).get("complete")), "Declared borrowed identity key rejected");
        holder.json = marker;
        require(Boolean.FALSE.equals(graph(holder, markerRules).get("complete")), "Borrowed identity marker granted JSON trust");
        holder.json = null; holder.index = Map.of(marker, "origin");
        require(Boolean.FALSE.equals(graph(holder, markerRules).get("complete")), "Marker field accepted wrong map implementation");
        identities.clear(); identities.put("unexpected-string-key", "origin"); holder.index = identities;
        require(Boolean.FALSE.equals(graph(holder, markerRules).get("complete")), "Non-marker identity key silently accepted");
        identities.clear(); identities.put(marker, "origin"); holder.json = new Object();
        require(Boolean.FALSE.equals(graph(holder, markerRules).get("complete")), "Unrelated opaque object gained marker permission");
        var sparse = BoundaryFootprint.measure(Map.of("sparse", new BoundaryFootprint.Root(new Object[100000], BoundaryFootprint.Family.INDEX)),
                BoundaryMemoryAgent.instrumentation::getObjectSize, 10);
        require(Boolean.FALSE.equals(sparse.get("complete")) && sparse.get("unionBytes") == null, "Sparse array reference work was unbounded");
        var markerField = rules(); markerField.put("index", new OwnerFieldPolicy.Rule("java.lang.Object", OwnerFieldPolicy.Edge.MARKER));
        holder.index = marker; holder.json = null;
        require(Boolean.TRUE.equals(graph(holder, markerField).get("complete")), "Exact field-owned marker rejected");
        holder.index = "unexpected";
        require(Boolean.FALSE.equals(graph(holder, markerField).get("complete")), "Marker field accepted another runtime type");
        System.out.println("PASS owner checks=" + checks);
    }
}
