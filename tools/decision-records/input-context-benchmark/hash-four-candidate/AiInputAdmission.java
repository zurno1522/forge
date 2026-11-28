package forge.ai;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Isolated production-shaped candidate, with no funding monitor or retained ticket history. */
final class AiInputAdmission {
    static final Map<String, Object> BYPASSED = receipt("BYPASSED", null, null);
    static final Map<String, Object> UNKNOWN = receipt("UNESTABLISHED", null, null);
    private final AtomicLong ordinal = new AtomicLong();
    private final AiInputCaptureConfig config;
    private final long playerKey;
    private final Map<String, Object> overflow;

    AiInputAdmission() { this(AiInputCaptureConfig.prefix(), 0); }
    AiInputAdmission(AiInputCaptureConfig config, long playerId) {
        this.config = java.util.Objects.requireNonNull(config);
        playerKey = config.observationSeed == null ? 0 : mix(config.observationSeed + playerId);
        overflow = receipt("COUNTER_OVERFLOW", config, null);
    }
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
    Map<String, Object> next() {
        long previous = ordinal.get();
        while (previous < Long.MAX_VALUE) {
            if (ordinal.compareAndSet(previous, previous + 1)) {
                final long ticket = previous + 1;
                final boolean selected = config.observationSeed == null || (mix(ticket ^ playerKey) & 3) == 0;
                return receipt(selected ? "ADMITTED" : "SAMPLED_OUT", config, ticket);
            }
            previous = ordinal.get();
        }
        return overflow;
    }
    private static Map<String, Object> receipt(String status, AiInputCaptureConfig config, Long ordinal) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("schemaVersion", 1);
        result.put("policy", config == null ? null : config.observationSeed == null ? "FIXED_SHARE_PREFIX_V1" : "HASH_THINNED_V1");
        result.put("denominator", config == null ? null : config.observationSeed == null ? 1 : 4);
        result.put("observationSeed", config == null ? null : config.observationSeed);
        result.put("ordinal", ordinal); result.put("status", status);
        return Collections.unmodifiableMap(result);
    }
}
