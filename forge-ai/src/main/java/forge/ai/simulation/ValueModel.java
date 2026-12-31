package forge.ai.simulation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import forge.game.Game;
import forge.game.player.Player;

/**
 * Pure-Java in-process GBDT 4-class softmax position-value scorer ({@code VALUE_GBDT_V1}, F5-E2-T1).
 *
 * <p>Zero external runtime dependencies: loads a validated JSON tree ensemble exported by
 * {@code tools/value-pilot/} and evaluates {@link ValueStateFeatures} in microseconds inside
 * {@link FlatMonteCarloPicker}. Unsupported games, zero blend weight, or runtime errors cleanly
 * fall back to a zero residual (exact frozen heuristic baseline).
 */
public final class ValueModel {
    public static final String SCHEMA_VERSION = "VALUE_GBDT_V1";
    private static final double UNIFORM_FOUR_SEAT_PROB = 0.25;
    private static final double UNIFORM_FOUR_SEAT_LOGIT = Math.log(UNIFORM_FOUR_SEAT_PROB / (1.0 - UNIFORM_FOUR_SEAT_PROB));
    private static final double PROB_EPS = 1e-6;

    public enum BlendMode {
        PROB_CENTERED,
        LOGIT_CENTERED
    }

    private static final class Tree {
        final int classIndex;
        final int[] feature;
        final double[] threshold;
        final int[] left;
        final int[] right;
        final double[] value;

        Tree(final int classIndex, final int[] feature, final double[] threshold,
             final int[] left, final int[] right, final double[] value) {
            this.classIndex = classIndex;
            this.feature = feature;
            this.threshold = threshold;
            this.left = left;
            this.right = right;
            this.value = value;
        }

        double evaluate(final double[] features) {
            int node = 0;
            while (feature[node] >= 0) {
                node = features[feature[node]] <= threshold[node] ? left[node] : right[node];
            }
            return value[node];
        }
    }

    private final String featureContract;
    private final int featureCount;
    private final int numClasses;
    private final double temperature;
    private final BlendMode blendMode;
    private final double blendWeight;
    private final double[] baseScores;
    private final Tree[] trees;
    private final AtomicLong evaluations = new AtomicLong();
    private final AtomicLong fallbackUnsupported = new AtomicLong();
    private final AtomicLong fallbackErrors = new AtomicLong();

    private ValueModel(final String featureContract, final int featureCount, final int numClasses,
                       final double temperature, final BlendMode blendMode, final double blendWeight,
                       final double[] baseScores, final Tree[] trees) {
        this.featureContract = featureContract;
        this.featureCount = featureCount;
        this.numClasses = numClasses;
        this.temperature = temperature;
        this.blendMode = blendMode;
        this.blendWeight = blendWeight;
        this.baseScores = baseScores;
        this.trees = trees;
    }

    public static ValueModel load(final Path path) throws IOException {
        final String content = Files.readString(path, StandardCharsets.UTF_8);
        return parseJson(content);
    }

    /** Loads a model or returns {@code null} on any I/O or validation error (resilient fallback). */
    public static ValueModel tryLoad(final Path path) {
        if (path == null) {
            return null;
        }
        try {
            return load(path);
        } catch (final IOException | IllegalArgumentException e) {
            return null;
        }
    }

    public static ValueModel parseJson(final String json) {
        final Object parsed = new StrictJsonParser(json).parseRoot();
        final Map<String, Object> root = requireObject(parsed, "root");
        final String schema = requireString(root, "schemaVersion");
        if (!SCHEMA_VERSION.equals(schema)) {
            throw new IllegalArgumentException("Unsupported schemaVersion: " + schema);
        }
        final String contract = requireString(root, "featureContract");
        final List<String> expectedNames = ValueStateFeatures.featureNamesForContract(contract);
        final int expectedCount = expectedNames.size();
        final List<Object> names = requireArray(root, "featureNames");
        if (names.size() != expectedCount) {
            throw new IllegalArgumentException("featureNames length mismatch for " + contract + ": " + names.size());
        }
        for (int i = 0; i < names.size(); i++) {
            final String actual = requireStringValue(names.get(i), "featureNames[" + i + "]");
            final String expected = expectedNames.get(i);
            if (!expected.equals(actual)) {
                throw new IllegalArgumentException("featureNames[" + i + "] expected " + expected + " got " + actual);
            }
        }
        final int numClasses = requireInt(root, "numClasses");
        if (numClasses != ValueStateFeatures.NUM_SEATS) {
            throw new IllegalArgumentException("Expected numClasses=4, got " + numClasses);
        }
        final double temperature = requireFiniteDouble(root, "temperature");
        if (temperature <= 0.0) {
            throw new IllegalArgumentException("temperature must be positive: " + temperature);
        }
        final BlendMode blendMode;
        try {
            blendMode = BlendMode.valueOf(requireString(root, "blendMode"));
        } catch (final IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown blendMode", e);
        }
        final double blendWeight = requireFiniteDouble(root, "blendWeight");
        final List<Object> rawBase = requireArray(root, "baseScores");
        if (rawBase.size() != numClasses) {
            throw new IllegalArgumentException("baseScores length mismatch: " + rawBase.size());
        }
        final double[] baseScores = new double[numClasses];
        for (int c = 0; c < numClasses; c++) {
            baseScores[c] = requireFiniteDoubleValue(rawBase.get(c), "baseScores[" + c + "]");
        }
        final List<Object> rawTrees = requireArray(root, "trees");
        final Tree[] trees = new Tree[rawTrees.size()];
        for (int t = 0; t < rawTrees.size(); t++) {
            trees[t] = parseTree(requireObject(rawTrees.get(t), "trees[" + t + "]"), numClasses, expectedCount, t);
        }
        return new ValueModel(contract, expectedCount, numClasses, temperature, blendMode, blendWeight, baseScores, trees);
    }

