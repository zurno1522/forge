package forge.ai;

import forge.game.Game;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class AiDecisionEventTest {
    @Test(groups = {"UnitTest", "fast"})
    public void ordinaryUnmodifiableViewsCannotHideMutableBackingTrees() {
        final var child = new LinkedHashMap<String, Object>();
        child.put("name", "before");
        final var items = new ArrayList<Object>();
        items.add(Collections.unmodifiableMap(child));
        final var source = new LinkedHashMap<String, Object>();
        source.put("items", Collections.unmodifiableList(items));
        final var first = new AiDecisionEvent(Collections.unmodifiableMap(source));
        child.put("name", "after"); items.clear(); source.clear();
        Assert.assertEquals(first.data(), Map.of("items", List.of(Map.of("name", "before"))));
        // A new publication can share this validated tree while its new envelope
        // still detaches its own mutable builder.
        final var next = new LinkedHashMap<String, Object>();
        next.put("prior", first.data()); next.put("status", "new");
        final var second = new AiDecisionEvent(next);
        next.put("status", "mutated");
        Assert.assertEquals(second.data().get("status"), "new");
        Assert.assertEquals(second.data().get("prior"), first.data());
        Assert.assertSame(second.data().get("prior"), first.data());
        Assert.assertSame(new AiDecisionEvent(first.data()).data(), first.data());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void orderNullsNumericSpellingAndCollectionValueSemanticsRemainStable() {
        final var source = new LinkedHashMap<String, Object>();
        source.put(null, null); source.put("text", "α 🧪"); source.put("flag", false);
        source.put("numbers", List.of((byte) 1, (short) 2, 3, Long.MAX_VALUE,
                1.25f, 2.5d, new BigInteger("123456789012345678901"), new BigDecimal("1.2300")));
        final var frozen = new AiDecisionEvent(source).data();
        Assert.assertEquals(new ArrayList<>(frozen.keySet()), new ArrayList<>(source.keySet()));
        Assert.assertEquals(frozen, source); Assert.assertEquals(source, frozen);
        Assert.assertEquals(frozen.hashCode(), source.hashCode());
        Assert.assertEquals(frozen.toString(), source.toString());
        Assert.assertEquals(((List<?>) frozen.get("numbers")).get(7).toString(), "1.2300");
        Assert.assertEquals(frozen.getOrDefault("absent", "fallback"), "fallback");
        Assert.assertNull(frozen.getOrDefault(null, "fallback"));
    }

    @DataProvider public Object[][] unknownNumbers() {
        return new Object[][]{{new AtomicLong(3)}, {new Number() {
            public int intValue() { return 3; } public long longValue() { return 3; }
            public float floatValue() { return 3; } public double doubleValue() { return 3; }
            @Override public String toString() { return "3"; }
        }}, {new BigDecimal("3") { }}, {new BigInteger("3") { }}};
    }

    @Test(dataProvider = "unknownNumbers", groups = {"UnitTest", "fast"})
    public void unknownAndSubclassedNumbersNeverConferContainerTrust(Number number) {
        final var items = new ArrayList<Object>(List.of(number));
        final var source = new LinkedHashMap<String, Object>();
        source.put("items", items);
        final var first = new AiDecisionEvent(source).data();
        final var second = new AiDecisionEvent(first).data();
        items.clear(); source.clear();
        Assert.assertEquals(((List<?>) first.get("items")).size(), 1);
        Assert.assertEquals(second, first);
        Assert.assertNotSame(second, first);
        Assert.assertNotSame(second.get("items"), first.get("items"));
        Assert.assertSame(((List<?>) second.get("items")).get(0), number,
                "The optimization must preserve legacy arbitrary-Number acceptance");
    }

    @DataProvider public Object[][] unsupportedValues() {
        return new Object[][]{{new Object()}, {new int[]{1}}, {'x'}, {java.util.Set.of(1)},
                {org.mockito.Mockito.mock(Game.class)}};
    }
    @Test(dataProvider = "unsupportedValues", groups = {"UnitTest", "fast"})
    public void ordinaryWrappersStillValidateAndRejectUnsupportedOrEngineObjects(Object value) {
        Assert.expectThrows(IllegalArgumentException.class, () -> new AiDecisionEvent(
                Collections.unmodifiableMap(Map.of("items", Collections.unmodifiableList(List.of(value))))));
    }

    @Test(groups = {"UnitTest", "fast"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void nonStringMapKeysRetainTheirRejectionBoundary() {
        final Map wrong = Map.of(7, "value");
        Assert.expectThrows(ClassCastException.class, () -> new AiDecisionEvent(wrong));
        final Map wrongKeyAndValue = Map.of(7, List.of(new Object()));
        Assert.expectThrows(ClassCastException.class, () -> new AiDecisionEvent(wrongKeyAndValue));
    }

    @DataProvider public Object[][] mapMutations() {
        return new Object[][]{{"put"}, {"remove"}, {"putAll"}, {"clear"}, {"putIfAbsent"},
                {"removePair"}, {"replace"}, {"replacePair"}, {"replaceAll"}, {"computeIfAbsent"},
                {"computeIfPresent"}, {"compute"}, {"merge"}, {"entry"}, {"keyRemoveIf"},
                {"valuesClear"}, {"entryIterator"}};
    }
    @Test(dataProvider = "mapMutations", groups = {"UnitTest", "fast"})
    public void mapViewsAndDefaultMutationsRejectBeforeCallbacks(String operation) {
        final var map = new AiDecisionEvent(Map.of("a", 1)).data();
        final var calls = new AtomicInteger();
        Assert.expectThrows(UnsupportedOperationException.class, () -> {
            switch (operation) {
                case "put" -> map.put("b", 2);
                case "remove" -> map.remove("absent");
                case "putAll" -> map.putAll(Map.of());
                case "clear" -> map.clear();
                case "putIfAbsent" -> map.putIfAbsent("a", 2);
                case "removePair" -> map.remove("absent", 2);
                case "replace" -> map.replace("absent", 2);
                case "replacePair" -> map.replace("absent", 1, 2);
                case "replaceAll" -> map.replaceAll((k, v) -> calls.incrementAndGet());
                case "computeIfAbsent" -> map.computeIfAbsent("a", k -> calls.incrementAndGet());
                case "computeIfPresent" -> map.computeIfPresent("absent", (k, v) -> calls.incrementAndGet());
                case "compute" -> map.compute("a", (k, v) -> calls.incrementAndGet());
                case "merge" -> map.merge("a", 2, (a, b) -> calls.incrementAndGet());
                case "entry" -> map.entrySet().iterator().next().setValue(2);
                case "keyRemoveIf" -> map.keySet().removeIf(k -> { calls.incrementAndGet(); return false; });
                case "valuesClear" -> map.values().clear();
                case "entryIterator" -> { var iterator = map.entrySet().iterator(); iterator.next(); iterator.remove(); }
                default -> throw new AssertionError(operation);
            }
        });
        Assert.assertEquals(calls.get(), 0);
        Assert.assertEquals(map, Map.of("a", 1));
    }

    @DataProvider public Object[][] listMutations() {
        final var result = new ArrayList<Object[]>();
        for (boolean empty : List.of(false, true)) {
            for (String operation : List.of("set", "add", "addAt", "removeAt", "removeValue", "addAll", "addAllAt",
                    "clear", "removeAll", "retainAll", "removeIf", "replaceAll", "sort", "subListClear",
                    "iteratorRemove", "listIteratorSet", "listIteratorAdd")) {
                result.add(new Object[]{empty, operation});
            }
        }
        return result.toArray(Object[][]::new);
    }
    @Test(dataProvider = "listMutations", groups = {"UnitTest", "fast"})
    @SuppressWarnings("unchecked")
    public void listViewsAndNoOpMutationsRemainUnmodifiable(boolean empty, String operation) {
        final List<Object> expected = empty ? List.of() : List.of(1, 2);
        final var list = (List<Object>) new AiDecisionEvent(Map.of("items", expected)).data().get("items");
        final var calls = new AtomicInteger();
        Assert.expectThrows(UnsupportedOperationException.class, () -> {
            switch (operation) {
                case "set" -> list.set(0, 3);
                case "add" -> list.add(3);
                case "addAt" -> list.add(0, 3);
                case "removeAt" -> list.remove(0);
                case "removeValue" -> list.remove("absent");
                case "addAll" -> list.addAll(List.of());
                case "addAllAt" -> list.addAll(0, List.of());
                case "clear" -> list.clear();
                case "removeAll" -> list.removeAll(List.of());
                case "retainAll" -> list.retainAll(expected);
                case "removeIf" -> list.removeIf(v -> { calls.incrementAndGet(); return false; });
                case "replaceAll" -> list.replaceAll(v -> calls.incrementAndGet());
                case "sort" -> list.sort((a, b) -> calls.incrementAndGet());
                case "subListClear" -> list.subList(0, 0).clear();
                case "iteratorRemove" -> list.iterator().remove();
                case "listIteratorSet" -> list.listIterator().set(3);
                case "listIteratorAdd" -> list.listIterator().add(3);
                default -> throw new AssertionError(operation);
            }
        });
        Assert.assertEquals(calls.get(), 0); Assert.assertEquals(list, expected);
    }
}
