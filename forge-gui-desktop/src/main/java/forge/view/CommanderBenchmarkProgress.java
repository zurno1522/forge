package forge.view;

import forge.ai.AiController;
import forge.ai.simulation.FlatMonteCarloPicker.PairPolicy;
import forge.game.event.GameEventTurnBegan;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Best-effort observations from the original game thread, separate from child.jsonl. */
final class CommanderBenchmarkProgress implements AutoCloseable {
    private final String planDigest;
    private final String slot;
    private final Map<Integer, AiController.BenchmarkSearchActivity> activity;
    enum Detail {
        OFF, TURN, SEARCH, STAGES, EVIDENCE, AVAILABILITY, WORK, CLOCK_REFERENCE, CLOCK_BOUNDED, CLOCK_GUARDED,
        CLOCK_OPERATIONS, CLOCK_MINIMUM200, CLOCK_WORKLOAD, CLOCK_WORKLOAD90, CLOCK_RESEARCH, CLOCK_MATCHED, CLOCK_SCANS, CLOCK_PROJECTED, CLOCK_CARRYOVER, CLOCK_SHORTPAIR;

        boolean matched() { return this == CLOCK_MATCHED || this == CLOCK_SCANS; }
        boolean workload() { return this == CLOCK_WORKLOAD || this == CLOCK_WORKLOAD90; }
        boolean pair() { return this == CLOCK_PROJECTED || this == CLOCK_CARRYOVER || this == CLOCK_SHORTPAIR; }
        boolean clock() { return this == CLOCK_MINIMUM200 || this == CLOCK_OPERATIONS || pair() || this == CLOCK_REFERENCE || this == CLOCK_BOUNDED || this == CLOCK_GUARDED || workload() || this == CLOCK_RESEARCH || matched(); }
        boolean availability() { return this == AVAILABILITY || this == WORK || clock(); }

        static Detail configured() {
            final String policy = System.getProperty("forge.benchmark.turnClock");
            if (policy != null) {
                return switch (policy) {
                    case "reference" -> CLOCK_REFERENCE;
                    case "bounded" -> CLOCK_BOUNDED;
                    case "guarded" -> CLOCK_GUARDED;
                    case "operations" -> CLOCK_OPERATIONS;
                    case "minimum200" -> CLOCK_MINIMUM200;
                    case "projected" -> CLOCK_PROJECTED;
                    case "carryover" -> CLOCK_CARRYOVER;
                    case "shortpair" -> CLOCK_SHORTPAIR;
                    case "workload" -> CLOCK_WORKLOAD;
                    case "workload90" -> CLOCK_WORKLOAD90;
                    case "research" -> CLOCK_RESEARCH;
                    case "matched" -> CLOCK_MATCHED;
                    case "scans" -> CLOCK_SCANS;
                    default -> throw new IllegalArgumentException("Unknown benchmark turn clock " + policy);
                };
            }
            if (Boolean.getBoolean("forge.benchmark.searchWork")) { return WORK; }
            if (Boolean.getBoolean("forge.benchmark.searchAvailability")) { return AVAILABILITY; }
            if (Boolean.getBoolean("forge.benchmark.searchEvidence")) { return EVIDENCE; }
            if (Boolean.getBoolean("forge.benchmark.rolloutStages")) { return STAGES; }
            if (Boolean.getBoolean("forge.benchmark.searchTiming")) { return SEARCH; }
            return Boolean.getBoolean("forge.benchmark.progress") ? TURN : OFF;
        }
    }

    private final Detail detail;
    private final int focalSeat;
    private final boolean timed;
    private BufferedWriter out;
    private long startNanos;
    private long writeNanos;

    CommanderBenchmarkProgress(Path output, String planDigest, String slot,
                               Map<Integer, AiController.BenchmarkSearchActivity> activity, boolean enabled) {
        this(output, planDigest, slot, activity, enabled ? Detail.TURN : Detail.OFF);
    }

    CommanderBenchmarkProgress(Path output, String planDigest, String slot,
                               Map<Integer, AiController.BenchmarkSearchActivity> activity, Detail detail) {
        this(output, planDigest, slot, activity, detail, 0);
    }

