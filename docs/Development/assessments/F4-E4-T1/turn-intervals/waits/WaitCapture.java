package forge.view;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;

/** Temporary fixed-position probe. Only scalar timing fields cross to the worker. */
public final class WaitCapture {
    private record Priority(int turn, int ordinal, int seat, ArrayList<Evaluation> evaluations) {}
    private final ArrayList<Priority> calls = new ArrayList<>();
    private Priority current;
    private int count;
    private boolean invalid;

    void open(int turn, int ordinal, int seat) {
        if (current != null || invalid) { invalid = true; return; }
        current = new Priority(turn, ordinal, seat, new ArrayList<>());
        calls.add(current);
    }

    Evaluation begin(long origin, int seat) {
        if (current == null || invalid) { return null; }
        if (current.seat != seat || count == 8192) { invalid = true; return null; }
        var evaluation = new Evaluation(origin);
        current.evaluations.add(evaluation);
        count++;
        return evaluation;
    }

    void close() {
        if (current == null) { invalid = true; }
        current = null;
    }

    public static final class Evaluation {
        private final long origin, begin;
        private long worker, launch, waitStart, waitEnd, cancelStart = -1, cancelEnd = -1;
        private long workerStart = -1, workerEnd = -1;
        private int workerOutcome;
        private String outcome;
        private boolean abandoned, joinInterrupted;

        private Evaluation(long origin) {
            this.origin = origin;
            begin = now();
        }

        private long now() { return System.nanoTime() - origin; }

        public void launch(long id) { worker = id; launch = now(); }
        public void waitStart() { waitStart = now(); }
        public void waitEnd(String value) { waitEnd = now(); outcome = value; }
        public void cancelStart() { cancelStart = now(); }
        public void cancelEnd(boolean alive, boolean interrupted) {
            cancelEnd = now();
            abandoned = alive;
            joinInterrupted = interrupted;
        }

        // Published by successful Future.get, exceptional completion or observed thread termination.
        public void workerStart() { workerStart = now(); }
        public void workerEnd(int value) { workerEnd = now(); workerOutcome = value; }

        private void check() {
            if (outcome == null || worker <= 0 || abandoned ||
                    (!"RETURNED".equals(outcome) && (cancelStart < 0 || cancelEnd < 0)) ||
                    (workerEnd < 0 && (workerStart >= 0 || "RETURNED".equals(outcome) || "ERROR".equals(outcome)))) {
                throw new IllegalStateException("incomplete worker evidence");
            }
        }

        private String line() {
            return "E " + worker + " " + begin + " " + launch + " " + waitStart + " " + waitEnd + " "
                    + outcome + " " + cancelStart + " " + cancelEnd + " " + joinInterrupted + " "
                    + workerStart + " " + workerEnd + " " + workerOutcome;
        }
    }

    void write(Path path, String edgeDigest) throws IOException {
        if (current != null || invalid) { throw new IllegalStateException("incomplete priority evidence"); }
        for (var p : calls) { p.evaluations.forEach(Evaluation::check); }
        try (var out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
            out.write("WAITS " + edgeDigest + " " + calls.size() + " " + count + "\n");
            for (var p : calls) {
                out.write("P " + p.turn + " " + p.ordinal + " " + p.seat + " " + p.evaluations.size() + "\n");
                for (var e : p.evaluations) { out.write(e.line() + "\n"); }
            }
        }
    }
}
