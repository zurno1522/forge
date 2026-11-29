package forge.ai;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class AiDecisionNumericTest {
    @DataProvider public Object[][] events() { return new Object[][]{{"decision"}, {"choice"}, {"execution"}}; }

    private static Map<String, Object> publish(String kind, Map<String, Object> source) {
        return switch (kind) {
            case "decision" -> new AiDecisionEvent(source).data();
            case "choice" -> new AiChoiceEvent(source).data();
            case "execution" -> new AiActionExecutionEvent(source).data();
            default -> throw new AssertionError(kind);
        };
    }

    @Test(dataProvider = "events", groups = {"UnitTest", "fast"})
    public void laterSourceMutationCannotChangeAnyPublishedEvent(String kind) {
        final var source = new AtomicLong(Long.MAX_VALUE);
        final var nested = new ArrayList<Object>(List.of(source));
        final var data = publish(kind, Map.of("items", nested));
        source.set(0); nested.clear();
        final var snapshot = (Number) ((List<?>) data.get("items")).get(0);
        Assert.assertNotSame(snapshot, source);
        Assert.assertEquals(snapshot.toString(), "9223372036854775807");
        Assert.assertEquals(snapshot.longValue(), Long.MAX_VALUE);
        Assert.assertSame(publish(kind, data), data);
    }

    private static Number spelling(String text, AtomicInteger calls) {
        return new Number() {
            public int intValue() { throw new AssertionError("Do not round the source"); }
            public long longValue() { throw new AssertionError("Do not round the source"); }
            public float floatValue() { throw new AssertionError("Do not round the source"); }
            public double doubleValue() { throw new AssertionError("Do not round the source"); }
            @Override public String toString() { calls.incrementAndGet(); return text; }
        };
    }

    @DataProvider public Object[][] validSpellings() {
        return new Object[][]{{"-0"}, {"0.000"}, {"1.2300"}, {"-12.50E+04"}, {"1e-999999999999"},
                {"1234567890123456789012345678901234567890"}};
    }

    @Test(dataProvider = "validSpellings", groups = {"UnitTest", "fast"})
    public void snapshotsKeepExactSpellingWithoutRereadingOrRounding(String text) {
        final var calls = new AtomicInteger();
        final Number original = spelling(text, calls);
        final var data = new AiDecisionEvent(Map.of("n", original)).data();
        final var snapshot = (Number) data.get("n");
        Assert.assertNotSame(snapshot, original);
        Assert.assertEquals(snapshot.toString(), text);
        Assert.assertSame(new AiDecisionEvent(data).data(), data);
        Assert.assertEquals(snapshot.toString(), text);
        Assert.assertEquals(calls.get(), 1);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void snapshotsProvideOrdinaryNumberConversionsFromCapturedSpelling() {
        final Number n = (Number) new AiDecisionEvent(Map.of("n", spelling("-12.750", new AtomicInteger()))).data().get("n");
        Assert.assertEquals(n.intValue(), -12); Assert.assertEquals(n.longValue(), -12L);
        Assert.assertEquals(n.floatValue(), -12.75f); Assert.assertEquals(n.doubleValue(), -12.75d);
        final Number large = (Number) new AiDecisionEvent(Map.of("n", spelling("1e999999999999", new AtomicInteger()))).data().get("n");
        Assert.assertEquals(large.toString(), "1e999999999999");
        Assert.expectThrows(NumberFormatException.class, large::longValue);
        Assert.assertEquals(large.doubleValue(), Double.POSITIVE_INFINITY);
    }

    @DataProvider public Object[][] invalidSpellings() {
        return new Object[][]{{null}, {""}, {" "}, {"1\n"}, {"+1"}, {"01"}, {"-01"}, {".5"}, {"1."},
                {"1e"}, {"1e+"}, {"--1"}, {"NaN"}, {"Infinity"}, {"0x1"}, {"１２"}, {"1,\"injected\":2"}};
    }

    @Test(dataProvider = "invalidSpellings", groups = {"UnitTest", "fast"})
    public void invalidCustomNumbersFailBeforePublicationWithoutEchoingTheirText(String text) {
        final var calls = new AtomicInteger();
        final var error = Assert.expectThrows(IllegalArgumentException.class,
                () -> new AiDecisionEvent(Map.of("n", spelling(text, calls))));
        Assert.assertEquals(error.getMessage(), "Decision telemetry requires a valid JSON number");
        Assert.assertEquals(calls.get(), 1);
    }

    @DataProvider public Object[][] nonfiniteNumbers() {
        return new Object[][]{{Double.NaN}, {Double.POSITIVE_INFINITY}, {Double.NEGATIVE_INFINITY},
                {Float.NaN}, {Float.POSITIVE_INFINITY}, {Float.NEGATIVE_INFINITY}};
    }

    @Test(dataProvider = "nonfiniteNumbers", groups = {"UnitTest", "fast"})
    public void nonfiniteBuiltinsCannotPublishInvalidJson(Number n) {
        Assert.expectThrows(IllegalArgumentException.class, () -> new AiDecisionEvent(Map.of("n", n)));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exactImmutableTypesKeepTheirIdentityAndSpelling() {
        for (Number n : List.of((byte) 1, (short) 2, 3, Long.MAX_VALUE, -0.0f, -0.0d,
                Float.MIN_VALUE, Double.MAX_VALUE, new BigDecimal("1.2300"), new BigInteger("123456789012345678901"))) {
            Assert.assertSame(new AiDecisionEvent(Map.of("n", n)).data().get("n"), n);
        }
    }

    @Test(groups = {"UnitTest", "fast"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void originalConversionFailureEscapesAndInvalidKeyStillFailsFirst() {
        final var failure = new IllegalStateException("original numeric source failed");
        final Number n = new AtomicLong(3) { @Override public String toString() { throw failure; } };
        Assert.assertSame(Assert.expectThrows(IllegalStateException.class,
                () -> new AiDecisionEvent(Map.of("n", n))), failure);
        final Map wrongKey = Map.of(7, n);
        Assert.expectThrows(ClassCastException.class, () -> new AiDecisionEvent(wrongKey));
    }
}
