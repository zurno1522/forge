package forge.view;

import forge.ai.BoundaryMemorySamples;
import java.nio.file.Files;
import java.util.Map;

/** Uses real UTF-8 writers, aliasing and close: no engine/model initialization. */
public final class WriterMemoryChecks {
    private static void require(boolean value, String message) { if (!value) { throw new AssertionError(message); } }
    public static void main(String[] args) throws Exception {
        var path = Files.createTempFile("forge-memory-buffer-", ".jsonl");
        var writer = SimulationTraceWriter.open(path.toString());
        BoundaryMemorySamples.begin(true, Map.of("one", writer, "two", writer));
        try {
            BoundaryMemorySamples.writers("BEFORE");
            writer.write(Map.of("v", "α 🧪")); BoundaryMemorySamples.writers("WRITTEN");
            writer.flush(); BoundaryMemorySamples.writers("FLUSHED");
            writer.close(); BoundaryMemorySamples.writers("CLOSED");
            var samples = BoundaryMemorySamples.finish();
            require(samples.size() == 4 && samples.stream().allMatch(s -> Boolean.TRUE.equals(s.get("complete"))), "Incomplete writer snapshots");
            require(((Number) samples.get(0).get("sharedBytes")).longValue() > 0, "Aliased buffer roots counted independently");
            for (var sample : samples) {
                var occupancy = (Map<?, ?>) sample.get("bufferOccupancy"); require(occupancy.get("one").equals(occupancy.get("two")), "Alias occupancy differs");
            }
            var before = (Map<?, ?>) ((Map<?, ?>) samples.get(0).get("bufferOccupancy")).get("one");
            var written = (Map<?, ?>) ((Map<?, ?>) samples.get(1).get("bufferOccupancy")).get("one");
            var flushed = (Map<?, ?>) ((Map<?, ?>) samples.get(2).get("bufferOccupancy")).get("one");
            var closed = (Map<?, ?>) ((Map<?, ?>) samples.get(3).get("bufferOccupancy")).get("one");
            require(((Number) before.get("charCapacity")).intValue() > 0 && ((Number) before.get("byteCapacity")).intValue() > 0, "Buffers absent before close");
            require(((Number) written.get("charactersBuffered")).intValue() > 0, "Logical occupancy was not measured");
            require(flushed.get("charactersBuffered").equals(0) && flushed.get("bytesBuffered").equals(0), "Flush retained logical content");
            require(closed.get("charCapacity").equals(0) && closed.get("byteCapacity").equals(0), "Closed buffer links still reachable");
            require(BoundaryMemorySamples.retainedSlots() == 0, "Writer fixture retained by sampler");
            System.out.println("PASS: real buffers, aliases, occupancy, flush and close");
        } finally { writer.close(); Files.deleteIfExists(path); }
    }
}
