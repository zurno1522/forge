package forge.ai;

import forge.game.event.Event;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Observational AI telemetry, independent of rules events and trace storage. */
public record AiDecisionEvent(Map<String, Object> data) implements Event {
    public AiDecisionEvent {
        data = freezeMap(data);
    }

    static Map<String, Object> freezeMap(final Map<?, ?> source) {
        if (source instanceof FrozenMap frozen) { return frozen; }
        final Map<String, Object> result = new LinkedHashMap<>();
        boolean trusted = true;
        for (final Map.Entry<?, ?> entry : source.entrySet()) {
            final String key = (String) entry.getKey();
            final Object value = freeze(entry.getValue());
            result.put(key, value);
            trusted &= trusted(value);
        }
        return trusted ? new FrozenMap(result) : Collections.unmodifiableMap(result);
    }

    private static Object freeze(final Object value) {
        if (value instanceof Map<?, ?> map) {
            return freezeMap(map);
        }
        if (value instanceof FrozenList) { return value; }
        if (value instanceof List<?> list) {
            final List<Object> result = new ArrayList<>();
            boolean trusted = true;
            for (final Object item : list) {
                final Object frozen = freeze(item);
                result.add(frozen);
                trusted &= trusted(frozen);
            }
            return trusted ? new FrozenList(result) : Collections.unmodifiableList(result);
        }
        if (value instanceof Number number) { return freezeNumber(number); }
        if (value == null || value instanceof String || value instanceof Boolean) {
            return value;
        }
        throw new IllegalArgumentException("Decision telemetry requires JSON values, got " + value.getClass());
    }

    private static boolean trusted(final Object value) {
        if (value == null || value instanceof String || value instanceof Boolean
                || value instanceof FrozenMap || value instanceof FrozenList || value instanceof FrozenNumber) { return true; }
        final Class<?> type = value.getClass();
        // Exact immutable numeric classes only; subclasses may retain mutable state.
        return type == Byte.class || type == Short.class || type == Integer.class
                || type == Long.class || type == Float.class || type == Double.class
                || type == BigInteger.class || type == BigDecimal.class;
    }

    private static Number freezeNumber(final Number number) {
        if (number instanceof Double d && !Double.isFinite(d)
                || number instanceof Float f && !Float.isFinite(f)) {
            throw new IllegalArgumentException("Decision telemetry requires a valid JSON number");
        }
        if (trusted(number)) { return number; }
        // Read custom code once, before publication; never retain the source Number.
        final String text = number.toString();
        if (text == null || !NumberGrammar.JSON.matcher(text).matches()) {
            throw new IllegalArgumentException("Decision telemetry requires a valid JSON number");
        }
        return new FrozenNumber(text);
    }

    /** Initialized only for custom numeric sources, outside the ordinary producer path. */
    private static final class NumberGrammar {
        private static final java.util.regex.Pattern JSON = java.util.regex.Pattern.compile(
                "-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");
    }

    /** Lossless JSON spelling, independent of caller-defined state and conversions. */
    private static final class FrozenNumber extends Number {
        private static final long serialVersionUID = 1L;
        private final String text;
        private FrozenNumber(final String text) { this.text = text; }
        @Override public int intValue() { return new BigDecimal(text).intValue(); }
        @Override public long longValue() { return new BigDecimal(text).longValue(); }
        @Override public float floatValue() { return Float.parseFloat(text); }
        @Override public double doubleValue() { return Double.parseDouble(text); }
        @Override public String toString() { return text; }
    }

    /** Only constructed from a fresh, recursively validated container owned here. */
    private static final class FrozenMap extends AbstractMap<String, Object> {
        private final Map<String, Object> values;
        private FrozenMap(final Map<String, Object> owned) { values = Collections.unmodifiableMap(owned); }
        @Override public Set<Entry<String, Object>> entrySet() { return values.entrySet(); }
        @Override public Set<String> keySet() { return values.keySet(); }
        @Override public Collection<Object> values() { return values.values(); }
        @Override public Object get(Object key) { return values.get(key); }
        @Override public Object getOrDefault(Object key, Object fallback) { return values.getOrDefault(key, fallback); }
        @Override public boolean containsKey(Object key) { return values.containsKey(key); }
        @Override public boolean containsValue(Object value) { return values.containsValue(value); }
        @Override public int size() { return values.size(); }
        // Delegate mutators too: even no-op attempts must throw before callbacks.
        @Override public Object put(String key, Object value) { return values.put(key, value); }
        @Override public Object remove(Object key) { return values.remove(key); }
        @Override public void putAll(Map<? extends String, ?> other) { values.putAll(other); }
        @Override public void clear() { values.clear(); }
        @Override public Object putIfAbsent(String key, Object value) { return values.putIfAbsent(key, value); }
        @Override public boolean remove(Object key, Object value) { return values.remove(key, value); }
        @Override public Object replace(String key, Object value) { return values.replace(key, value); }
        @Override public boolean replace(String key, Object oldValue, Object newValue) { return values.replace(key, oldValue, newValue); }
        @Override public void replaceAll(BiFunction<? super String, ? super Object, ?> function) { values.replaceAll(function); }
        @Override public Object computeIfAbsent(String key, Function<? super String, ?> function) { return values.computeIfAbsent(key, function); }
        @Override public Object computeIfPresent(String key, BiFunction<? super String, ? super Object, ?> function) { return values.computeIfPresent(key, function); }
        @Override public Object compute(String key, BiFunction<? super String, ? super Object, ?> function) { return values.compute(key, function); }
        @Override public Object merge(String key, Object value, BiFunction<? super Object, ? super Object, ?> function) { return values.merge(key, value, function); }
    }

    /** Owned immutable elements; no caller list or mutable numeric leaf earns trust. */
    private static final class FrozenList extends AbstractList<Object> implements RandomAccess {
        private final List<Object> values;
        private FrozenList(final List<Object> owned) { values = Collections.unmodifiableList(owned); }
        @Override public Object get(int index) { return values.get(index); }
        @Override public int size() { return values.size(); }
        @Override public List<Object> subList(int from, int to) { return values.subList(from, to); }
        @Override public Iterator<Object> iterator() { return values.iterator(); }
        @Override public ListIterator<Object> listIterator() { return values.listIterator(); }
        @Override public ListIterator<Object> listIterator(int index) { return values.listIterator(index); }
        @Override public Object set(int index, Object value) { return values.set(index, value); }
        @Override public boolean add(Object value) { return values.add(value); }
        @Override public void add(int index, Object value) { values.add(index, value); }
        @Override public Object remove(int index) { return values.remove(index); }
        @Override public boolean remove(Object value) { return values.remove(value); }
        @Override public boolean addAll(Collection<?> other) { return values.addAll(other); }
        @Override public boolean addAll(int index, Collection<?> other) { return values.addAll(index, other); }
        @Override public void clear() { values.clear(); }
        @Override public boolean removeAll(Collection<?> other) { return values.removeAll(other); }
        @Override public boolean retainAll(Collection<?> other) { return values.retainAll(other); }
        @Override public boolean removeIf(Predicate<? super Object> predicate) { return values.removeIf(predicate); }
        @Override public void replaceAll(UnaryOperator<Object> operator) { values.replaceAll(operator); }
        @Override public void sort(Comparator<? super Object> comparator) { values.sort(comparator); }
    }
}
