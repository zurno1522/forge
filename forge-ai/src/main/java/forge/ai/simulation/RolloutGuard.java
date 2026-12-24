package forge.ai.simulation;

import java.util.function.ToLongFunction;

/** A single sample's cutoff. No nested picker can replace its caller's deadline. */
final class RolloutGuard {
    enum Site {
        BEFORE_REVALIDATE, AFTER_REVALIDATE, AFTER_TARGET, BEFORE_COPY, AFTER_COPY, AFTER_SHUFFLE,
        BEFORE_APPLY, AFTER_APPLY, BEFORE_RESOLVE, AFTER_RESOLVE, BEFORE_ADVANCE, AFTER_ADVANCE,
        PRIORITY, AFTER_CHOICE, AFTER_PLAY, BEFORE_SCORE, AFTER_SCORE, CLEANUP
    }

    static final class Expired extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Expired() {
            super("rollout too slow", null, false, false);
        }
    }

    private final long deadline;
    private final ToLongFunction<Site> clock;
    final SearchEvidence.Work work;
    private Site stop;
    private int choicesLeft;

    RolloutGuard(long deadline, ToLongFunction<Site> clock, SearchEvidence.Work work) {
        this(deadline, clock, work, Integer.MAX_VALUE);
    }

    RolloutGuard(long deadline, ToLongFunction<Site> clock, SearchEvidence.Work work, int choicesLeft) {
        this.choicesLeft = choicesLeft;
        this.deadline = deadline;
        this.clock = clock;
        this.work = work;
        if (work != null) { work.guarded = clock != null; }
    }

    // Per attempt, across every visit to playOut. A pass consumes a choice too.
    boolean takeChoice() {
        if (choicesLeft <= 0) { return false; }
        choicesLeft--;
        return true;
    }

    // Keep this existing measurement separate from checks outside priority selection.
    void priority(RolloutTiming stages, String loop) {
        final long now = System.nanoTime();
        if (stages != null) { stages.check(loop, now, deadline); }
        if (now > deadline) {
            stop(Site.PRIORITY);
            throw new Expired();
        }
    }

    void check(Site site) {
        if (clock != null && clock.applyAsLong(site) > deadline) {
            stop(site);
            throw new Expired();
        }
    }

    private void stop(Site site) {
        stop = site;
        if (work != null && clock != null) { work.stopSite = site; }
    }

    boolean priorityExpired() { return stop == Site.PRIORITY; }

    boolean finish(long end) {
        if (clock == null) { return false; }
        if (stop == null && end > deadline) { stop(Site.CLEANUP); }
        return stop != null;
    }
}
