package forge.ai;

import com.google.gson.GsonBuilder;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Separate constructor/graph checkpoint; a size-only agent installs no phase transformer. */
public final class HashFourCounterCostProbe {
    private static volatile Object consumed;
    private static AiInputAdmission create(String mode,AiInputCaptureConfig config) {
        return mode.equals("BASE")?new AiInputAdmission():new AiInputAdmission(config,1);
    }
    public static void main(String[] args) throws Exception {
        String mode=args[0];if(!List.of("BASE","PREFIX","HASH4").contains(mode))throw new IllegalArgumentException("mode");
        var config=mode.equals("HASH4")?AiInputCaptureConfig.hashFour(7):AiInputCaptureConfig.prefix();
        var threads=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        if(!threads.isThreadAllocatedMemorySupported()||!threads.isCurrentThreadCpuTimeSupported())throw new IllegalStateException("Counters unsupported");
        threads.setThreadAllocatedMemoryEnabled(true);threads.setThreadCpuTimeEnabled(true);
        InputContextPhaseAgent.instrumentation=InputContextSizeAgent.instrumentation;
        var first=create(mode,config);var second=create(mode,config);
        Map<String,Object> result=new LinkedHashMap<>();result.put("scope","ISOLATED_HASH4_COUNTER_CONSTRUCTION_AND_REACHABILITY");result.put("mode",mode);result.put("trainingReady",false);
        result.put("counterShallowBytes",InputContextSizeAgent.instrumentation.getObjectSize(first));
        result.put("counterReachableBytesIncludingShared",InputContextPhaseMetrics.reachable(first));
        result.put("twoCounterUnionBytesIncludingShared",InputContextPhaseMetrics.reachable(first,second));
        List<Map<String,Object>> rounds=new ArrayList<>();
        for(int round=-1;round<4;round++) {
            for(int i=0;i<10000;i++)consumed=create(mode,config);
            long cpu=threads.getCurrentThreadCpuTime(),allocated=threads.getThreadAllocatedBytes(Thread.currentThread().threadId());
            for(int i=0;i<20000;i++)consumed=create(mode,config);
            long bytes=threads.getThreadAllocatedBytes(Thread.currentThread().threadId())-allocated,elapsed=threads.getCurrentThreadCpuTime()-cpu;
            rounds.add(Map.of("round",round,"warmup",10000,"iterations",20000,"cpuNanos",elapsed,"allocatedBytes",bytes));
        }
        result.put("rounds",rounds);Files.writeString(Path.of(args[1]),new GsonBuilder().serializeNulls().create().toJson(result)+"\n");
    }
}
