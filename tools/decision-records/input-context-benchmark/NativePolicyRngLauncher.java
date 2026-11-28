package forge.view;

import com.google.gson.GsonBuilder;
import forge.util.MyRandom;
import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/** Development RNG receipt only: no policy hooks, attempt monitor or game subscriptions. */
public final class NativePolicyRngLauncher {
    public static void main(String[] args) {
        final Path output=Path.of(System.getProperty("forge.trace.rngSidecar"));
        Runtime.getRuntime().addShutdownHook(new Thread(()->{
            try {
                Map<String,Object> result=new LinkedHashMap<>();result.put("schemaVersion",1);result.put("scope","ENGINE_RNG_AT_JVM_SHUTDOWN");result.put("trainingReady",false);result.put("commandArguments",java.util.List.of(args));
                result.put("rngCalls",MyRandom.callCount());
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(ObjectOutputStream stream=new ObjectOutputStream(bytes)){stream.writeObject(MyRandom.getRandom());}
                result.put("rngCallsAfterSnapshot",MyRandom.callCount());result.put("rngStateSha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
                Files.writeString(output,new GsonBuilder().serializeNulls().create().toJson(result)+"\n");
            } catch(Throwable failure){System.err.println("Native RNG receipt failed");failure.printStackTrace(System.err);}
        },"native-rng-receipt"));
        Main.main(args);
    }
}
