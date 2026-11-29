package forge.ai;

import com.google.gson.GsonBuilder;
import forge.game.card.CardCollection;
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

/** Quiescent named-root fixtures with real capture/collector/writers. No games played. */
public final class BoundaryMemoryProbe extends AITest {
    private static void require(boolean value, String message) { if (!value) { throw new IllegalStateException(message); } }
    private static Map<String, Object> owners(PlayerControllerAi controller, String boundary) {
        Object state = BoundaryMemorySamples.field(controller, "inputContextState");
        var roots = new LinkedHashMap<String, BoundaryFootprint.Root>();
        var result = new LinkedHashMap<String, Object>(); result.put("statePresent", state != null);
        if (state != null) {
            Object disclosures = BoundaryMemorySamples.field(state, "disclosures");
            for (String name : List.of("remaining", "admission")) {
                roots.put(name, new BoundaryFootprint.Root(BoundaryMemorySamples.field(state, name), BoundaryFootprint.Family.INDEX));
            }
            for (String name : List.of("facts", "proofs", "missing")) {
                Object value = BoundaryMemorySamples.field(disclosures, name);
                roots.put("disclosures." + name, new BoundaryFootprint.Root(value, BoundaryFootprint.Family.INDEX));
                result.put(name, ((java.util.Collection<?>) value).size());
            }
        }
        Object tracker = BoundaryMemorySamples.field(controller.getAi(), "actionTracker");
        result.put("trackerPresent", tracker != null);
        int attempts = 0;
        if (tracker != null) {
            var actions = (List<?>) BoundaryMemorySamples.field(tracker, "actions"); result.put("attempts", actions.size());
            roots.put("attemptList", new BoundaryFootprint.Root(actions, BoundaryFootprint.Family.SHALLOW));
            for (Object attempt : actions) {
                String prefix = "attempt." + attempts++;
                roots.put(prefix, new BoundaryFootprint.Root(attempt, BoundaryFootprint.Family.SHALLOW));
                roots.put(prefix + ".identity", new BoundaryFootprint.Root(BoundaryMemorySamples.field(attempt, "identity"), BoundaryFootprint.Family.JSON));
                roots.put(prefix + ".aliases", new BoundaryFootprint.Root(BoundaryMemorySamples.field(attempt, "aliases"), BoundaryFootprint.Family.INDEX));
            }
        } else { result.put("attempts", 0); }
        // A null named root represents absent state, never synthesized state.
        if (roots.isEmpty()) { roots.put("uninitialized", new BoundaryFootprint.Root(null, BoundaryFootprint.Family.INDEX)); }
        BoundaryMemorySamples.roots(boundary, roots); return result;
    }
    private Map<String, Object> trial(InputContextWorkloadProbe.Workload workload, String mode, Path out, boolean enabled) throws Exception {
        final var game = new InputContextWorkloadProbe().fixture(workload);
        final var ai = game.getPlayers().get(1); final var controller = (PlayerControllerAi) ai.getController();
        game.getPlayers().get(0).getCardsIn(ZoneType.Battlefield).getFirst().setName("Public α\n\\\" 🧪");
        final var ability = addCardToZone("Lightning Bolt", ai, ZoneType.Hand).getFirstSpellAbility();
        ability.setActivatingPlayer(ai); ability.getTargets().add(game.getPlayers().get(0));
        String name = workload.name() + "-" + mode;
        final var full = out.resolve(name + "-full.jsonl"); final var filtered = out.resolve(name + "-decisions.jsonl");
        final var sink = new TraceMemoryProbeSink(game, full, filtered);
        game.setRecordAiDecisions(!mode.equals("DISABLED"));
        if (mode.equals("COPY")) { game.markAsSimulationCopy(); }
        boolean active = !List.of("COPY", "DISABLED").contains(mode);
        AiContextDisclosures.Prompt prompt = null;
        if (active && !workload.delivery().equals("NONE")) {
            var disclosures = controller.inputContextState().disclosures(); prompt = disclosures.prompt();
            var shown = new CardCollection();
            for (var player : game.getPlayers()) for (var card : player.getCardsIn(ZoneType.Battlefield)) { if (shown.size() < 32) { shown.add(card); } }
            disclosures.cards(shown, ZoneType.Battlefield);
        }
        if (mode.equals("EXHAUSTED")) {
            var state = controller.inputContextState();
            while (state.remainingWork() > 0) {
                long previous = state.remainingWork(); AiInputContext.capture(ai, null, "BEFORE_SELECTOR", "RULES_STATE", () -> true);
                require(state.remainingWork() < previous, "Exhaustion setup made no progress");
            }
        }
        final var statuses = new LinkedHashMap<String, Long>(); final var inputs = new ArrayList<Map<String, Object>>();
        final long[] events = {0};
        game.observeEventEmission(event -> {
            if (event instanceof AiChoiceEvent e) {
                events[0]++;
                if (e.data().get("inputContext") instanceof Map<?, ?> context) {
                    statuses.merge((String) context.get("status"), 1L, Long::sum);
                    @SuppressWarnings("unchecked") var typed = (Map<String, Object>) context; inputs.add(typed);
                }
            }
        });
        final var row = new LinkedHashMap<String, Object>();
        final var lifecycle = new LinkedHashMap<String, Object>();
        List<Map<String, Object>> samples;
        BoundaryMemorySamples.begin(enabled, sink.writers());
        final int[] callbacks = {0}; boolean closeFailed = false;
        long rng = MyRandom.callCount();
        final var original = new IllegalStateException("injected capture failure");
        final var callbackFailure = new IllegalArgumentException("native callback failed");
        final java.util.function.Supplier<Integer> callback = () -> {
            callbacks[0]++; if (mode.equals("CALLBACK_FAILED")) { throw callbackFailure; } return 2;
        };
        final boolean observationFailed = List.of("CAPTURE_FAILED", "WRITER_FAILED").contains(mode);
        boolean callbackThrew = false;
        try {
            lifecycle.put("before", owners(controller, "OWNERS_BEFORE")); sink.sampleIndexes("COLLECTOR_BEFORE");
            BoundaryMemorySamples.writers("WRITERS_BEFORE");
            if (mode.equals("WRITER_FAILED")) { sink.breakFullWriter(); }
            int value = 0;
            try {
                if (mode.equals("CAPTURE_FAILED")) {
                    value = AiChoiceRecorder.observe(ai, ability, "NUMBER_SELECTION", null, "CONTROLLER_NUMBER_RANGE",
                        () -> Map.of("coverage", "OBSERVED_RANGE", "minimum", 0, "maximum", 3, "callbackParameters",
                                AiReceivedParameters.capture(AiReceivedParameters.Family.NUMBER, null).diagnostics()),
                        callback, result -> { var numeric = new LinkedHashMap<String, Object>(); numeric.put("value", result); numeric.put("optionIndex", null); numeric.put("domainMatch", "WITHIN_OBSERVED_DOMAIN"); return numeric; },
                        "BEFORE_SELECTOR", open -> AiInputContext.capture(ai, ability, "BEFORE_SELECTOR", "RULES_STATE", open, () -> { throw original; }));
                } else { value = AiNumberChoiceRecorder.range(ai, ability, "CONTROLLER_NUMBER_RANGE", 0, 3, callback); }
            } catch (RuntimeException error) {
                require(mode.equals("CALLBACK_FAILED") && error == callbackFailure, "Native callback exception replaced"); callbackThrew = true;
            }
            require(callbackThrew == mode.equals("CALLBACK_FAILED") && (callbackThrew || value == 2) && callbacks[0] == 1, "Changed callback return/count");
            if (mode.equals("NORMAL")) {
                controller.getAi().publishDecision(new AiDecisionRecorder(game, ai, 900), List.of(ability), "COMPLETED", null);
                require(sink.indexSizes().get("unstartedActions") == 1, "Pending action was not installed");
            }
            lifecycle.put("active", owners(controller, "OWNERS_ACTIVE")); sink.sampleIndexes("COLLECTOR_ACTIVE");
            row.put("activeIndexes", sink.indexSizes());
            require(sink.failed() == observationFailed, "Wrong observation/output failure classification");
            try { sink.flush(); } catch (java.io.IOException expected) { require(mode.equals("WRITER_FAILED"), "Unexpected flush failure"); }
            BoundaryMemorySamples.writers("WRITERS_FLUSHED");
            if (prompt != null) { prompt.close(); prompt = null; }
            lifecycle.put("promptClosed", owners(controller, "OWNERS_PROMPT_CLOSED"));
            require(MyRandom.callCount() == rng, "Observation/sampling advanced engine RNG");
        } finally {
            try {
                if (prompt != null) { prompt.close(); }
                try { sink.close(); } catch (java.io.IOException expected) { closeFailed = true; require(observationFailed, "Unexpected close failure"); }
                lifecycle.put("retired", owners(controller, "OWNERS_RETIRED")); sink.sampleIndexes("COLLECTOR_RETIRED");
                BoundaryMemorySamples.writers("WRITERS_CLOSED");
            } finally { samples = BoundaryMemorySamples.finish(); }
        }
        require(BoundaryMemorySamples.retainedSlots() == 0, "Sampler retained fixture roots");
        require(events[0] == (active ? 2 : 0), "Changed subordinate lifecycle");
        require(inputs.size() == (active ? 1 : 0), "Missing/extra input context");
        require(game.getEventObservationFailure() == (mode.equals("CAPTURE_FAILED") ? original : null), "Original failure changed");
        require(sink.indexSizes().values().stream().allMatch(n -> n == 0), "Collector indexes survived retirement");
        for (var sample : samples) { require(Boolean.TRUE.equals(sample.get("complete")), "Incomplete required graph: " + sample); }
        if (!active) { require(!Boolean.TRUE.equals(((Map<?, ?>) lifecycle.get("retired")).get("statePresent")), "Disabled/copied state was synthesized"); }
        for (var input : inputs) { require(input.get("policy") == null || !((Map<?, ?>) input.get("policy")).isEmpty(), "Retired input became unreadable"); }
        if (active && !mode.equals("WRITER_FAILED")) {
            var expected = Files.readAllLines(full).stream().map(com.google.gson.JsonParser::parseString)
                    .map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(r -> r.has("choice") && r.getAsJsonObject("choice").has("inputContext"))
                    .findFirst().orElseThrow().getAsJsonObject("choice").get("inputContext");
            var actual = com.google.gson.JsonParser.parseString(new GsonBuilder().serializeNulls().create().toJson(inputs.get(0)));
            require(actual.equals(expected), "Retirement rewrote a previously emitted input");
        }
        row.put("fixture", workload.name()); row.put("mode", mode); row.put("callbacks", callbacks[0]); row.put("choiceEvents", events[0]);
        row.put("statuses", statuses); row.put("lifecycle", lifecycle); row.put("retiredIndexes", sink.indexSizes());
        row.put("closeFailed", closeFailed); row.put("rngCallsDuringObservation", MyRandom.callCount() - rng);
        row.put("callbackThrew", callbackThrew);
        row.put("samplerRetainedSlots", BoundaryMemorySamples.retainedSlots()); row.put("samples", samples);
        row.put("fullFile", full.toString()); row.put("decisionFile", filtered.toString());
        row.put("trainingReady", false); return row;
    }
    public static void main(String[] args) {
        try {
            var probe = new BoundaryMemoryProbe(); probe.initializeModel(); MyRandom.setRandom(new Random(7123));
            Path out = Path.of(args[0]); Files.createDirectories(out); boolean enabled = Boolean.parseBoolean(args[1]);
            var rows = new ArrayList<Map<String, Object>>();
            var layout = new LinkedHashMap<String, Object>();
            layout.put("architecture", System.getProperty("os.arch")); layout.put("dataModel", System.getProperty("sun.arch.data.model"));
            var diagnostic = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            for (String option : List.of("UseCompressedOops", "UseCompressedClassPointers", "ObjectAlignmentInBytes")) {
                try { layout.put(option, diagnostic == null ? null : diagnostic.getVMOption(option).getValue()); }
                catch (IllegalArgumentException unsupported) { layout.put(option, null); }
            }
            for (var workload : InputContextPipelineProbe.FIXTURES) for (String mode : List.of("NORMAL", "EXHAUSTED", "CAPTURE_FAILED", "WRITER_FAILED", "CALLBACK_FAILED", "DISABLED", "COPY")) {
                rows.add(probe.trial(workload, mode, out, enabled));
                Files.writeString(out.resolve("measurements.json"), new GsonBuilder().serializeNulls().create().toJson(Map.of(
                        "scope", "NAMED_BOUNDARY_MEMORY_NOT_PEAK_NOT_TIMING", "trainingReady", false, "enabled", enabled,
                        "transformedClasses", BoundaryMemoryAgent.transformed, "layout", layout, "rows", rows)) + "\n");
            }
            require(BoundaryMemoryAgent.transformed == (enabled ? 4 : 0), "Wrong instrumentation class count");
            System.out.println("PASS: boundary-memory fixtures; played games: zero"); System.exit(0);
        } catch (Throwable error) { error.printStackTrace(System.err); System.exit(1); }
    }
}
