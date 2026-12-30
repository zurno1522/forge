package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.spellability.SpellAbility;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Interval counts owned by the original game thread. No worker or card references survive a scan. */
final class BenchmarkCandidateScans {
    private final Map<String, Long> counts = new TreeMap<>();

    Map<String, Long> drain() {
        final var result = Map.copyOf(counts);
        counts.clear();
        return result;
    }

    private void count(String key) {
        counts.merge(key, 1L, Long::sum);
    }

    final class Scan implements AutoCloseable {
        private final int width, extraLimit;
        private String outcome = "error";

        Scan(int width, int extraLimit) {
            this.width = width;
            this.extraLimit = extraLimit;
            count("entries");
        }

        void empty() { outcome = "empty"; }

        void failed(AiPriorityWorkers.GetOutcome reason) {
            outcome = switch (reason) {
                case TIMED_OUT -> "timedOut";
                case INTERRUPTED -> "interrupted";
                default -> "error";
            };
        }

        void returned(List<SpellAbility> approved, int extras, int cap, int remaining, boolean expired) {
            if (expired) {
                outcome = "expired";
            } else if (approved.size() < cap) {
                outcome = "exhausted";
            } else if (remaining == 0) {
                outcome = "exactCap";
            } else {
                outcome = "earlyCap";
                counts.merge("unvisited", (long) remaining, Long::sum);
                // Only inspect the already-approved prefix. Never regenerate alternatives or ask the AI again.
                final boolean belowWidth;
                try {
                    belowWidth = FlatMonteCarloPicker.dedupePlays(approved).size() < width;
                } catch (RuntimeException failure) {
                    // A diagnostic key must not prevent the native decision from continuing.
                    count("unknownCapacity");
                    return;
                }
                if (belowWidth) { count("belowWidth"); }
                if (extras < extraLimit) { count("extrasSpace"); }
                if (belowWidth && extras < extraLimit) { count("both"); }
            }
        }

        @Override public void close() { count(outcome); }
    }
}
