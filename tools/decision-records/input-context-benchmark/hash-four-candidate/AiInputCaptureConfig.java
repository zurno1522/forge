package forge.ai;

/** Isolated cost candidate: immutable per-controller setup, never read from process properties. */
public final class AiInputCaptureConfig {
    private static final AiInputCaptureConfig PREFIX = new AiInputCaptureConfig(null);
    final Long observationSeed;
    private AiInputCaptureConfig(Long seed) { observationSeed = seed; }
    public static AiInputCaptureConfig prefix() { return PREFIX; }
    public static AiInputCaptureConfig hashFour(long seed) {
        if (seed < 0) { throw new IllegalArgumentException("Observation seed must be nonnegative"); }
        return new AiInputCaptureConfig(seed);
    }
    @Override public boolean equals(Object other) {
        return other instanceof AiInputCaptureConfig c && java.util.Objects.equals(observationSeed, c.observationSeed);
    }
    @Override public int hashCode() { return java.util.Objects.hashCode(observationSeed); }
}