    CommanderBenchmarkProgress(Path output, String planDigest, String slot,
                               Map<Integer, AiController.BenchmarkSearchActivity> activity, Detail detail, int focalSeat) {
        if (detail.matched() ? !activity.containsKey(focalSeat) : focalSeat != 0) {
            throw new IllegalArgumentException("Unexpected focal seat");
        }
        this.focalSeat = focalSeat;
        this.detail = detail;
        timed = detail != Detail.OFF && detail != Detail.TURN;
        this.planDigest = planDigest;
        this.slot = slot;
        this.activity = activity;
        if (detail == Detail.CLOCK_RESEARCH) {
            activity.values().forEach(AiController.BenchmarkSearchActivity::measureResearchSessions);
        } else if (detail.workload()) {
            activity.values().forEach(counter -> counter.measureWorkload(detail == Detail.CLOCK_WORKLOAD90));
        } else if (detail == Detail.CLOCK_MINIMUM200) {
            activity.values().forEach(AiController.BenchmarkSearchActivity::trialMinimum200);
        } else if (detail == Detail.CLOCK_OPERATIONS) {
            activity.values().forEach(AiController.BenchmarkSearchActivity::measureOperations);
        } else if (detail.pair()) {
            final PairPolicy policy = PairPolicy.valueOf(detail.name().substring("CLOCK_".length()));
            activity.values().forEach(counter -> counter.enablePairTrial(policy));
        } else if (detail.clock() && !detail.matched()) {
            activity.values().forEach(counter -> counter.enableTurnClock(
                    detail != Detail.CLOCK_REFERENCE, detail == Detail.CLOCK_GUARDED));
        }
        if (detail != Detail.OFF) {
            try {
                out = Files.newBufferedWriter(output.resolveSibling("progress.jsonl"), StandardOpenOption.CREATE_NEW);
                if (detail == Detail.CLOCK_SCANS) {
                    activity.values().forEach(AiController.BenchmarkSearchActivity::measureMainScans);
                }
                if (detail.availability()) {
                    activity.values().forEach(counter -> counter.enableAvailability(detail == Detail.WORK || detail.clock()));
                } else if (timed) {
                    activity.values().forEach(counter -> counter.enableTiming(detail != Detail.SEARCH, detail == Detail.EVIDENCE));
                }
            } catch (IOException | RuntimeException error) {
                disable(error);
            }
        }
    }

    void start(long now) {
        startNanos = now;
    }

    void turn(GameEventTurnBegan turn, Map<Long, Integer> playerSeats) {
        if (out == null) { return; }
        final long now = System.nanoTime();
        try {
            snapshot(now - startNanos, "TURN_BEGAN", turn.turnNumber(), playerSeats.get(turn.turnOwner().getId()));
            writeNanos += System.nanoTime() - now;
        } catch (IOException | RuntimeException error) {
            disable(error);
        }
    }

    void finish(long matchNanos) {
        if (out == null) { return; }
        try {
            snapshot(matchNanos, "MATCH_END", 0, 0);
        } catch (IOException | RuntimeException error) {
            disable(error);
        }
    }

    private void snapshot(long elapsed, String kind, int turn, int seat) throws IOException {
        final List<Map<String, Object>> rows = new ArrayList<>(activity.size());
        activity.forEach((id, counter) -> {
            final Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("seat", id);
            row.put("priorityCalls", counter.priorityCalls());
            row.put("search", counter.snapshot());
            if (detail == Detail.CLOCK_RESEARCH || detail.matched()) { row.put("priorityTimings", counter.drainPriorityTimings()); }
            if (detail == Detail.CLOCK_SCANS) { row.put("mainScans", counter.drainMainScans()); }
            if (timed) { row.put("pickerCalls", counter.drainTimings()); }
            if (detail.availability()) { row.put("availability", counter.drainAvailability()); }
            rows.add(row);
        });
        final String version = switch (detail) {
            case CLOCK_SCANS -> "COMMANDER_PROGRESS_V17";
            case CLOCK_MATCHED -> "COMMANDER_PROGRESS_V16";
            case CLOCK_RESEARCH -> "COMMANDER_PROGRESS_V15";
            case CLOCK_MINIMUM200 -> "COMMANDER_PROGRESS_V12";
            case CLOCK_OPERATIONS -> "COMMANDER_PROGRESS_V11";
            case CLOCK_PROJECTED, CLOCK_CARRYOVER, CLOCK_SHORTPAIR -> "COMMANDER_PROGRESS_V10";
            case CLOCK_WORKLOAD, CLOCK_WORKLOAD90 -> "COMMANDER_PROGRESS_V9";
            case CLOCK_GUARDED -> "COMMANDER_PROGRESS_V8";
            case CLOCK_REFERENCE, CLOCK_BOUNDED -> "COMMANDER_PROGRESS_V7";
            case WORK -> "COMMANDER_PROGRESS_V6";
            case AVAILABILITY -> "COMMANDER_PROGRESS_V5";
            case EVIDENCE -> "COMMANDER_PROGRESS_V4";
            case STAGES -> "COMMANDER_PROGRESS_V3";
            case SEARCH -> "COMMANDER_PROGRESS_V2";
            default -> "COMMANDER_PROGRESS_V1";
        };
        final Map<String, Object> event = new java.util.LinkedHashMap<>(Map.of(
                "version", version, "planDigest", planDigest, "id", slot,
                "kind", kind, "turn", turn, "seat", seat, "elapsedNanos", elapsed,
                "priorWriteNanos", writeNanos, "activity", rows));
        if (detail.clock()) {
            event.put("clockPolicy", detail.name().substring("CLOCK_".length()).toLowerCase(java.util.Locale.ROOT));
        }
        if (detail.matched()) { event.put("focalSeat", focalSeat); }
        SimulationTraceWriter.appendJson(out, event);
        out.newLine();
        out.flush();
    }

    private void disable(Exception error) {
        System.err.println("Commander progress recording stopped: " + error);
        close();
    }

    @Override
    public void close() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException | RuntimeException error) {
                System.err.println("Commander progress close failed: " + error);
            } finally {
                if (timed) { activity.values().forEach(AiController.BenchmarkSearchActivity::disableTiming); }
                out = null;
            }
        }
    }
}