    private static Tree parseTree(final Map<String, Object> obj, final int numClasses,
                                  final int featureCount, final int treeIndex) {
        final int classIndex = requireInt(obj, "classIndex");
        if (classIndex < 0 || classIndex >= numClasses) {
            throw new IllegalArgumentException("trees[" + treeIndex + "].classIndex out of range: " + classIndex);
        }
        final int[] feature = requireIntArray(obj, "feature");
        final double[] threshold = requireDoubleArray(obj, "threshold");
        final int[] left = requireIntArray(obj, "left");
        final int[] right = requireIntArray(obj, "right");
        final double[] value = requireDoubleArray(obj, "value");
        final int n = feature.length;
        if (n == 0 || threshold.length != n || left.length != n || right.length != n || value.length != n) {
            throw new IllegalArgumentException("trees[" + treeIndex + "] node arrays must be non-empty and equal length");
        }
        final int[] state = new int[n]; // 0=unvisited, 1=visiting, 2=visited
        validateAcyclic(0, feature, left, right, state, featureCount, treeIndex);
        return new Tree(classIndex, feature, threshold, left, right, value);
    }

    private static void validateAcyclic(final int node, final int[] feature, final int[] left, final int[] right,
                                        final int[] state, final int featureCount, final int treeIndex) {
        if (node < 0 || node >= feature.length) {
            throw new IllegalArgumentException("trees[" + treeIndex + "] node index out of range: " + node);
        }
        if (state[node] == 1) {
            throw new IllegalArgumentException("trees[" + treeIndex + "] contains cycle at node " + node);
        }
        if (state[node] == 2) {
            return;
        }
        state[node] = 1;
        final int feat = feature[node];
        if (feat >= 0) {
            if (feat >= featureCount) {
                throw new IllegalArgumentException("trees[" + treeIndex + "] feature out of range: " + feat);
            }
            validateAcyclic(left[node], feature, left, right, state, featureCount, treeIndex);
            validateAcyclic(right[node], feature, left, right, state, featureCount, treeIndex);
        }
        state[node] = 2;
    }

    public String getFeatureContract() {
        return featureContract;
    }

    public int getFeatureCount() {
        return featureCount;
    }

    public double getBlendWeight() {
        return blendWeight;
    }

    public BlendMode getBlendMode() {
        return blendMode;
    }

    public double getTemperature() {
        return temperature;
    }

    public int getTreeCount() {
        return trees.length;
    }

    public long evaluations() {
        return evaluations.get();
    }

    public long fallbackUnsupported() {
        return fallbackUnsupported.get();
    }

    public long fallbackErrors() {
        return fallbackErrors.get();
    }

    /** Computes calibrated 4-seat win probabilities {@code [p0, p1, p2, p3]} from a contract-sized feature vector. */
    public double[] predictProbabilities(final double[] features) {
        if (features == null || features.length != featureCount) {
            throw new IllegalArgumentException("Expected " + featureCount + " features for " + featureContract);
        }
        final double[] logits = new double[numClasses];
        System.arraycopy(baseScores, 0, logits, 0, numClasses);
        for (final Tree tree : trees) {
            logits[tree.classIndex] += tree.evaluate(features);
        }
        double maxLogit = Double.NEGATIVE_INFINITY;
        for (int c = 0; c < numClasses; c++) {
            logits[c] /= temperature;
            if (logits[c] > maxLogit) {
                maxLogit = logits[c];
            }
        }
        final double[] probs = new double[numClasses];
        double sum = 0.0;
        for (int c = 0; c < numClasses; c++) {
            final double e = Math.exp(logits[c] - maxLogit);
            probs[c] = e;
            sum += e;
        }
        if (!Double.isFinite(sum) || sum <= 0.0) {
            throw new IllegalStateException("Non-finite softmax denominator");
        }
        for (int c = 0; c < numClasses; c++) {
            probs[c] /= sum;
        }
        return probs;
    }

