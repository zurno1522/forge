package forge.game;

/** Read-only one-way observation permission. Its retained graph contains no engine object or owner. */
public final class ObservationPermission {
    private static final ObservationPermission CLOSED = new ObservationPermission(false);
    private volatile boolean open;

    private ObservationPermission(final boolean open) { this.open = open; }
    public boolean isOpen() { return open; }
    public static ObservationPermission closed() { return CLOSED; }

    /** Kept by the engine authority holder; consumers receive only permission(), never this owner. */
    public static final class Owner {
        private final ObservationPermission permission = new ObservationPermission(true);
        public ObservationPermission permission() { return permission; }
        public void close() { permission.open = false; }
    }
}
