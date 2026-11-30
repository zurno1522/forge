package forge.ai;

import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

/** Exact development-only field contracts. No sampled owner/identity is cached. */
public final class OwnerFieldPolicy {
    public enum Edge { INLINE, JSON, INDEX, BORROWED_INDEX, ENGINE, SHALLOW, MARKER, BORROWED_MARKER, BORROWED_IDENTITY_KEYS,
        WRITER_FENCE, SUBSCRIPTION_FENCE, DIAGNOSTIC_FENCE }
    public record Rule(String type, Edge edge) { }
    private final Map<Class<?>, Map<String, Rule>> schemas;
    public OwnerFieldPolicy(Map<Class<?>, Map<String, Rule>> schemas) {
        var copy = new LinkedHashMap<Class<?>, Map<String, Rule>>();
        schemas.forEach((type, fields) -> copy.put(type, Map.copyOf(fields))); this.schemas = Map.copyOf(copy);
    }
    public Map<String, Rule> rules(Class<?> type) { return schemas.get(type); }
    public boolean valid(Class<?> type) {
        var expected = rules(type); if (expected == null) { return false; }
        var actual = new LinkedHashMap<String, String>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) for (var f : c.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) && actual.put(f.getName(), f.getType().getName()) != null) { return false; }
        }
        if (!actual.keySet().equals(expected.keySet())) { return false; }
        for (var e : actual.entrySet()) {
            Rule rule = expected.get(e.getKey());
            if (!rule.type.equals(e.getValue()) || primitive(e.getValue()) != (rule.edge == Edge.INLINE)) { return false; }
        }
        return true;
    }
    private static boolean primitive(String name) { return java.util.Set.of("boolean", "byte", "short", "char", "int", "long", "float", "double").contains(name); }
    private static Map<String, Rule> fields(String... specs) {
        var result = new LinkedHashMap<String, Rule>();
        for (String spec : specs) {
            String[] parts = spec.split(":");
            if (parts.length != 3 || result.put(parts[0], new Rule(parts[1], Edge.valueOf(parts[2]))) != null) {
                throw new IllegalArgumentException("Invalid field contract");
            }
        }
        return result;
    }
    static Class<?> type(String name) {
        try { return Class.forName(name, false, OwnerFieldPolicy.class.getClassLoader()); }
        catch (ClassNotFoundException error) { throw new IllegalStateException(error); }
    }
    public static OwnerFieldPolicy collector() {
        var schemas = new LinkedHashMap<Class<?>, Map<String, Rule>>();
        schemas.put(type("forge.view.SimulationTraceCollector"), fields(
                "accountingSources:java.util.List:BORROWED_INDEX", "accountingPlayers:java.util.Map:INDEX",
                "accountingReceipt:forge.ai.AiObservationAccounting:INDEX", "game:forge.game.Game:ENGINE",
                "writer:forge.view.SimulationTraceWriter:WRITER_FENCE", "decisionWriter:forge.view.SimulationTraceWriter:WRITER_FENCE",
                "inputCaptureConfig:forge.ai.AiInputCaptureConfig:BORROWED_INDEX", "gameNumber:int:INLINE",
                "participantIds:java.util.Map:BORROWED_INDEX", "matchId:java.lang.Integer:JSON",
                "gameInMatch:java.lang.Integer:JSON", "tournamentRound:java.lang.Integer:JSON",
                "abilityToStack:java.util.Map:INDEX", "stackActions:java.util.Map:INDEX", "completedStacks:java.util.Set:INDEX",
                "mulligansByPlayer:java.util.Map:INDEX", "unstartedActions:java.util.Map:INDEX", "eventIndex:long:INLINE",
                "failure:java.io.IOException:DIAGNOSTIC_FENCE",
                "observation:forge.game.event.EventEmissionObserver$Subscription:SUBSCRIPTION_FENCE", "closed:boolean:INLINE"));
        schemas.put(AiObservationAccounting.class, fields("cells:java.util.Map:INDEX", "closed:boolean:INLINE",
                "overflowed:boolean:INLINE", "scopeComplete:boolean:INLINE", "collectorStarts:long:INLINE", "collectorTerminals:long:INLINE"));
        schemas.put(AiInputCaptureConfig.class, fields("observationSeed:java.lang.Long:JSON"));
        schemas.put(AiActionReference.class, fields("decisionId:java.lang.String:JSON", "actionId:java.lang.String:JSON"));
        return new OwnerFieldPolicy(schemas);
    }
    public static OwnerFieldPolicy parents() {
        var schemas = new LinkedHashMap<>(collector().schemas);
        schemas.put(AiDecisionRecorder.class, fields("data:java.util.Map:JSON", "candidates:java.util.List:JSON", "details:java.util.Map:INDEX",
                "started:long:INLINE", "closed:boolean:INLINE", "publicationClosed:boolean:INLINE", "evaluationFailure:java.lang.String:JSON",
                "viewer:forge.game.player.Player:ENGINE", "assessment:forge.ai.AiDecisionRecorder$Assessment:INDEX", "assessmentSequence:long:INLINE",
                "targetChoices:java.util.List:INDEX", "targetCaptureAccounting:forge.ai.AiCaptureAccounting:INDEX", "searchCaptureAccounting:forge.ai.AiCaptureAccounting:INDEX",
                "targetCapturesInFlight:int:INLINE", "targetChoicesOmittedByBudget:long:INLINE", "interruptedTargetCaptures:long:INLINE",
                "targetProvenance:forge.ai.AiTargetProvenance:INDEX", "searchTargetApplications:java.util.List:INDEX", "searchTargetCaptureDeclared:boolean:INLINE",
                "searchTargetCapturesInFlight:int:INLINE", "searchTargetBudgetOmissions:long:INLINE", "searchTargetInterruptedCaptures:long:INLINE"));
        schemas.put(type("forge.ai.AiDecisionRecorder$Assessment"), fields("candidate:forge.game.spellability.SpellAbility:ENGINE", "id:java.lang.String:JSON", "ordinal:long:INLINE", "index:java.lang.Integer:JSON"));
        schemas.put(type("forge.ai.AiDecisionRecorder$TargetChoice"), fields("origin:forge.ai.AiDecisionRecorder$Assessment:INDEX",
                "evaluatedAbility:forge.game.spellability.SpellAbility:ENGINE", "data:java.util.Map:JSON", "this$0:forge.ai.AiDecisionRecorder:INDEX"));
        schemas.put(type("forge.ai.AiDecisionRecorder$SearchTargetApplication"), fields("candidate:forge.game.spellability.SpellAbility:ENGINE",
                "record:java.util.Map:JSON", "before:forge.ai.AiDecisionRecorder$SearchPlan:INDEX", "choiceId:java.lang.String:JSON", "visible:boolean:INLINE", "this$0:forge.ai.AiDecisionRecorder:INDEX"));
        schemas.put(type("forge.ai.AiDecisionRecorder$SearchPlan"), fields("groups:java.util.List:INDEX", "truncated:boolean:INLINE"));
        schemas.put(type("forge.ai.AiDecisionRecorder$SearchPlanGroup"), fields("ability:forge.game.spellability.SpellAbility:ENGINE", "abilityId:long:INLINE",
                "state:java.lang.Object:BORROWED_MARKER", "targets:java.util.List:JSON", "truncated:boolean:INLINE"));
        schemas.put(AiCaptureAccounting.class, fields("family:forge.ai.AiCaptureAccounting$Family:INDEX", "counts:[J:INDEX", "closed:boolean:INLINE", "overflowed:boolean:INLINE"));
        schemas.put(AiActionTracker.class, fields("game:forge.game.Game:ENGINE", "observation:forge.game.event.EventEmissionObserver$Subscription:SUBSCRIPTION_FENCE",
                "actions:java.util.List:INDEX", "retired:boolean:INLINE", "selectionGeneration:java.lang.Object:MARKER"));
        schemas.put(AiActionTracker.Attempt.class, fields("identity:java.util.Map:JSON", "aliases:java.util.Set:INDEX", "started:boolean:INLINE", "activationsBefore:int:INLINE",
                "executedAbilityId:java.lang.Long:JSON", "stackId:java.lang.Long:JSON", "targetProvenance:forge.ai.AiTargetProvenance:INDEX"));
        schemas.put(AiTargetProvenance.class, fields("states:java.util.Map:BORROWED_IDENTITY_KEYS", "schemaVersion:int:INLINE"));
        schemas.put(AiTargetProvenance.Origin.class, fields("choiceId:java.lang.String:JSON", "chooserPlayerId:long:INLINE", "selected:java.util.Map:JSON",
                "abilityIndex:java.lang.Integer:JSON", "targetIndex:java.lang.Integer:JSON"));
        return new OwnerFieldPolicy(schemas);
    }
}
