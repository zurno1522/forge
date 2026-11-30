package forge.ai;

import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

/** Exact development-only field contracts. No sampled owner/identity is cached. */
public final class OwnerFieldPolicy {
    public enum Edge { INLINE, JSON, INDEX, BORROWED_INDEX, ENGINE, SHALLOW,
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
}
