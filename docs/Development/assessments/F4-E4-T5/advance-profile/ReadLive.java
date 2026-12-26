import java.nio.file.Path;
import java.time.Instant;
import jdk.jfr.consumer.RecordingFile;

/** Export a local working file from one marked game. */
public class ReadLive {
    private static long ns(Instant t) {
        return t.getEpochSecond() * 1_000_000_000L + t.getNano();
    }

    public static void main(String[] args) throws Exception {
        long rows = 0;
        try (var recording = new RecordingFile(Path.of(args[0]))) {
            while (recording.hasMoreEvents()) {
                var event = recording.readEvent();
                String type = event.getEventType().getName();
                String value;
                switch (type) {
                    case "forge.Clock" -> value = event.getInt("turn") + " " + event.getLong("elapsed");
                    case "forge.AdvanceBoundary" -> value = (event.getBoolean("before") ? "open " : "close ")
                            + event.getLong("offset");
                    case "forge.EvaluationWait" -> value = event.getLong("worker") + " "
                            + event.getBoolean("copied") + " " + event.getBoolean("returned");
                    case "jdk.ThreadStart" -> {
                        var parent = event.getThread("parentThread");
                        value = Long.toString(parent == null ? -1 : parent.getJavaThreadId());
                    }
                    case "jdk.ExecutionSample", "jdk.ThreadPark", "jdk.GCPhasePause" -> value = "";
                    case "jdk.DataLoss" -> throw new IllegalArgumentException("JFR data loss");
                    default -> { continue; }
                }
                var thread = switch (type) {
                    case "jdk.ThreadStart" -> event.getThread("thread");
                    case "jdk.ExecutionSample" -> event.getThread("sampledThread");
                    default -> event.getThread();
                };
                var row = new StringBuilder(type).append(' ').append(ns(event.getStartTime()))
                        .append(' ').append(ns(event.getEndTime())).append(' ')
                        .append(thread == null ? -1L : thread.getJavaThreadId()).append(' ').append(value);
                var stack = event.getStackTrace();
                if (stack == null || stack.isTruncated()) {
                    row.append(" INCOMPLETE");
                } else {
                    for (var frame : stack.getFrames()) {
                        var method = frame.getMethod();
                        String name = method.getType().getName();
                        if (name.startsWith("forge.") && !name.contains(".0x") && !name.contains("/")) {
                            row.append(' ').append(name).append('.').append(method.getName());
                        }
                    }
                }
                System.out.println(row);
                rows++;
            }
        }
        System.out.println("END " + rows);
    }
}
