package forge.ai;

/** Classification only. A worker copies one boolean, never a Game, request, parent or observation owner. */
final class AiPlanningSuppression {
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();

    private AiPlanningSuppression() { }

    static boolean active() {
        final Boolean value = ACTIVE.get();
        if (value == null) { ACTIVE.remove(); return false; }
        return value;
    }

    /** Nested unmarked work cannot lift an enclosing planning restriction. */
    static boolean enter(final boolean suppress) {
        final boolean previous = active();
        if (suppress) { ACTIVE.set(true); }
        return previous;
    }

    static void restore(final boolean previous) {
        if (previous) { ACTIVE.set(true); } else { ACTIVE.remove(); }
    }
}
