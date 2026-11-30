package forge.ai;

import com.google.gson.GsonBuilder;
import forge.game.event.GameEventSpellRemovedFromStack;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import forge.view.TraceMemoryProbeSink;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Real controller casts and engine exits; selected roots, not full owner heaps. */
public final class StackIdentityMemoryProbe extends AITest {
    private static void require(boolean value, String message) { if (!value) { throw new IllegalStateException(message); } }
    private static void sample(TraceMemoryProbeSink sink, String boundary, Object retained,
            Map<String, Object> states, long[] sampleRng) {
        long before = MyRandom.callCount();
        states.put(boundary, sink.indexSizes()); sink.sampleIndexes(boundary, retained);
        sampleRng[0] += MyRandom.callCount() - before;
    }
    private Map<String, Object> trial(int depth, String exit, Path out, boolean enabled) throws Exception {
        int players = depth == 1 ? 2 : 4;
        var game = new InputContextWorkloadProbe().fixture(new InputContextWorkloadProbe.Workload(
                "STACK_" + depth, players, depth == 1 ? 4 : depth == 8 ? 18 : 40, 0, "NONE"));
        var ai = game.getPlayers().get(1); var controller = (PlayerControllerAi) ai.getController();
        var full = out.resolve(depth + "-" + exit + "-full.jsonl");
        var filtered = out.resolve(depth + "-" + exit + "-decisions.jsonl");
        var states = new LinkedHashMap<String, Object>();
        final Object[] retained = {null}; final int[] decisions = {0}, removals = {0}; final long[] sampleRng = {0};
        final TraceMemoryProbeSink[] sinkSlot = {null};
        // Register before the collector so this sample precedes its removal handler.
        game.observeEventEmission(event -> {
            if (event instanceof AiDecisionEvent decision) {
                decisions[0]++;
                if (retained[0] == null) { retained[0] = ((List<?>) decision.data().get("selectedActions")).get(0); }
            } else if (event instanceof GameEventSpellRemovedFromStack removed && removed.sa() != null) {
                if (removals[0]++ == 0) {
                    sample(sinkSlot[0], "REMOVAL_ENTRY", retained[0], states, sampleRng);
                    require(sinkSlot[0].indexSizes().get("completedStacks") == 1, "Removal sample missed populated completion identity");
                }
            }
        });
        var sink = new TraceMemoryProbeSink(game, full, filtered); sinkSlot[0] = sink; game.setRecordAiDecisions(true);
        List<Map<String, Object>> samples; long rng = MyRandom.callCount(); String retainedBefore = null;
        BoundaryMemorySamples.begin(enabled, sink.writers());
        try {
            sample(sink, "BEFORE", retained[0], states, sampleRng);
            for (int i = 0; i < depth; i++) {
                var spell = addCardToZone("Memnite", ai, ZoneType.Hand).getFirstSpellAbility(); spell.setActivatingPlayer(ai);
                controller.getAi().publishDecision(new AiDecisionRecorder(game, ai, game.nextAiDecisionSequence()),
                        List.of(spell), "COMPLETED", null);
                if (i == 0) {
                    sample(sink, "PENDING", retained[0], states, sampleRng);
                    retainedBefore = new GsonBuilder().serializeNulls().create().toJson(retained[0]);
                }
                require(controller.playChosenSpellAbility(spell), "Controller did not play selected free spell");
                require(game.getStack().size() == i + 1, "Actual stack depth differs");
            }
            sample(sink, "STACKED", retained[0], states, sampleRng);
            if (exit.equals("RESOLVE")) { while (!game.getStack().isEmpty()) { game.getStack().resolveStack(); } }
            else if (exit.equals("CLEAR")) { game.getStack().clear(); }
            sample(sink, "POST_EXIT", retained[0], states, sampleRng);
            require(!sink.failed() && game.getEventObservationFailure() == null, "Observation became unhealthy");
        } finally {
            try {
                sink.close(); sample(sink, "RETIRED", retained[0], states, sampleRng);
                BoundaryMemorySamples.writers("WRITERS_CLOSED");
            } finally { samples = BoundaryMemorySamples.finish(); }
        }
        require(decisions[0] == depth && sampleRng[0] == 0 && BoundaryMemorySamples.retainedSlots() == 0,
                "Wrong decisions, sampler RNG use or retained roots");
        require(sink.indexSizes().values().stream().allMatch(n -> n == 0), "Retired indexes retained entries");
        require(exit.equals("RESOLVE") ? removals[0] == depth : removals[0] == 0, "Wrong removal workload");
        require(retainedBefore != null && retainedBefore.equals(new GsonBuilder().serializeNulls().create().toJson(retained[0])),
                "Retirement rewrote selected action");
        for (var graph : samples) { require(Boolean.TRUE.equals(graph.get("complete")), "Incomplete required graph: " + graph); }
        var row = new LinkedHashMap<String, Object>(); row.put("depth", depth); row.put("players", players); row.put("exit", exit);
        row.put("decisions", decisions[0]); row.put("individualRemovals", removals[0]); row.put("states", states);
        row.put("samplerRngCalls", sampleRng[0]); row.put("operationRngCalls", MyRandom.callCount() - rng);
        row.put("samplerRetainedSlots", BoundaryMemorySamples.retainedSlots()); row.put("retainedPayloadUnchanged", true);
        row.put("engineStackAfterClose", game.getStack().size()); row.put("samples", samples);
        row.put("fullFile", full.toString()); row.put("decisionFile", filtered.toString()); row.put("trainingReady", false);
        return row;
    }
    public static void main(String[] args) {
        try {
            var probe = new StackIdentityMemoryProbe(); probe.initializeModel(); MyRandom.setRandom(new Random(7123));
            Path out = Path.of(args[0]); Files.createDirectories(out); boolean enabled = Boolean.parseBoolean(args[1]);
            var layout = new LinkedHashMap<String, Object>(); layout.put("architecture", System.getProperty("os.arch"));
            layout.put("dataModel", System.getProperty("sun.arch.data.model"));
            var diagnostic = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            for (String option : List.of("UseCompressedOops", "UseCompressedClassPointers", "ObjectAlignmentInBytes")) {
                layout.put(option, diagnostic == null ? null : diagnostic.getVMOption(option).getValue());
            }
            var rows = new ArrayList<Map<String, Object>>();
            for (int depth : new int[]{1, 8, 32}) for (String exit : List.of("RESOLVE", "CLEAR", "CLOSE_INFLIGHT")) {
                rows.add(probe.trial(depth, exit, out, enabled));
                Files.writeString(out.resolve("measurements.json"), new GsonBuilder().serializeNulls().create().toJson(Map.of(
                        "scope", "STACK_IDENTITY_LIFETIMES_NOT_PEAK_NOT_TIMING", "trainingReady", false, "enabled", enabled,
                        "transformedClasses", BoundaryMemoryAgent.transformed, "layout", layout,
                        "inputContextProfile", AiInputContext.PROFILE, "rows", rows)) + "\n");
            }
            require(BoundaryMemoryAgent.transformed == (enabled ? 4 : 0), "Wrong instrumentation count");
            System.out.println("PASS: real stack identity lifetimes; completed simulation games: zero"); System.exit(0);
        } catch (Throwable error) { error.printStackTrace(System.err); System.exit(1); }
    }
}
