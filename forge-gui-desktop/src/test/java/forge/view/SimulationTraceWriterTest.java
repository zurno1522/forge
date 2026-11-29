package forge.view;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.DataProvider;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SimulationTraceWriterTest {
    @Test(groups = {"UnitTest", "fast"})
    public void publishedNumericSnapshotKeepsItsValueAndExactSpellingAtPhysicalWrite() throws Exception {
        final Path file = Files.createTempFile("forge-frozen-number-", ".jsonl");
        final var mutable = new java.util.concurrent.atomic.AtomicLong(1234567890123456789L);
        final var reads = new java.util.concurrent.atomic.AtomicInteger();
        final Number custom = new Number() {
            public int intValue() { throw new AssertionError(); }
            public long longValue() { throw new AssertionError(); }
            public float floatValue() { throw new AssertionError(); }
            public double doubleValue() { throw new AssertionError(); }
            @Override public String toString() { reads.incrementAndGet(); return "-0.12300E+04"; }
        };
        final var data = new LinkedHashMap<String, Object>();
        data.put("mutable", mutable); data.put("custom", custom);
        final var event = new forge.ai.AiDecisionEvent(data);
        mutable.set(0); data.clear();
        try {
            try (var writer = SimulationTraceWriter.open(file.toString())) {
                writer.write(event.data()); writer.write(new forge.ai.AiChoiceEvent(event.data()).data());
            }
            final String line = "{\"mutable\":1234567890123456789,\"custom\":-0.12300E+04}" + System.lineSeparator();
            Assert.assertEquals(Files.readAllBytes(file), (line + line).getBytes(StandardCharsets.UTF_8));
            Assert.assertEquals(reads.get(), 1);
        } finally { Files.deleteIfExists(file); }
    }

    @DataProvider public Object[][] controls() {
        final String[] escaped={"\\u0000","\\u0001","\\u0002","\\u0003","\\u0004","\\u0005","\\u0006","\\u0007","\\b","\\t","\\n","\\u000b","\\f","\\r","\\u000e","\\u000f","\\u0010","\\u0011","\\u0012","\\u0013","\\u0014","\\u0015","\\u0016","\\u0017","\\u0018","\\u0019","\\u001a","\\u001b","\\u001c","\\u001d","\\u001e","\\u001f"};
        final Object[][] cases=new Object[escaped.length][];
        for(int i=0;i<escaped.length;i++)cases[i]=new Object[]{new String(new char[]{(char)i}),escaped[i]};return cases;
    }

    @Test(dataProvider="controls",groups={"UnitTest","fast"})
    public void everyC0ControlKeepsItsExactWireSpelling(String input,String escaped) throws Exception {
        final Path file=Files.createTempFile("forge-control-",".jsonl");
        try {
            try(var writer=SimulationTraceWriter.open(file.toString())){writer.write(Map.of("v",input));}
            Assert.assertEquals(Files.readString(file),"{\"v\":\""+escaped+"\"}"+System.lineSeparator());
        } finally {Files.deleteIfExists(file);}
    }

    @Test(groups={"UnitTest","fast"}) public void plainSpansEscapesAndSupplementaryUnicodeKeepExactUtf8Bytes() throws Exception {
        final Path file=Files.createTempFile("forge-unicode-",".jsonl");
        final String plain="αé 🧪 <>/& "+(char)0x2028+(char)0x2029;
        final String longSpan="long plain span ".repeat(1000);
        final var record=new LinkedHashMap<String,Object>();record.put("","");record.put("v","\"\\\n"+plain+longSpan+"\t\\\"");
        final String expected="{\"\":\"\",\"v\":\"\\\"\\\\\\n"+plain+longSpan+"\\t\\\\\\\"\"}"+System.lineSeparator();
        try {
            try(var writer=SimulationTraceWriter.open(file.toString())){writer.write(record);}
            Assert.assertEquals(Files.readAllBytes(file),expected.getBytes(StandardCharsets.UTF_8));
        } finally {Files.deleteIfExists(file);}
    }

    @DataProvider
    public Object[][] bufferBoundaries() {
        return new Object[][]{{8184}, {8185}, {8186}};
    }

    @Test(dataProvider = "bufferBoundaries", groups = {"UnitTest", "fast"})
    public void supplementaryPairSurvivesBeforeAcrossAndAfterBufferBoundary(int prefixLength) throws Exception {
        final Path file = Files.createTempFile("forge-buffer-unicode-", ".jsonl");
        // The JSON prefix is six UTF-16 units; the writer's default buffer holds 8192.
        final String value = "x".repeat(prefixLength) + "🧪" + "y".repeat(8192);
        try {
            try (var writer = SimulationTraceWriter.open(file.toString())) {
                writer.write(Map.of("v", value));
            }
            Assert.assertEquals(Files.readAllBytes(file),
                    ("{\"v\":\"" + value + "\"}" + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private enum WireValue { VALUE }

    @Test(groups = {"UnitTest", "fast"})
    public void nonStringValuesAndMapKeysKeepTheirExistingEncoding() throws Exception {
        final Path file = Files.createTempFile("forge-wire-values-", ".jsonl");
        final var nested = new LinkedHashMap<Object, Object>();
        nested.put(7, WireValue.VALUE);
        nested.put(null, new Object() {
            @Override public String toString() { return "fallback\n\"\\"; }
        });
        final var record = new LinkedHashMap<String, Object>();
        record.put("n", Long.MAX_VALUE);
        record.put("decimal", new java.math.BigDecimal("1.2300"));
        record.put("bool", true);
        record.put("nested", nested);
        try {
            try (var writer = SimulationTraceWriter.open(file.toString())) { writer.write(record); }
            Assert.assertEquals(Files.readString(file),
                    "{\"n\":9223372036854775807,\"decimal\":1.2300,\"bool\":true,"
                    + "\"nested\":{\"7\":\"VALUE\",\"null\":\"fallback\\n\\\"\\\\\"}}" + System.lineSeparator());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @DataProvider public Object[][] malformedSurrogates() {return new Object[][]{{new String(new char[]{(char)0xd800})},{new String(new char[]{(char)0xdc00})}};}
    @Test(dataProvider="malformedSurrogates",groups={"UnitTest","fast"})
    public void malformedUtf16RemainsAVisibleUtf8Failure(String input) throws Exception {
        final Path file=Files.createTempFile("forge-bad-unicode-",".jsonl");
        try {
            Assert.expectThrows(IOException.class,()->{try(var writer=SimulationTraceWriter.open(file.toString())){writer.write(Map.of("v",input));}});
        } finally {Files.deleteIfExists(file);}
    }
    @DataProvider public Object[][] closeFailures() { return new Object[][]{{true},{false}}; }

    @Test(dataProvider="closeFailures",groups={"UnitTest","fast"})
    public void closePreservesPrimaryIOExceptionAndRetiresTheWriter(boolean sameFailure) throws Exception {
        final IOException primary=new IOException("flush failed"),secondary=sameFailure?primary:new IOException("close failed");
        final int[] calls={0,0};
        final BufferedWriter backend=new BufferedWriter(new StringWriter()) {
            @Override public void flush() throws IOException {calls[0]++;throw primary;}
            @Override public void close() throws IOException {calls[1]++;throw secondary;}
        };
        final var constructor=SimulationTraceWriter.class.getDeclaredConstructor(BufferedWriter.class);constructor.setAccessible(true);
        final var writer=constructor.newInstance(backend);
        Assert.assertSame(Assert.expectThrows(IOException.class,writer::close),primary);
        Assert.assertEquals(calls,new int[]{1,1});
        Assert.assertEquals(primary.getSuppressed().length,sameFailure?0:1);
        if(!sameFailure)Assert.assertSame(primary.getSuppressed()[0],secondary);
        writer.close();Assert.assertEquals(calls,new int[]{1,1});
    }
    @Test(groups = { "UnitTest", "fast" })
    public void writesOneJsonObjectPerLineWithStableNestedShapes() throws Exception {
        final Path file = Files.createTempFile("forge-sim-trace-", ".jsonl");
        try {
            final Map<String, Object> player = new LinkedHashMap<>();
            player.put("id", 1);
            player.put("name", "AI \"One\"");

            final Map<String, Object> record = new LinkedHashMap<>();
            record.put("type", "TEST");
            record.put("game", 1);
            record.put("eventIndex", 2);
            record.put("player", player);
            record.put("values", List.of("A", "B"));
            record.put("optional", null);

            try (SimulationTraceWriter writer = SimulationTraceWriter.open(file.toString())) {
                writer.write(record);
            }

            Assert.assertEquals(Files.readString(file),
                    "{\"type\":\"TEST\",\"game\":1,\"eventIndex\":2,"
                    + "\"player\":{\"id\":1,\"name\":\"AI \\\"One\\\"\"},"
                    + "\"values\":[\"A\",\"B\"],\"optional\":null}"
                    + System.lineSeparator());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test(groups = { "UnitTest", "fast" })
    public void openingTraceOverwritesExistingFile() throws Exception {
        final Path file = Files.createTempFile("forge-sim-trace-", ".jsonl");
        try {
            Files.writeString(file, "old content");
            try (SimulationTraceWriter writer = SimulationTraceWriter.open(file.toString())) {
                writer.write(Map.of("type", "RUN_STARTED"));
            }

            Assert.assertEquals(Files.readString(file),
                    "{\"type\":\"RUN_STARTED\"}" + System.lineSeparator());
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
