import java.nio.file.Path;
import java.time.Instant;
import jdk.jfr.consumer.RecordingFile;

/** Export only offsets, not machine paths, class names, decks or game objects. */
public class ReadBoundaries {
    private static long nanos(Instant instant) {
        return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
    }

    public static void main(String[] args) throws Exception {
        for (int block : new int[]{1, 2, 5, 6}) {
            try (RecordingFile file = new RecordingFile(Path.of(args[0], block + ".jfr"))) {
                while (file.hasMoreEvents()) {
                    var event = file.readEvent();
                    var start = nanos(event.getStartTime());
                    switch (event.getEventType().getName()) {
                        case "forge.AdvanceBoundary" -> System.out.printf("MARK %d %d %d %s %d %d%n",
                                block, start, nanos(event.getEndTime()), event.getBoolean("before") ? "open" : "close",
                                event.getLong("offset"), event.getThread().getJavaThreadId());
                        case "jdk.DataLoss" -> System.out.println("LOSS " + block + " " + event.getLong("amount"));
                        case "jdk.ExecutionSample" -> {
                            var trace = event.getStackTrace();
                            System.out.printf("STACK %d %d %d %d%n", block, start,
                                    event.getThread("sampledThread").getJavaThreadId(),
                                    trace == null || trace.isTruncated() ? 1 : 0);
                        }
                    }
                }
            }
        }
    }
}
