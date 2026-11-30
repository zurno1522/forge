package forge.view;

import forge.ai.BoundaryFootprint;
import forge.ai.BoundaryMemorySamples;
import forge.game.Game;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Explicit memory-fixture owner, never part of Forge's production dependency graph. */
public final class TraceMemoryProbeSink implements AutoCloseable {
    private final SimulationTraceWriter full, filtered;
    private final SimulationTraceCollector collector;
    public TraceMemoryProbeSink(Game game, Path main, Path decisions) throws IOException {
        this(game, main, decisions, Map.of());
    }
    public TraceMemoryProbeSink(Game game, Path main, Path decisions, Map<forge.LobbyPlayer, Integer> participants) throws IOException {
        full = SimulationTraceWriter.open(main.toString()); filtered = SimulationTraceWriter.open(decisions.toString());
        collector = new SimulationTraceCollector(game, full, filtered, 1, participants, null, null, null); collector.attach();
    }
    public Map<String, Object> writers() { return Map.of("full", full, "filtered", filtered); }
    public void flush() throws IOException { full.flush(); filtered.flush(); }
    public void breakFullWriter() throws IOException { full.close(); }
    public boolean failed() { try { collector.checkHealthy(); return false; } catch (IOException expected) { return true; } }
    public Map<String, Integer> indexSizes() {
        var result = new LinkedHashMap<String, Integer>();
        for (String name : new String[]{"unstartedActions", "stackActions", "completedStacks", "abilityToStack", "mulligansByPlayer"}) {
            Object value = BoundaryMemorySamples.field(collector, name);
            result.put(name, value instanceof Map<?, ?> map ? map.size() : ((java.util.Set<?>) value).size());
        }
        return result;
    }
    public void sampleIndexes(String boundary) {
        sampleIndexes(boundary, null);
    }
    public void sampleIndexes(String boundary, Object retainedSelectedAction) {
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
        for (String name : new String[]{"unstartedActions", "stackActions", "completedStacks", "abilityToStack", "mulligansByPlayer"}) {
            roots.put(name, new BoundaryFootprint.Root(BoundaryMemorySamples.field(collector, name), BoundaryFootprint.Family.INDEX));
        }
        if (retainedSelectedAction != null) {
            roots.put("retainedSelectedAction", new BoundaryFootprint.Root(retainedSelectedAction, BoundaryFootprint.Family.JSON));
        }
        BoundaryMemorySamples.roots(boundary, roots);
    }
    public void sampleOwners(String boundary, Map<String, BoundaryFootprint.Root> existingOwners) {
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
        roots.put("collector", new BoundaryFootprint.Root(collector, BoundaryFootprint.Family.INDEX));
        roots.putAll(existingOwners);
        BoundaryMemorySamples.ownerRoots(boundary, roots);
    }
    public void sampleParents(String boundary, Map<String, BoundaryFootprint.Root> existingOwners) {
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
        roots.put("collector", new BoundaryFootprint.Root(collector, BoundaryFootprint.Family.INDEX)); roots.putAll(existingOwners);
        BoundaryMemorySamples.parentRoots(boundary, roots);
    }
    public Map<String, Object> ownerState() {
        var sources = (java.util.List<?>) BoundaryMemorySamples.field(collector, "accountingSources");
        return Map.of("closed", BoundaryMemorySamples.field(collector, "closed"), "sources", sources.size(),
                "closedSources", sources.stream().filter(s -> Boolean.TRUE.equals(BoundaryMemorySamples.field(s, "closed"))).count(),
                "failurePresent", BoundaryMemorySamples.field(collector, "failure") != null,
                "receiptClosed", BoundaryMemorySamples.field(BoundaryMemorySamples.field(collector, "accountingReceipt"), "closed"));
    }
    @Override public void close() throws IOException {
        closeWithStatus("NORMAL");
    }
    public void closeWithStatus(String status) throws IOException {
        try { collector.executionFinished(status, null); }
        finally { try { full.close(); } finally { filtered.close(); } }
    }
}
