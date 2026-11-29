package forge.ai;

import com.google.gson.GsonBuilder;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Development-only balanced whole-pipeline diagnostic; never played games. */
public final class PipelineCalibrationProbe {
    private record Stratum(InputContextWorkloadProbe.Workload fixture, String mode) { }
    private static volatile long consumed;
    private static Long compilationMillis() {
        var bean = ManagementFactory.getCompilationMXBean();
        return bean == null || !bean.isCompilationTimeMonitoringSupported() ? null : bean.getTotalCompilationTime();
    }
    private static Map<String, Object> floor(int sweep, String position) {
        final int iterations = 100000;
        final long seed = 0x1234L + sweep * 2L + (position.equals("AFTER") ? 1 : 0);
        long value = seed;
        var threads = InputContextPhaseMetrics.THREADS;
        long bytes = threads.getThreadAllocatedBytes(Thread.currentThread().threadId());
        long cpu = threads.getCurrentThreadCpuTime(), wall = System.nanoTime();
        for (int i = 0; i < iterations; i++) { value = (value ^ i) * 0x9e3779b97f4a7c15L; }
        long elapsed = System.nanoTime() - wall, elapsedCpu = threads.getCurrentThreadCpuTime() - cpu;
        long allocated = threads.getThreadAllocatedBytes(Thread.currentThread().threadId()) - bytes;
        consumed = value;
        return Map.of("sweep", sweep, "position", position, "iterations", iterations, "seed", seed,
                "checksum", value, "cpuNanos", elapsedCpu, "wallNanos", elapsed, "allocatedBytes", allocated);
    }
    private static void run(String[] args) throws Exception {
        if (Boolean.getBoolean("forge.context.profile") || InputContextPhaseAgent.transformed != 0) {
            throw new IllegalStateException("Calibration must have no transformed classes");
        }
        final Path out = Path.of(args[0]);
        Files.createDirectories(out);
        final boolean reverse = Boolean.parseBoolean(args[1]);
        final boolean smoke = Boolean.parseBoolean(args[2]);
        final int preconditioning = smoke ? 1 : 3, measured = smoke ? 1 : 9;
        final var probe = new InputContextPipelineProbe();
        probe.initializeModel();
        final List<Stratum> strata = new ArrayList<>();
        for (var fixture : InputContextPipelineProbe.FIXTURES) {
            for (String mode : InputContextPipelineProbe.MODES.subList(0, 3)) { strata.add(new Stratum(fixture, mode)); }
        }
        if (reverse) { Collections.reverse(strata); }
        final List<Map<String, Object>> rows = new ArrayList<>(), floors = new ArrayList<>();
        for (int sweep = -preconditioning; sweep < measured; sweep++) {
            floors.add(floor(sweep, "BEFORE"));
            for (int position = 0; position < strata.size(); position++) {
                var stratum = strata.get(Math.floorMod(sweep + position, strata.size()));
                final Long before = compilationMillis();
                final long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
                var row = new LinkedHashMap<>(probe.trial(stratum.fixture, stratum.mode, sweep, out));
                final Long after = compilationMillis();
                row.put("calibrationStage", sweep < 0 ? "PRECONDITIONING" : "MEASURED");
                row.put("position", position);
                row.put("jvmUptimeMillisBeforeTrial", uptime);
                row.put("jvmUptimeMillisAfterTrial", ManagementFactory.getRuntimeMXBean().getUptime());
                row.put("compilationMillisWholeTrial", before == null || after == null ? null : after - before);
                row.put("transformedClasses", InputContextPhaseAgent.transformed);
                rows.add(row);
            }
            floors.add(floor(sweep, "AFTER"));
            var result = new LinkedHashMap<String, Object>();
            result.put("scope", "V29_MATCHED_PIPELINE_CPU_CALIBRATION");
            result.put("trainingReady", false); result.put("reverseStrata", reverse);
            result.put("smoke", smoke);
            result.put("preconditioningSweeps", preconditioning); result.put("measuredSweeps", measured);
            result.put("rows", rows); result.put("floors", floors);
            Files.writeString(out.resolve("calibration.json"), new GsonBuilder().serializeNulls().create().toJson(result) + "\n");
        }
    }
    public static void main(String[] args) {
        try { run(args); System.out.println("PASS: matched synthetic calibration; played games: zero"); System.exit(0); }
        catch (Throwable failure) { failure.printStackTrace(System.err); System.exit(1); }
    }
}
