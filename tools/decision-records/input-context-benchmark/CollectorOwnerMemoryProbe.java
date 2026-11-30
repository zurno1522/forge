package forge.ai;

import com.google.gson.GsonBuilder;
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

/** Existing owner fields only; counters shared with controller roots are counted once. */
public final class CollectorOwnerMemoryProbe extends AITest {
    private static void require(boolean value, String message) { if (!value) { throw new IllegalStateException(message); } }
    private static BoundaryFootprint.Root index(Object value) { return new BoundaryFootprint.Root(value, BoundaryFootprint.Family.INDEX); }
    private static void snapshot(String boundary, TraceMemoryProbeSink sink, List<PlayerControllerAi> controllers,
            Map<String, BoundaryFootprint.Root> roots, Map<String, Object> states, long[] rng) {
        long before = MyRandom.callCount();
        var state = new LinkedHashMap<String, Object>(sink.ownerState()); state.put("indexes", sink.indexSizes());
        state.put("inputStates", controllers.stream().filter(c -> BoundaryMemorySamples.field(c, "inputContextState") != null).count());
        states.put(boundary, state); sink.sampleOwners(boundary, roots);
        rng[0] += MyRandom.callCount() - before;
    }
    private Map<String, Object> trial(int players, String mode, Path out, boolean enabled) throws Exception {
        var game = new InputContextWorkloadProbe().fixture(new InputContextWorkloadProbe.Workload(
                "OWNERS_" + players, players, players == 2 ? 4 : 18, 0, "NONE"));
        var participants = new LinkedHashMap<forge.LobbyPlayer, Integer>();
        for (var p : game.getMatch().getPlayers()) { participants.put(p.getPlayer(), participants.size() + 1); }
        var full = out.resolve(players + "-" + mode + "-full.jsonl"); var filtered = out.resolve(players + "-" + mode + "-decisions.jsonl");
        var sink = new TraceMemoryProbeSink(game, full, filtered, participants);
        var controllers = game.getPlayers().stream().map(p -> (PlayerControllerAi) p.getController()).toList();
        boolean active = !List.of("DISABLED", "COPY").contains(mode);
        game.setRecordAiDecisions(!mode.equals("DISABLED")); if (mode.equals("COPY")) { game.markAsSimulationCopy(); }
        if (mode.equals("EXHAUSTED")) {
            var first = game.getPlayers().get(0); var budget = controllers.get(0).inputContextState();
            while (budget.remainingWork() > 0) { AiInputContext.capture(first, null, "BEFORE_SELECTOR", "RULES_STATE", () -> true); }
        }
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>(); roots.put("callerParticipants", index(participants));
        roots.put("configuration", index(AiInputCaptureConfig.prefix()));
        for (int i = 0; i < players; i++) { roots.put("controllerLedger." + i, index(BoundaryMemorySamples.field(controllers.get(i), "observationAccounting"))); }
        final Map<?, ?>[] publication = {null};
        game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent decision) { publication[0] = decision.data(); } });
        var states = new LinkedHashMap<String, Object>(); final int[] callbacks = {0}; final long[] samplerRng = {0};
        var original = new IllegalStateException("controlled owner capture failure");
        var callbackFailure = new IllegalArgumentException("controlled original callback failure");
        boolean closeFailed = false, callbackThrew = false; List<Map<String, Object>> samples; long rng = MyRandom.callCount();
        String retainedBefore = null;
        BoundaryMemorySamples.begin(enabled, sink.writers());
        try {
            snapshot("OWNERS_BEFORE", sink, controllers, roots, states, samplerRng);
            if (mode.equals("WRITER_FAILED")) { sink.breakFullWriter(); }
            for (int i = 0; i < players; i++) {
                final int ordinal = i; var player = game.getPlayers().get(i);
                var ability = addCardToZone("Lightning Bolt", player, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(player);
                java.util.function.Supplier<Integer> callback = () -> {
                    callbacks[0]++; if (mode.equals("CALLBACK_FAILED") && ordinal == 0) { throw callbackFailure; } return 3;
                };
                try {
                    Integer result;
                    if (mode.equals("CAPTURE_FAILED") && i == 0) {
                        result = AiChoiceRecorder.observe(player, ability, "NUMBER_SELECTION", null, "CONTROLLER_NUMBER_RANGE",
                            () -> Map.of("coverage", "OBSERVED_RANGE", "minimum", 0, "maximum", 7, "callbackParameters",
                                    AiReceivedParameters.capture(AiReceivedParameters.Family.NUMBER, null).diagnostics()),
                            callback, selected -> { var value = new LinkedHashMap<String, Object>(); value.put("value", selected); value.put("optionIndex", null); value.put("domainMatch", "WITHIN_OBSERVED_DOMAIN"); return value; },
                            "BEFORE_SELECTOR", open -> AiInputContext.capture(player, ability, "BEFORE_SELECTOR", "RULES_STATE", open, () -> { throw original; }));
                    } else { result = AiNumberChoiceRecorder.range(player, ability, "CONTROLLER_NUMBER_RANGE", 0, 7, callback); }
                    require(result == 3, "Original callback result changed");
                } catch (RuntimeException failure) {
                    require(mode.equals("CALLBACK_FAILED") && i == 0 && failure == callbackFailure, "Original callback exception changed"); callbackThrew = true;
                }
            }
            if (mode.equals("NORMAL")) {
                var player = game.getPlayers().get(0); var ability = addCardToZone("Memnite", player, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(player);
                controllers.get(0).getAi().publishDecision(new AiDecisionRecorder(game, player, game.nextAiDecisionSequence()), List.of(ability), "COMPLETED", null);
                require(publication[0] != null, "Missing immutable publication");
                roots.put("retainedPublication", new BoundaryFootprint.Root(publication[0], BoundaryFootprint.Family.JSON));
                retainedBefore = new GsonBuilder().serializeNulls().create().toJson(publication[0]);
            }
            require(sink.failed() == List.of("CAPTURE_FAILED", "WRITER_FAILED").contains(mode), "Wrong observation health");
            snapshot("OWNERS_ACTIVE", sink, controllers, roots, states, samplerRng);
        } finally {
            try {
                try { sink.close(); } catch (java.io.IOException failure) { closeFailed = true; }
                snapshot("OWNERS_RETIRED", sink, controllers, roots, states, samplerRng); BoundaryMemorySamples.writers("WRITERS_CLOSED");
            } finally { samples = BoundaryMemorySamples.finish(); }
        }
        require(callbacks[0] == players && callbackThrew == mode.equals("CALLBACK_FAILED"), "Changed native callback counts");
        require(closeFailed == List.of("CAPTURE_FAILED", "WRITER_FAILED").contains(mode), "Wrong close failure");
        require(game.getEventObservationFailure() == (mode.equals("CAPTURE_FAILED") ? original : null), "Original observation failure changed");
        require(samplerRng[0] == 0 && BoundaryMemorySamples.retainedSlots() == 0, "Sampler used RNG or retained roots");
        boolean readable = publication[0] == null || retainedBefore.equals(new GsonBuilder().serializeNulls().create().toJson(publication[0]));
        require(readable && sink.indexSizes().values().stream().allMatch(n -> n == 0), "Retirement changed publication or retained indexes");
        for (var graph : samples) { require(Boolean.TRUE.equals(graph.get("complete")), "Incomplete required graph: " + graph); }
        var row = new LinkedHashMap<String, Object>(); row.put("players", players); row.put("mode", mode); row.put("states", states);
        row.put("callbacks", callbacks[0]); row.put("callbackThrew", callbackThrew); row.put("closeFailed", closeFailed);
        row.put("samplerRngCalls", samplerRng[0]); row.put("operationRngCalls", MyRandom.callCount() - rng);
        row.put("samplerRetainedSlots", BoundaryMemorySamples.retainedSlots()); row.put("retainedPublicationReadable", readable);
        row.put("samples", samples); row.put("fullFile", full.toString()); row.put("decisionFile", filtered.toString()); row.put("trainingReady", false);
        return row;
    }
    public static void main(String[] args) {
        try {
            var probe = new CollectorOwnerMemoryProbe(); probe.initializeModel(); MyRandom.setRandom(new Random(7123));
            Path out = Path.of(args[0]); Files.createDirectories(out); boolean enabled = Boolean.parseBoolean(args[1]);
            var rows = new ArrayList<Map<String, Object>>();
            var layout = new LinkedHashMap<String, Object>(); layout.put("architecture", System.getProperty("os.arch")); layout.put("dataModel", System.getProperty("sun.arch.data.model"));
            var diagnostic = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            for (String option : List.of("UseCompressedOops", "UseCompressedClassPointers", "ObjectAlignmentInBytes")) { layout.put(option, diagnostic == null ? null : diagnostic.getVMOption(option).getValue()); }
            for (int players : new int[]{2, 4}) for (String mode : List.of("NORMAL", "EXHAUSTED", "CAPTURE_FAILED", "WRITER_FAILED", "CALLBACK_FAILED", "DISABLED", "COPY")) {
                rows.add(probe.trial(players, mode, out, enabled));
                Files.writeString(out.resolve("measurements.json"), new GsonBuilder().serializeNulls().create().toJson(Map.of(
                        "scope", "TYPED_COLLECTOR_OWNER_FIELDS_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING", "trainingReady", false,
                        "inputContextProfile", AiInputContext.PROFILE, "layout", layout, "enabled", enabled,
                        "transformedClasses", BoundaryMemoryAgent.transformed, "rows", rows)) + "\n");
            }
            require(BoundaryMemoryAgent.transformed == (enabled ? 4 : 0), "Wrong instrumentation count");
            System.out.println("PASS: typed collector owners; completed simulation games: zero"); System.exit(0);
        } catch (Throwable failure) { failure.printStackTrace(System.err); System.exit(1); }
    }
}