    /** Converts relative seat 0 win probability into the additive residual for {@code FlatMonteCarloPicker}. */
    public long deltaFromProbabilities(final double[] probs) {
        if (blendWeight == 0.0) {
            return 0L;
        }
        final double p0 = probs[0];
        if (!Double.isFinite(p0)) {
            throw new IllegalStateException("Non-finite probability");
        }
        final double centered;
        if (blendMode == BlendMode.PROB_CENTERED) {
            centered = p0 - UNIFORM_FOUR_SEAT_PROB;
        } else {
            final double clamped = Math.max(PROB_EPS, Math.min(1.0 - PROB_EPS, p0));
            centered = Math.log(clamped / (1.0 - clamped)) - UNIFORM_FOUR_SEAT_LOGIT;
        }
        return Math.round(blendWeight * centered);
    }

    /**
     * Evaluates a simulated game state for {@code simAi}, returning the additive score residual or {@code 0L}
     * on zero weight, unsupported format/seat count, or any evaluation error.
     */
    public long scoreDelta(final Game simGame, final Player simAi) {
        if (blendWeight == 0.0) {
            return 0L;
        }
        try {
            final double[] features = ValueStateFeatures.extractForContract(featureContract, simGame, simAi);
            if (features == null) {
                fallbackUnsupported.incrementAndGet();
                return 0L;
            }
            final double[] probs = predictProbabilities(features);
            final long delta = deltaFromProbabilities(probs);
            evaluations.incrementAndGet();
            return delta;
        } catch (final RuntimeException e) {
            fallbackErrors.incrementAndGet();
            return 0L;
        }
    }

