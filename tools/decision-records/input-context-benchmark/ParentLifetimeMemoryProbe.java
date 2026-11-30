package forge.ai;

import com.google.gson.GsonBuilder;
import forge.game.Game;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.event.*;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import forge.view.TraceMemoryProbeSink;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

/** Quiescent controlled callbacks and native executions, not stochastic search games. */
public final class ParentLifetimeMemoryProbe extends AITest {
    private static void require(boolean yes, String message) { if (!yes) { throw new IllegalStateException(message); } }
    @SuppressWarnings("unchecked")
    private static <T> T evaluating(PlayerControllerAi controller, AiDecisionRecorder recorder, Supplier<T> operation) {
        var local = (ThreadLocal<AiDecisionRecorder>) BoundaryMemorySamples.field(controller.getAi(), "evaluationDecision");
        var previous = local.get(); local.set(recorder);
        try { return operation.get(); } finally { if (previous == null) { local.remove(); } else { local.set(previous); } }
    }
    private static final class Trial {
        final Game game; final List<PlayerControllerAi> controllers; final TraceMemoryProbeSink sink;
        final Map<String, Object> states = new LinkedHashMap<>(); final Map<String, BoundaryFootprint.Root> retained = new LinkedHashMap<>();
        AiDecisionRecorder recorder, other; long samplerRng; int castSamples, counterSamples, directSamples;
        Trial(Game game, TraceMemoryProbeSink sink) {
            this.game = game; this.sink = sink; controllers = game.getPlayers().stream().map(p -> (PlayerControllerAi) p.getController()).toList();
        }
        void sample(String boundary) {
            long before = MyRandom.callCount(); var roots = new LinkedHashMap<>(retained);
            roots.put("recorder", new BoundaryFootprint.Root(recorder, BoundaryFootprint.Family.INDEX));
            roots.put("otherRecorder", new BoundaryFootprint.Root(other, BoundaryFootprint.Family.INDEX));
            var state = new LinkedHashMap<String, Object>(); state.put("collector", sink.ownerState()); state.put("indexes", sink.indexSizes());
            var attempts = new ArrayList<Integer>();
            for (int i = 0; i < controllers.size(); i++) {
                Object tracker = BoundaryMemorySamples.field(controllers.get(i).getAi(), "actionTracker");
                roots.put("tracker." + i, new BoundaryFootprint.Root(tracker, BoundaryFootprint.Family.INDEX));
                roots.put("ledger." + i, new BoundaryFootprint.Root(BoundaryMemorySamples.field(controllers.get(i), "observationAccounting"), BoundaryFootprint.Family.INDEX));
                attempts.add(tracker == null ? 0 : ((List<?>) BoundaryMemorySamples.field(tracker, "actions")).size());
            }
            state.put("attempts", attempts);
            state.put("recorderClosed", recorder == null ? null : BoundaryMemorySamples.field(recorder, "closed"));
            state.put("otherClosed", other == null ? null : BoundaryMemorySamples.field(other, "closed"));
            int plans = 0, targets = 0, applications = 0;
            if (recorder != null) {
                targets = ((List<?>) BoundaryMemorySamples.field(recorder, "targetChoices")).size();
                var entries = (List<?>) BoundaryMemorySamples.field(recorder, "searchTargetApplications"); applications = entries.size();
                for (int i = 0; i < entries.size(); i++) { if (BoundaryMemorySamples.field(entries.get(i), "before") != null) { plans++; } }
            }
            state.put("targetChoices", targets); state.put("searchApplications", applications); state.put("liveBeforePlans", plans);
            state.put("inputStates", controllers.stream().filter(c -> BoundaryMemorySamples.field(c, "inputContextState") != null).count());
            states.put(boundary, state); sink.sampleParents(boundary, roots); samplerRng += MyRandom.callCount() - before;
        }
    }
    @SuppressWarnings("unchecked")
    private Map<String, Object> trial(String mode, Path out, boolean enabled) throws Exception {
        var game = new InputContextWorkloadProbe().fixture(new InputContextWorkloadProbe.Workload("PARENT", 2, 4, 0, "NONE"));
        var ai = game.getPlayers().get(0); var opponent = game.getPlayers().get(1);
        for (int i = 0; i < 3; i++) { addCardToZone("Island", ai, ZoneType.Battlefield); }
        var chip = addCardToZone("The Reality Chip", ai, ZoneType.Battlefield);
        SpellAbility ability = chip.getSpellAbilities().stream().filter(sa -> sa.getApi() == ApiType.Attach).findFirst().orElseThrow(); ability.setActivatingPlayer(ai);
        Card first = addCardToZone("Grizzly Bears", ai, ZoneType.Battlefield), second = addCardToZone("Nessian Courser", ai, ZoneType.Battlefield);
        SpellAbility immediate = null;
        if (mode.equals("DIRECT_MANA")) {
            var elf = addCardToZone("Llanowar Elves", ai, ZoneType.Battlefield); elf.setSickness(false);
            immediate = elf.getManaAbilities().get(0); immediate.setActivatingPlayer(ai);
        }
        var full = out.resolve(mode + "-full.jsonl"); var filtered = out.resolve(mode + "-decisions.jsonl");
        final Trial[] slot = {null}; boolean active = !List.of("DISABLED", "COPY").contains(mode);
        game.observeEventEmission(event -> {
            Trial t = slot[0]; if (t == null) { return; }
            if (event instanceof AiDecisionEvent decision) { t.retained.put("publication." + decision.data().get("playerId"), new BoundaryFootprint.Root(decision.data(), BoundaryFootprint.Family.JSON)); }
            if (active && event instanceof GameEventSpellAbilityCast && t.castSamples++ == 0) { t.sample("ACTIVE_ATTEMPT"); }
            if (active && event instanceof GameEventStackCountered) { t.counterSamples++; t.sample("COUNTER_PENDING"); }
            if (mode.equals("DIRECT_MANA") && event instanceof GameEventManaPool && t.directSamples++ == 0) { t.sample("DIRECT_ATTEMPT"); }
        });
        var sink = new TraceMemoryProbeSink(game, full, filtered); var t = new Trial(game, sink); slot[0] = t;
        game.setRecordAiDecisions(!mode.equals("DISABLED")); if (mode.equals("COPY")) { game.markAsSimulationCopy(); }
        int[] targetCalls = {0}, searchCalls = {0}; boolean originalThrew = false; var original = new IllegalArgumentException("original search callback failed");
        List<Map<String, Object>> samples; int lifeBefore = ai.getLife(); long rng = MyRandom.callCount();
        BoundaryMemorySamples.begin(enabled, sink.writers());
        try {
            if (active) {
                t.recorder = new AiDecisionRecorder(game, ai, game.nextAiDecisionSequence());
                var input = ((Map<String, Object>) BoundaryMemorySamples.field(t.recorder, "data")).get("inputContext");
                t.retained.put("retainedInput", new BoundaryFootprint.Root(input, BoundaryFootprint.Family.JSON));
            }
            t.sample("BEFORE");
            if (mode.equals("DIRECT_MANA")) {
                var mana = immediate;
                t.controllers.get(0).getAi().publishDecision(t.recorder, List.of(mana), "COMPLETED", null); t.sample("PREPARED");
                t.controllers.get(0).playChosenSpellAbility(mana); require(game.getStack().isEmpty() && !ai.getManaPool().isEmpty(), "Immediate mana execution did not occur");
            } else if (!active) {
                require(AiTargetChoiceRecorder.select(ai, ability, List.of(first, second), "ATTACH_CARD_POOL", pool -> { targetCalls[0]++; return first; }).addToTargets(ability), "Off-path target addition failed");
                require(t.controllers.get(0).playChosenSpellAbility(ability), "Off-path controller did not execute"); game.getStack().resolveStack();
            } else {
                t.recorder.beginAssessment(ability);
                final SpellAbility selectedAbility = ability;
                var selection = evaluating(t.controllers.get(0), t.recorder, () -> AiTargetChoiceRecorder.select(ai, selectedAbility, List.of(first, second), "ATTACH_CARD_POOL", pool -> {
                    targetCalls[0]++; t.sample("TARGET_CALLBACK");
                    if (mode.equals("OVERLAPPING_PARENTS")) {
                        var bolt = addCardToZone("Lightning Bolt", opponent, ZoneType.Hand).getFirstSpellAbility(); bolt.setActivatingPlayer(opponent);
                        t.other = new AiDecisionRecorder(game, opponent, game.nextAiDecisionSequence()); t.other.beginAssessment(bolt);
                        var nested = evaluating(t.controllers.get(1), t.other, () -> AiTargetChoiceRecorder.select(opponent, bolt, List.of(first, second), "DAMAGE_KILLABLES", options -> {
                            targetCalls[0]++; t.sample("OVERLAPPING_TARGET_CALLBACK"); return second;
                        }));
                        require(nested.addToTargets(bolt), "Nested actual target addition failed"); t.other.evaluated(bolt, "WillPlay");
                        t.controllers.get(1).getAi().publishDecision(t.other, List.of(), "COMPLETED", null);
                    }
                    return first;
                }));
                require(selection.addToTargets(ability), "Actual target addition failed"); t.recorder.evaluated(ability, "WillPlay");
                try {
                    boolean applied = t.recorder.searchTargets(ability, AiDecisionRecorder.SearchTargetOperation.ROLLOUT_TARGET_OVERRIDE, second, () -> {
                        searchCalls[0]++; t.sample("SEARCH_CALLBACK");
                        if (mode.equals("SEARCH_ERROR")) { throw original; }
                        if (mode.equals("CLOSE_IN_SEARCH")) {
                            try { sink.closeWithStatus("TIMEOUT"); } catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
                            t.recorder.retirePublication(); t.sample("CLOSED_INSIDE_SEARCH"); return false;
                        }
                        selectedAbility.resetTargets(); return selectedAbility.getTargets().add(second);
                    });
                    require(applied != mode.equals("CLOSE_IN_SEARCH"), "Search callback result changed");
                } catch (RuntimeException failure) { require(mode.equals("SEARCH_ERROR") && failure == original, "Original search exception replaced"); originalThrew = true; }
                t.sample("SEARCH_RETURNED");
                if (!mode.equals("CLOSE_IN_SEARCH")) {
                    t.controllers.get(0).getAi().publishDecision(t.recorder, mode.equals("SEARCH_ERROR") ? List.of() : List.of(ability), mode.equals("SEARCH_ERROR") ? "ERROR" : "COMPLETED", null);
                    t.sample("PREPARED");
                    if (!mode.equals("SEARCH_ERROR")) {
                        require(t.controllers.get(0).playChosenSpellAbility(ability), "Actual controller activation failed"); t.sample("STACKED");
                        if (mode.equals("TARGET_COUNTER")) {
                            var counter = addCardToZone("Stifle", opponent, ZoneType.Hand).getFirstSpellAbility(); counter.setActivatingPlayer(opponent);
                            counter.getTargets().add(game.getStack().peekAbility()); AbilityUtils.resolve(counter);
                        } else { game.getStack().resolveStack(); }
                    }
                }
            }
            t.sample("AFTER_OPERATION"); require(!sink.failed() && game.getEventObservationFailure() == null, "Observation failure during parent fixture");
        } finally {
            try { sink.close(); t.sample("RETIRED"); BoundaryMemorySamples.writers("WRITERS_CLOSED"); }
            finally { samples = BoundaryMemorySamples.finish(); }
        }
        require(t.samplerRng == 0 && BoundaryMemorySamples.retainedSlots() == 0, "Sampler advanced RNG or retained roots");
        require(originalThrew == mode.equals("SEARCH_ERROR"), "Wrong original callback failure");
        require(sink.indexSizes().values().stream().allMatch(n -> n == 0), "Indexes survived retirement");
        for (var graph : samples) { require(Boolean.TRUE.equals(graph.get("complete")), "Incomplete parent graph: " + graph); }
        // Validate only after sampling, avoiding serializer-created collection views in live samples.
        ai.setLife(7, null);
        boolean readable = true;
        if (active) {
            var input = (Map<?, ?>) t.retained.get("retainedInput").value();
            var players = (List<?>) ((Map<?, ?>) input.get("policy")).get("players");
            readable = ((Number) ((Map<?, ?>) players.get(0)).get("life")).intValue() == lifeBefore;
            var actual = com.google.gson.JsonParser.parseString(new GsonBuilder().serializeNulls().create().toJson(input));
            for (String line : Files.readAllLines(full)) {
                var record = com.google.gson.JsonParser.parseString(line).getAsJsonObject();
                if (record.get("type").getAsString().equals("AI_DECISION") && record.getAsJsonObject("decision").get("playerId").getAsLong() == ai.getId()) {
                    readable &= actual.equals(record.getAsJsonObject("decision").get("inputContext"));
                }
            }
        }
        require(readable, "Retirement rewrote immutable input");
        var row = new LinkedHashMap<String, Object>(); row.put("mode", mode); row.put("states", t.states); row.put("targetCallbacks", targetCalls[0]); row.put("searchCallbacks", searchCalls[0]);
        row.put("originalCallbackThrew", originalThrew); row.put("retainedInputReadable", readable); row.put("samplerRngCalls", t.samplerRng); row.put("operationRngCalls", MyRandom.callCount() - rng);
        row.put("counterSamples", t.counterSamples); row.put("directSamples", t.directSamples); row.put("samplerRetainedSlots", BoundaryMemorySamples.retainedSlots());
        row.put("samples", samples); row.put("fullFile", full.toString()); row.put("decisionFile", filtered.toString()); row.put("trainingReady", false); return row;
    }
    public static void main(String[] args) {
        try {
            var probe = new ParentLifetimeMemoryProbe(); probe.initializeModel(); MyRandom.setRandom(new Random(7123));
            var out = Path.of(args[0]); Files.createDirectories(out); boolean enabled = Boolean.parseBoolean(args[1]); var rows = new ArrayList<Map<String, Object>>();
            var layout = new LinkedHashMap<String, Object>(); layout.put("architecture", System.getProperty("os.arch")); layout.put("dataModel", System.getProperty("sun.arch.data.model"));
            var vm = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            for (String option : List.of("UseCompressedOops", "UseCompressedClassPointers", "ObjectAlignmentInBytes")) { layout.put(option, vm == null ? null : vm.getVMOption(option).getValue()); }
            for (String mode : List.of("TARGET_RESOLVE", "TARGET_COUNTER", "SEARCH_ERROR", "CLOSE_IN_SEARCH", "OVERLAPPING_PARENTS", "DIRECT_MANA", "DISABLED", "COPY")) {
                rows.add(probe.trial(mode, out, enabled));
                Files.writeString(out.resolve("measurements.json"), new GsonBuilder().serializeNulls().create().toJson(Map.of(
                        "scope", "PARENT_PROVENANCE_LIFETIMES_NOT_EXCLUSIVE_NOT_PEAK_NOT_TIMING", "enabled", enabled, "trainingReady", false,
                        "layout", layout, "inputContextProfile", AiInputContext.PROFILE, "transformedClasses", BoundaryMemoryAgent.transformed, "rows", rows)) + "\n");
            }
            require(BoundaryMemoryAgent.transformed == (enabled ? 4 : 0), "Wrong instrumentation count");
            System.out.println("PASS: real parent/attempt/provenance lifetimes; completed simulation games: zero"); System.exit(0);
        } catch (Throwable failure) { failure.printStackTrace(System.err); System.exit(1); }
    }
}
