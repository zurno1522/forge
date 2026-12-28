package forge.view;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Disposable original-thread observations. Never retain a card or an ability. */
public final class EnumerationCapture {
    private record Priority(int turn, int ordinal, int seat, List<Selection> selections) {}
    private final List<Priority> calls = new ArrayList<>();
    private Priority current;
    private int count;
    private boolean invalid;

    void open(int turn, int ordinal, int seat) {
        if (current != null) { invalid = true; return; }
        current = new Priority(turn, ordinal, seat, new ArrayList<>());
        calls.add(current);
    }

    void close() {
        if (current == null) { invalid = true; }
        current = null;
    }

    Selection select(long origin, int seat) {
        if (current == null || invalid) { return null; }
        if (current.seat != seat || count == 8192) { invalid = true; return null; }
        var selection = new Selection(origin);
        current.selections.add(selection);
        count++;
        return selection;
    }

    private static final class Span {
        final String site;
        final int cards;
        final long start;
        long end;
        int abilities = -1;

        Span(String site, int cards, long origin) {
            this.site = site;
            this.cards = cards;
            start = System.nanoTime() - origin;
        }
    }

    public static final class Selection {
        private final long origin;
        private final List<Span> spans = new ArrayList<>(2);
        private boolean passed;

        private Selection(long origin) { this.origin = origin; }

        public void begin(String site, int cards) {
            spans.add(new Span(site, cards, origin));
        }

        public void finish(List<?> abilities) {
            long end = System.nanoTime() - origin;
            var span = spans.get(spans.size() - 1);
            span.end = end;
            span.abilities = abilities.size();
        }

        public void ownStackPass() { passed = true; }
    }

    void write(Path path, String waitDigest) throws IOException {
        if (invalid || current != null) { throw new IllegalStateException("invalid priority capture"); }
        for (var call : calls) {
            for (var selection : call.selections) {
                for (var span : selection.spans) {
                    if (span.abilities < 0) { throw new IllegalStateException("unfinished enumeration"); }
                }
            }
        }
        try (var out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
            out.write("ENUM " + waitDigest + " " + calls.size() + " " + count + "\n");
            for (var p : calls) {
                out.write("P " + p.turn + " " + p.ordinal + " " + p.seat + " " + p.selections.size() + "\n");
                for (var s : p.selections) {
                    out.write("S " + s.spans.size() + " " + s.passed + "\n");
                    for (var e : s.spans) {
                        out.write(e.site + " " + e.start + " " + e.end + " " + e.cards + " " + e.abilities + "\n");
                    }
                }
            }
        }
    }
}
