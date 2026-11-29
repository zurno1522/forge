package forge.view;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exact lexical-number replay; parsing/setup/checksums stay outside synchronous writer timing. */
public final class TraceWriterReplayProbe {
    private static Object value(JsonElement e) {
        if(e.isJsonNull())return null;
        if(e.isJsonObject()){var m=new LinkedHashMap<String,Object>();for(var entry:e.getAsJsonObject().entrySet())m.put(entry.getKey(),value(entry.getValue()));return m;}
        if(e.isJsonArray()){var a=new ArrayList<Object>();for(var item:e.getAsJsonArray())a.add(value(item));return a;}
        var p=e.getAsJsonPrimitive();return p.isBoolean()?p.getAsBoolean():p.isNumber()?p.getAsNumber():p.getAsString();
    }
    private static String sha(byte[] data) throws Exception {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        final Path corpus=Path.of(args[0]),out=Path.of(args[1]);Files.createDirectories(out);
        final var threads=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        if(!threads.isThreadAllocatedMemorySupported()||!threads.isCurrentThreadCpuTimeSupported())throw new IllegalStateException("Counters unsupported");
        threads.setThreadAllocatedMemoryEnabled(true);threads.setThreadCpuTimeEnabled(true);
        final var manifest=JsonParser.parseString(Files.readString(corpus.resolve("manifest.json"))).getAsJsonObject();
        final List<Map<String,Object>> rows=new ArrayList<>();
        for(var item:manifest.getAsJsonArray("cases")) {
            var spec=item.getAsJsonObject();String name=spec.get("name").getAsString();byte[] raw=Files.readAllBytes(corpus.resolve(name+".jsonl"));
            List<Map<String,Object>> records=new ArrayList<>();for(String line:new String(raw,StandardCharsets.UTF_8).split("\n"))records.add((Map<String,Object>)value(JsonParser.parseString(line)));
            final Path file=out.resolve(name+".jsonl");final int passes=3;var digest=MessageDigest.getInstance("SHA-256");for(int i=0;i<passes;i++)digest.update(raw);String expected=HexFormat.of().formatHex(digest.digest());
            for(int round=-1;round<6;round++) {
                try(var warm=SimulationTraceWriter.open(file.toString())){for(int i=0;i<8;i++)for(var record:records)warm.write(record);}
                final var writer=SimulationTraceWriter.open(file.toString());long tid=Thread.currentThread().threadId();
                long bytes=threads.getThreadAllocatedBytes(tid),cpu=threads.getCurrentThreadCpuTime();
                try{for(int i=0;i<passes;i++)for(var record:records)writer.write(record);writer.flush();}
                finally{cpu=threads.getCurrentThreadCpuTime()-cpu;bytes=threads.getThreadAllocatedBytes(tid)-bytes;writer.close();}
                final byte[] encoded=Files.readAllBytes(file);
                if(encoded.length!=(long)raw.length*passes||!sha(encoded).equals(expected))throw new IllegalStateException("Replay bytes differ: "+name);
                rows.add(Map.of("case",name,"round",round,"recordsPerPass",records.size(),"passes",passes,"warmupPasses",8,"cpuNanos",cpu,"allocatedBytes",bytes,"fileBytes",encoded.length,"fileSha256",expected));
            }
        }
        Files.writeString(out.resolve("measurements.json"),new GsonBuilder().serializeNulls().create().toJson(Map.of("scope","EXACT_RECORD_REPLAY_REAL_UTF8_WRITER","trainingReady",false,"numericRepresentation","GSON_LEXICAL_NUMBER","rows",rows))+"\n");
    }
}