    /**
     * Batch parity CLI for cross-language verification: reads a model JSON and a JSONL file of
     * {@code {"features": [...]}} rows, printing one JSON line with {@code probs} and {@code delta} per row.
     */
    public static void main(final String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("Usage: ValueModel <model.json> <vectors.jsonl>");
            System.exit(2);
        }
        final ValueModel model = load(Path.of(args[0]));
        final List<String> lines = Files.readAllLines(Path.of(args[1]), StandardCharsets.UTF_8);
        for (final String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            final Map<String, Object> row = requireObject(new StrictJsonParser(line).parseRoot(), "row");
            final double[] features = requireDoubleArray(row, "features");
            final double[] probs = model.predictProbabilities(features);
            final long delta = model.deltaFromProbabilities(probs);
            System.out.printf("{\"probs\":[%.12g,%.12g,%.12g,%.12g],\"delta\":%d}%n",
                    probs[0], probs[1], probs[2], probs[3], delta);
        }
    }

    // --------------------------------------------------------------------------------------- JSON helpers

    @SuppressWarnings("unchecked")
    private static Map<String, Object> requireObject(final Object value, final String ctx) {
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException(ctx + " must be a JSON object");
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> requireArray(final Map<String, Object> obj, final String key) {
        final Object value = obj.get(key);
        if (!(value instanceof List<?>)) {
            throw new IllegalArgumentException(key + " must be a JSON array");
        }
        return (List<Object>) value;
    }

    private static String requireString(final Map<String, Object> obj, final String key) {
        return requireStringValue(obj.get(key), key);
    }

    private static String requireStringValue(final Object value, final String ctx) {
        if (!(value instanceof String)) {
            throw new IllegalArgumentException(ctx + " must be a JSON string");
        }
        return (String) value;
    }

    private static int requireInt(final Map<String, Object> obj, final String key) {
        return requireIntValue(obj.get(key), key);
    }

    private static int requireIntValue(final Object value, final String ctx) {
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException(ctx + " must be an integer");
        }
        final double d = ((Number) value).doubleValue();
        if (!Double.isFinite(d) || d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(ctx + " must be an integer, got " + value);
        }
        return (int) d;
    }

    private static double requireFiniteDouble(final Map<String, Object> obj, final String key) {
        return requireFiniteDoubleValue(obj.get(key), key);
    }

    private static double requireFiniteDoubleValue(final Object value, final String ctx) {
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException(ctx + " must be a number");
        }
        final double d = ((Number) value).doubleValue();
        if (!Double.isFinite(d)) {
            throw new IllegalArgumentException(ctx + " must be finite");
        }
        return d;
    }

    private static int[] requireIntArray(final Map<String, Object> obj, final String key) {
        final List<Object> list = requireArray(obj, key);
        final int[] out = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            out[i] = requireIntValue(list.get(i), key + "[" + i + "]");
        }
        return out;
    }

    private static double[] requireDoubleArray(final Map<String, Object> obj, final String key) {
        final List<Object> list = requireArray(obj, key);
        final double[] out = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            out[i] = requireFiniteDoubleValue(list.get(i), key + "[" + i + "]");
        }
        return out;
    }

    /** Minimal strict RFC 8259 JSON parser rejecting duplicate object keys, NaN/Inf, and trailing tokens. */
    private static final class StrictJsonParser {
        private final String s;
        private int pos;

        StrictJsonParser(final String s) {
            if (s == null) {
                throw new IllegalArgumentException("JSON input is null");
            }
            this.s = s;
        }

        Object parseRoot() {
            skipWs();
            final Object value = parseValue();
            skipWs();
            if (pos != s.length()) {
                throw new IllegalArgumentException("Unexpected trailing JSON content at " + pos);
            }
            return value;
        }

        private Object parseValue() {
            skipWs();
            if (pos >= s.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            final char c = s.charAt(pos);
            if (c == '{') {
                return parseObject();
            }
            if (c == '[') {
                return parseArray();
            }
            if (c == '"') {
                return parseString();
            }
            if (c == 't') {
                expectLiteral("true");
                return Boolean.TRUE;
            }
            if (c == 'f') {
                expectLiteral("false");
                return Boolean.FALSE;
            }
            if (c == 'n') {
                expectLiteral("null");
                return null;
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return parseNumber();
            }
            throw new IllegalArgumentException("Unexpected JSON token '" + c + "' at " + pos);
        }

        private Map<String, Object> parseObject() {
            pos++; // '{'
            final Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected string key at " + pos);
                }
                final String key = parseString();
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Expected ':' at " + pos);
                }
                pos++;
                final Object val = parseValue();
                if (map.containsKey(key)) {
                    throw new IllegalArgumentException("Duplicate JSON key: " + key);
                }
                map.put(key, val);
                skipWs();
                if (pos >= s.length()) {
                    throw new IllegalArgumentException("Unterminated JSON object");
                }
                final char next = s.charAt(pos++);
                if (next == '}') {
                    return map;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("Expected ',' or '}' at " + (pos - 1));
                }
            }
        }

        private List<Object> parseArray() {
            pos++; // '['
            final List<Object> list = new ArrayList<>();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (pos >= s.length()) {
                    throw new IllegalArgumentException("Unterminated JSON array");
                }
                final char next = s.charAt(pos++);
                if (next == ']') {
                    return list;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("Expected ',' or ']' at " + (pos - 1));
                }
            }
        }

        private String parseString() {
            pos++; // '"'
            final StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                final char c = s.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c < 0x20) {
                    throw new IllegalArgumentException("Unescaped control character in string");
                }
                if (c == '\\') {
                    if (pos >= s.length()) {
                        throw new IllegalArgumentException("Unterminated escape sequence");
                    }
                    final char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > s.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape");
                            }
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Invalid escape '\\" + esc + "'");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Double parseNumber() {
            final int start = pos;
            if (s.charAt(pos) == '-') {
                pos++;
            }
            if (pos >= s.length()) {
                throw new IllegalArgumentException("Invalid number at " + start);
            }
            if (s.charAt(pos) == '0') {
                pos++;
            } else if (s.charAt(pos) >= '1' && s.charAt(pos) <= '9') {
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') {
                    pos++;
                }
            } else {
                throw new IllegalArgumentException("Invalid number at " + start);
            }
            if (pos < s.length() && s.charAt(pos) == '.') {
                pos++;
                final int fracStart = pos;
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') {
                    pos++;
                }
                if (pos == fracStart) {
                    throw new IllegalArgumentException("Invalid fraction at " + start);
                }
            }
            if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) {
                    pos++;
                }
                final int expStart = pos;
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') {
                    pos++;
                }
                if (pos == expStart) {
                    throw new IllegalArgumentException("Invalid exponent at " + start);
                }
            }
            final double d = Double.parseDouble(s.substring(start, pos));
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("Non-finite number at " + start);
            }
            return d;
        }

        private void expectLiteral(final String literal) {
            if (!s.startsWith(literal, pos)) {
                throw new IllegalArgumentException("Expected '" + literal + "' at " + pos);
            }
            pos += literal.length();
        }

        private void skipWs() {
            while (pos < s.length()) {
                final char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }
    }
}
