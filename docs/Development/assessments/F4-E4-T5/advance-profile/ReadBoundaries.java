import java.nio.file.Path;
import java.time.Instant;
import jdk.jfr.consumer.RecordingFile;

/** Export clock observations and optionally named Forge methods without paths or object values. */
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
                            if (Boolean.getBoolean("study.frames")) {
                                var row = new StringBuilder("FRAME ").append(block).append(' ').append(start)
                                        .append(' ').append(event.getThread("sampledThread").getJavaThreadId());
                                if (trace != null && !trace.isTruncated()) {
                                    for (var frame : trace.getFrames()) {
                                        var method = frame.getMethod();
                                        String owner = method.getType().getName();
                                        if (owner.startsWith("forge.") && !owner.contains("/") && !owner.contains(".0x")) {
                                            row.append(' ').append(owner).append('.').append(method.getName());
                                        }
                                    }
                                }
                                System.out.println(row);
                            }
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
