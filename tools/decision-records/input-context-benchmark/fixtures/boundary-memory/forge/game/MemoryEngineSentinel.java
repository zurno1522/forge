package forge.game;
/** A named engine-fence fixture; allocating an actual game is unnecessary here. */
public final class MemoryEngineSentinel {
    public final byte[] large = new byte[4096];
    @Override public String toString() { throw new AssertionError("Target must never be stringified"); }
}
