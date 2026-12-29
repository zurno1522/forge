package forge.ai.simulation;

import forge.ai.PlayerControllerAi;
import forge.game.spellability.SpellAbility;

import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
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

    /** A copied worker wait expired. The resulting empty list cannot establish a pass. */
    static final class CopiedTimeout extends RuntimeException {
        private static final long serialVersionUID = 1L;

        CopiedTimeout() { super("copied worker timeout", null, false, false); }
    }

    private final boolean rejectCopiedTimeouts;
    private final long deadline;
    private final ToLongFunction<Site> clock;
    final SearchEvidence.Work work;
    // Attempt-local, including when concurrent games or nested searches run on another thread.
    String problem = "NO_SCORE";
    private Site stop;
    private int choicesLeft;

    RolloutGuard(long deadline, ToLongFunction<Site> clock, SearchEvidence.Work work) {
        this(deadline, clock, work, Integer.MAX_VALUE);
    }

    RolloutGuard(long deadline, ToLongFunction<Site> clock, SearchEvidence.Work work, int choicesLeft) {
        this(deadline, clock, work, choicesLeft, false);
    }

    RolloutGuard(long deadline, ToLongFunction<Site> clock, SearchEvidence.Work work, int choicesLeft,
                 boolean rejectCopiedTimeouts) {
        this.rejectCopiedTimeouts = rejectCopiedTimeouts;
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

    List<SpellAbility> choose(PlayerControllerAi controller) {
        if (!rejectCopiedTimeouts && (work == null || (work.boundaries == null && work.copiedChoices == null))) { return controller.chooseSpellAbilityToPlay(); }
        return observeChoice(controller.getAi()::copiedWorkerTimeouts, controller::chooseSpellAbilityToPlay);
    }

    List<SpellAbility> observeChoice(LongSupplier timeouts, Supplier<List<SpellAbility>> choose) {
        final long before = timeouts.getAsLong();
        final boolean measured = work != null && work.copiedChoices != null;
        final long start = measured ? System.nanoTime() : 0;
        final List<SpellAbility> result;
        final long waits;
        try {
            result = choose.get();
        } finally {
            waits = timeouts.getAsLong() - before;
            if (measured) {
                work.copiedChoices.add(java.util.Map.of("elapsedNanos", System.nanoTime() - start,
                        "workerTimeouts", waits));
            } else if (work != null && work.boundaries != null) {
                work.boundaries.workerTimeouts = waits;
            }
        }
        // Preserve a thrown failure, including an enclosing AI deadline. Never throw from finally.
        if (rejectCopiedTimeouts && waits > 0) { throw new CopiedTimeout(); }
        return result;
    }

    private void observe(Site site, long now) {
        if (work != null && work.boundaries != null) { work.boundaries.add(site, now); }
    }

    // Keep this existing measurement separate from checks outside priority selection.
    void priority(RolloutTiming stages, String loop) {
        final long now = System.nanoTime();
        if (stages != null) { stages.check(loop, now, deadline); }
        observe(Site.PRIORITY, now);
        if (now > deadline) {
            stop(Site.PRIORITY);
            throw new Expired();
        }
    }

    void check(Site site) {
        if (clock == null) { return; }
        final long now = clock.applyAsLong(site);
        observe(site, now);
        if (now > deadline) {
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
        if (stop == null) {
            observe(Site.CLEANUP, end);
            if (end > deadline) { stop(Site.CLEANUP); }
        }
        return stop != null;
    }
}
