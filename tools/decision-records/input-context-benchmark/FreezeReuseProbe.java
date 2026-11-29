package forge.ai;

import com.google.gson.Gson;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Fixed detached JSON trees, not capture/game/training measurements. */
public final class FreezeReuseProbe {
    private static volatile Object retained;
    private static Map<String, Object> source(int size, boolean unknown) {
        var root = new LinkedHashMap<String, Object>();
        var cards = new ArrayList<Object>();
        for (int i = 0; i < size; i++) {
            var card = new LinkedHashMap<String, Object>();
            card.put("name", "Public card α " + i); card.put("zone", "Battlefield");
            card.put("tapped", false); card.put("power", i); card.put("toughness", i + 1);
            card.put("types", List.of("Creature", "Artifact"));
            card.put("counters", Map.of("charge", unknown ? new AtomicLong(3) : 3L));
            cards.add(card);
        }
        root.put("cards", cards); root.put("turn", 3); root.put("optional", null);
        if (unknown) { root.put("legacyNumber", new AtomicLong(7)); }
        return root;
    }
    private static Map<String, Object> operation(Map<String, Object> input, boolean repeated) {
        if (!repeated) { return new AiDecisionEvent(input).data(); }
        var envelope = new LinkedHashMap<String, Object>();
        envelope.put("status", "COMPLETED"); envelope.put("inputContext", input);
        return new AiDecisionEvent(envelope).data();
    }
    public static void main(String[] args) throws Exception {
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        if (!threads.isCurrentThreadCpuTimeSupported() || !threads.isThreadAllocatedMemorySupported()) {
            throw new IllegalStateException("Required counters unsupported");
        }
        threads.setThreadCpuTimeEnabled(true); threads.setThreadAllocatedMemoryEnabled(true);
        var rows = new ArrayList<Map<String, Object>>(); var gson = new Gson();
        final int warmup = 100, iterations = 300;
        for (int size : new int[]{8, 64, 256}) for (boolean unknown : new boolean[]{false, true})
            for (boolean repeated : new boolean[]{false, true}) {
                var original = source(size, unknown);
                var input = repeated ? new AiDecisionEvent(original).data() : original;
                String expected = gson.toJson(operation(input, repeated));
                for (int round = -1; round < 5; round++) {
                    for (int i = 0; i < warmup; i++) { retained = operation(input, repeated); }
                    long tid = Thread.currentThread().threadId();
                    long bytes = threads.getThreadAllocatedBytes(tid), cpu = threads.getCurrentThreadCpuTime();
                    for (int i = 0; i < iterations; i++) { retained = operation(input, repeated); }
                    cpu = threads.getCurrentThreadCpuTime() - cpu;
                    bytes = threads.getThreadAllocatedBytes(tid) - bytes;
                    String actual = gson.toJson(retained);
                    if (!expected.equals(actual)) { throw new IllegalStateException("Published values changed"); }
                    String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(actual.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    rows.add(Map.of("cards", size, "unknownNumbers", unknown, "kind", repeated ? "REPEATED" : "FIRST",
                            "round", round, "iterations", iterations, "warmup", warmup,
                            "cpuNanos", cpu, "allocatedBytes", bytes, "valueSha256", hash));
                }
            }
        Files.writeString(Path.of(args[0]), gson.toJson(Map.of("scope", "SYNTHETIC_DETACHED_FREEZE_NOT_GAMES",
                "trainingReady", false, "rows", rows)) + "\n");
    }
}
