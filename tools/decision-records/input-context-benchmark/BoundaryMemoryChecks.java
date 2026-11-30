package forge.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Assertions against the actual size agent/walker, independent of measured fixture costs. */
public final class BoundaryMemoryChecks {
    private static int passed;
    private static void require(boolean yes, String reason) { if (!yes) { throw new AssertionError(reason); } passed++; }
    private static Map<String, Object> graph(Map<String, BoundaryFootprint.Root> roots) {
        return BoundaryFootprint.measure(roots, BoundaryMemoryAgent.instrumentation::getObjectSize, 10000);
    }
    private static BoundaryFootprint.Root json(Object value) { return new BoundaryFootprint.Root(value, BoundaryFootprint.Family.JSON); }
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("blocked")) {
            var report = graph(Map.of("text", json(new String(new char[]{'x'}))));
            require(Boolean.FALSE.equals(report.get("complete")) && report.get("unionBytes") == null, "Inaccessible fields must invalidate exact totals");
            System.out.println("PASS checks=" + passed); return;
        }
        byte[] value = {1, 2}; long bytes = BoundaryMemoryAgent.instrumentation.getObjectSize(value);
        var same = graph(Map.of("a", json(value), "b", json(value), "c", json(value)));
        require(Boolean.TRUE.equals(same.get("complete")), "Alias graph incomplete");
        require(same.get("unionBytes").equals(bytes), "Alias counted repeatedly");
        require(same.get("sharedBytes").equals(bytes), "Three-way sharing counted as pair sums");
        require(((Map<?, ?>) same.get("bytesByRootMultiplicity")).get("3").equals(bytes), "Missing three-way membership");
        var different = graph(Map.of("a", json(value), "b", json(new byte[]{1, 2})));
        require(different.get("unionBytes").equals(2 * bytes) && different.get("sharedBytes").equals(0L), "Equal copies collapsed by equals");
        Object[] cycle = new Object[1]; cycle[0] = cycle;
        require(graph(Map.of("cycle", json(cycle))).get("unionBytes").equals(BoundaryMemoryAgent.instrumentation.getObjectSize(cycle)), "Cycle not bounded by identity");
        var engine = new forge.game.MemoryEngineSentinel();
        var fence = graph(Map.of("alias", new BoundaryFootprint.Root(List.of(engine, engine), BoundaryFootprint.Family.INDEX)));
        require(Boolean.TRUE.equals(fence.get("complete")), "Declared engine fence made owned index incomplete");
        var root = (Map<?, ?>) ((Map<?, ?>) fence.get("roots")).get("alias");
        require(root.get("excludedEngineIdentities").equals(1) && root.get("excludedEngineEdges").equals(2L), "Engine edge/identity accounting differs");
        require(Boolean.FALSE.equals(graph(Map.of("engine", json(engine))).get("complete")), "Engine object accepted as detached JSON");
        var unknown = graph(Map.of("number", json(new AtomicLong(3))));
        require(Boolean.FALSE.equals(unknown.get("complete")) && unknown.get("unionBytes") == null, "Legacy mutable number claimed exact detached footprint");
        final Number engineOwner = new Number() {
            private final Object owner = engine;
            public int intValue() { return 3; } public long longValue() { return 3; }
            public float floatValue() { return 3; } public double doubleValue() { return 3; }
            @Override public String toString() { return owner == null ? "0" : "3"; }
        };
        var detached = new AiDecisionEvent(Map.of("number", engineOwner)).data();
        require(detached.get("number") != engineOwner && Boolean.TRUE.equals(graph(Map.of("snapshot", json(detached))).get("complete")),
                "Frozen custom number retained an engine-owning source or was not recognized");
        require(Boolean.TRUE.equals(graph(Map.of("cell", new BoundaryFootprint.Root(new AtomicLong(3), BoundaryFootprint.Family.INDEX))).get("complete")), "Owned counter cell rejected");
        final var reference = new AiActionReference("1:1", "1:1:0");
        require(Boolean.TRUE.equals(graph(Map.of("reference", new BoundaryFootprint.Root(reference, BoundaryFootprint.Family.INDEX))).get("complete")), "Typed index reference rejected");
        require(Boolean.FALSE.equals(graph(Map.of("reference", json(reference))).get("complete")), "Index adapter conferred detached JSON trust");
        Object opaque = new Object() { @Override public String toString() { throw new AssertionError("Do not stringify target"); } };
        require(Boolean.FALSE.equals(graph(Map.of("opaque", json(opaque))).get("complete")), "Opaque object accepted");
        require(Boolean.TRUE.equals(graph(Map.of("single", json(List.of("one")))).get("complete")), "List12 storage sentinel rejected");
        require(Boolean.FALSE.equals(graph(Map.of("pair", json(List.of("one", opaque)))).get("complete")), "Actual second list value mistaken for storage sentinel");
        var limited = BoundaryFootprint.measure(Map.of("list", json(List.of(new byte[1], new byte[2]))), BoundaryMemoryAgent.instrumentation::getObjectSize, 1);
        require(Boolean.FALSE.equals(limited.get("complete")) && limited.get("unionBytes") == null, "Traversal truncation became an exact smaller graph");
        Object[] fanout = new Object[1000]; java.util.Arrays.fill(fanout, value);
        require(Boolean.FALSE.equals(BoundaryFootprint.measure(Map.of("fanout", json(fanout)), BoundaryMemoryAgent.instrumentation::getObjectSize, 10).get("complete")), "Reference queue was not bounded independently of identity count");
        try { BoundaryFootprint.measure(Map.of("array", json(value)), ignored -> { throw new IllegalStateException("size failure"); }, 10); throw new AssertionError("Sizing failure hidden"); }
        catch (IllegalStateException expected) { require(expected.getMessage().equals("size failure"), "Sizing exception replaced"); }
        require(graph(Map.of("retry", json(value))).get("unionBytes").equals(bytes), "Failed traversal contaminated retry");
        BoundaryMemorySamples.begin(true, Map.of("invalidWriter", opaque));
        BoundaryMemorySamples.writers("INJECTED_SAMPLER_FAILURE");
        var errors = BoundaryMemorySamples.finish();
        require(Boolean.FALSE.equals(errors.get(0).get("complete")), "Sampler failure hidden");
        require(errors.get(0).get("scope").equals("NAMED_BOUNDARY_REACHABILITY_NOT_TRANSIENT_PEAK") && errors.get(0).get("unionBytes") == null, "Sampler failure claimed bytes or lost its scope");
        require(BoundaryMemorySamples.retainedSlots() == 0, "Sampler failure retained roots");
        BoundaryMemorySamples.begin(true, Map.of());
        var source = new LinkedHashMap<String, Object>(); source.put("unsupported", opaque);
        BoundaryMemorySamples.enter(0, null, null, "capture"); BoundaryMemorySamples.enter(1, source, null, "freezeMap");
        BoundaryMemorySamples.exit(null, 1, true); BoundaryMemorySamples.exit(null, 0, true);
        require(BoundaryMemorySamples.finish().isEmpty() && BoundaryMemorySamples.retainedSlots() == 0, "Capture/freeze exception retained source roots");
        if (Boolean.getBoolean("forge.memory.enabled")) {
            BoundaryMemorySamples.begin(true, Map.of());
            try { new AiDecisionEvent(source); throw new AssertionError("Unsupported native value accepted"); }
            catch (IllegalArgumentException expected) { require(expected.getMessage().contains("Decision telemetry requires JSON values"), "Agent masked original freeze exception"); }
            require(BoundaryMemorySamples.finish().isEmpty() && BoundaryMemorySamples.retainedSlots() == 0, "Instrumented failed freeze retained source");
        }
        System.out.println("PASS checks=" + passed);
    }
}
