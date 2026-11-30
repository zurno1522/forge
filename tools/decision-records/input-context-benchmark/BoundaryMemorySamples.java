package forge.ai;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Scoped development roots only. Reports contain numbers/strings, never sampled objects. */
public final class BoundaryMemorySamples {
    private record Publication(Object data) { }
    private record Write(Object writer, Object record, String method) { }
    private static final class Scope {
        boolean enabled; int captureDepth, freezeDepth; Object freezeSource;
        final Map<String, Object> writers = new LinkedHashMap<>();
        final ArrayDeque<Publication> publications = new ArrayDeque<>();
        final ArrayDeque<Write> writes = new ArrayDeque<>();
        final List<Map<String, Object>> reports = new ArrayList<>();
    }
    private static final ThreadLocal<Scope> LOCAL = new ThreadLocal<>();
    public static Object field(Object owner, String name) {
        if (owner == null) { return null; }
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try { Field f = type.getDeclaredField(name); if (!f.trySetAccessible()) { throw new IllegalStateException("Inaccessible " + f); } return f.get(owner); }
            catch (NoSuchFieldException missing) { /* superclass */ }
            catch (IllegalAccessException error) { throw new IllegalStateException(error); }
        }
        throw new IllegalStateException("Missing field " + owner.getClass().getName() + "." + name);
    }
    public static void begin(boolean enabled, Map<String, Object> writers) {
        if (LOCAL.get() != null) { throw new IllegalStateException("Previous memory scope not retired"); }
        var scope = new Scope(); scope.enabled = enabled; scope.writers.putAll(writers); LOCAL.set(scope);
    }
    private static void sample(String boundary, Supplier<Map<String, Object>> action) {
        Scope scope = LOCAL.get(); if (scope == null || !scope.enabled) { return; }
        Map<String, Object> report;
        try { report = action.get(); }
        catch (RuntimeException error) {
            report = new LinkedHashMap<>();
            report.put("scope", "NAMED_BOUNDARY_REACHABILITY_NOT_TRANSIENT_PEAK"); report.put("complete", false);
            report.put("unionBytes", null); report.put("sharedBytes", null); report.put("partialVisitedUnionBytes", null);
            report.put("bytesByRootMultiplicity", null); report.put("roots", Map.of());
            report.put("issues", List.of(Map.of("reason", "SAMPLER_FAILURE", "type", error.getClass().getName())));
        }
        report.put("boundary", boundary); scope.reports.add(report);
    }
    public static void roots(String boundary, Map<String, BoundaryFootprint.Root> roots) {
        sample(boundary, () -> BoundaryFootprint.measure(roots, BoundaryMemoryAgent.instrumentation::getObjectSize, 100000));
    }
    public static void ownerRoots(String boundary, Map<String, BoundaryFootprint.Root> roots) {
        sample(boundary, () -> BoundaryFootprint.measure(roots, BoundaryMemoryAgent.instrumentation::getObjectSize, 100000, OwnerFieldPolicy.collector()));
    }
    public static void parentRoots(String boundary, Map<String, BoundaryFootprint.Root> roots) {
        sample(boundary, () -> BoundaryFootprint.measure(roots, BoundaryMemoryAgent.instrumentation::getObjectSize, 100000, OwnerFieldPolicy.parents()));
    }
    private static Map<String, Object> writerGraph(Object record) {
        Scope scope = LOCAL.get();
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
        roots.put("record", new BoundaryFootprint.Root(record, BoundaryFootprint.Family.JSON));
        Object event = scope.publications.isEmpty() ? null : scope.publications.peek().data;
        roots.put("publishedEventData", new BoundaryFootprint.Root(event, BoundaryFootprint.Family.JSON));
        var occupancy = new LinkedHashMap<String, Object>();
        for (var entry : scope.writers.entrySet()) {
            String name = entry.getKey(); Object writer = entry.getValue(), buffered = field(writer, "writer");
            roots.put(name + ".writer", new BoundaryFootprint.Root(writer, BoundaryFootprint.Family.SHALLOW));
            roots.put(name + ".bufferedWriter", new BoundaryFootprint.Root(buffered, BoundaryFootprint.Family.SHALLOW));
            char[] chars = (char[]) field(buffered, "cb"); Object output = field(buffered, "out");
            roots.put(name + ".chars", new BoundaryFootprint.Root(chars, BoundaryFootprint.Family.JSON));
            roots.put(name + ".outputWriter", new BoundaryFootprint.Root(output, BoundaryFootprint.Family.SHALLOW));
            var state = new LinkedHashMap<String, Object>();
            state.put("charCapacity", chars == null ? 0 : chars.length);
            state.put("charactersBuffered", chars == null ? 0 : field(buffered, "nextChar"));
            state.put("closed", field(writer, "closed"));
            if (output != null) {
                Object encoder = field(output, "se"); ByteBuffer bytes = (ByteBuffer) field(encoder, "bb");
                if (!bytes.hasArray() || bytes.isDirect()) { throw new IllegalStateException("Unsupported native/opaque byte buffer"); }
                roots.put(name + ".encoder", new BoundaryFootprint.Root(encoder, BoundaryFootprint.Family.SHALLOW));
                roots.put(name + ".byteBuffer", new BoundaryFootprint.Root(bytes, BoundaryFootprint.Family.SHALLOW));
                roots.put(name + ".bytes", new BoundaryFootprint.Root(bytes.array(), BoundaryFootprint.Family.JSON));
                state.put("byteCapacity", bytes.capacity()); state.put("bytesBuffered", bytes.position());
            } else { state.put("byteCapacity", 0); state.put("bytesBuffered", 0); }
            occupancy.put(name, state);
        }
        var report = BoundaryFootprint.measure(roots, BoundaryMemoryAgent.instrumentation::getObjectSize, 100000);
        report.put("bufferOccupancy", occupancy); return report;
    }
    public static void writers(String boundary) { sample(boundary, () -> writerGraph(null)); }
    public static void enter(int kind, Object first, Object second, String method) {
        Scope scope = LOCAL.get(); if (scope == null || !scope.enabled) { return; }
        if (kind == 0) { scope.captureDepth++; }
        else if (kind == 1) { if (scope.freezeDepth++ == 0) { scope.freezeSource = first; } }
        else if (kind == 2) {
            Object data = first instanceof AiChoiceEvent e ? e.data() : first instanceof AiDecisionEvent e ? e.data()
                    : first instanceof AiActionExecutionEvent e ? e.data() : null;
            scope.publications.push(new Publication(data));
        } else {
            scope.writes.push(new Write(first, second, method));
            sample("BEFORE_" + method.toUpperCase(), () -> writerGraph(second));
        }
    }
    public static void exit(Object result, int kind, boolean failed) {
        Scope scope = LOCAL.get(); if (scope == null || !scope.enabled) { return; }
        if (kind == 0) { if (--scope.captureDepth < 0) { throw new IllegalStateException("Unbalanced capture"); } }
        else if (kind == 1) {
            if (--scope.freezeDepth < 0) { throw new IllegalStateException("Unbalanced freeze"); }
            if (scope.freezeDepth == 0) {
                try {
                    if (!failed) {
                        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
                        roots.put("freezeSource", new BoundaryFootprint.Root(scope.freezeSource, BoundaryFootprint.Family.JSON));
                        roots.put("freezeResult", new BoundaryFootprint.Root(result, BoundaryFootprint.Family.JSON));
                        boolean input = result instanceof Map<?, ?> map && AiInputContext.PROFILE.equals(map.get("profile"));
                        roots(input ? "INPUT_FREEZE" : "ENTRY_OR_EVENT_FREEZE", roots);
                    }
                } finally { scope.freezeSource = null; }
            }
        } else if (kind == 2) { scope.publications.pop(); }
        else {
            Write frame = scope.writes.peek();
            try { sample((failed ? "FAILED_" : "AFTER_") + frame.method.toUpperCase(), () -> writerGraph(frame.record)); }
            finally { scope.writes.pop(); }
        }
    }
    public static int retainedSlots() {
        Scope scope = LOCAL.get(); if (scope == null) { return 0; }
        return scope.writers.size() + scope.publications.size() + scope.writes.size() + (scope.freezeSource == null ? 0 : 1);
    }
    public static List<Map<String, Object>> finish() {
        Scope scope = LOCAL.get(); if (scope == null) { throw new IllegalStateException("No memory scope"); }
        try {
            if (scope.captureDepth != 0 || scope.freezeDepth != 0 || !scope.writes.isEmpty() || !scope.publications.isEmpty() || scope.freezeSource != null) {
                throw new IllegalStateException("Unbalanced sampler roots");
            }
            return new ArrayList<>(scope.reports);
        } finally { scope.writers.clear(); scope.publications.clear(); scope.writes.clear(); scope.freezeSource = null; scope.reports.clear(); LOCAL.remove(); }
    }
}
