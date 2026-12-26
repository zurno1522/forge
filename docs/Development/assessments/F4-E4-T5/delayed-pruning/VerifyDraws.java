import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

/** Independent check of the two constructed libraries only. Run margins.py first for trial identity. */
public final class VerifyDraws {
    private static final long SEED_STEP = 0x9E3779B97F4A7C15L;
    private static final long HIDDEN_INFO_SALT = 0x5DEECE66DL;

    private static int hitsInSix(int hits, long roundSeed) {
        Random random = new Random(roundSeed ^ HIDDEN_INFO_SALT);
        // HiddenInfoShuffler visits player zero's 32 Forests before the focal player.
        var library = new ArrayList<>(Collections.nCopies(32, 0));
        Collections.shuffle(library, random);
        Collections.fill(library.subList(0, hits), 1);
        Collections.shuffle(library, random);
        return Collections.frequency(library.subList(0, 6), 1);
    }

    public static void main(String[] args) throws Exception {
        int checked = 0;
        var lines = Files.readAllLines(Path.of(args[0]));
        for (String line : lines.subList(1, lines.size())) {
            String[] fields = line.split(",");
            int hits = Integer.parseInt(fields[0]);
            long base = new Random(Long.parseLong(fields[2])).nextLong();
            int rounds = Integer.parseInt(fields[3]);
            String[] baloth = fields[4].split(" ");
            String[] company = fields[5].split(" ");
            if (baloth.length != rounds || company.length != rounds) {
                throw new IllegalStateException("Incomplete scores for seed " + fields[2]);
            }
            for (int r = 0; r < rounds; r++) {
                int count = hitsInSix(hits, base + r * SEED_STEP);
                int expected = -6 + 226 * Math.min(2, count);
                if (Integer.parseInt(baloth[r]) != 125 || Integer.parseInt(company[r]) != expected) {
                    throw new IllegalStateException("Score mismatch for seed " + fields[2] + " at round " + r);
                }
                checked++;
            }
        }
        if (checked != 5600) { throw new IllegalStateException("Incomplete replay matrix"); }
        System.out.println("Verified " + checked + " score pairs including the repeated 20-round prefixes.");
    }
}
