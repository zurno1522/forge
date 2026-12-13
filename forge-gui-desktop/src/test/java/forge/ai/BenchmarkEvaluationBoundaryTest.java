package forge.ai;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Exercises the real native evaluation worker in a disposable JVM which may halt. */
public class BenchmarkEvaluationBoundaryTest {
    public static void main(String[] args) throws Throwable {
        BenchmarkEvaluationBoundary.enableForDedicatedProcess();
        final var fixture = new AiEvaluationWorkerLifecycleTest();
        fixture.initializeModel();
        fixture.nativeWorkerPreservesPriorApprovalWhenALaterEvaluationExpires(false);
        fixture.nativeWorkerPreservesPriorApprovalWhenALaterEvaluationExpires(true);
        fixture.exerciseTimedNativeEvaluation(false);
        Files.writeString(Path.of(args[0]), "completed and cooperative cases returned");
        fixture.exerciseTimedNativeEvaluation(true);
        System.exit(0); // A surviving worker must prevent the game caller from reaching this point.
    }

    @Test(groups = {"UnitTest"})
    public void survivorTerminatesDedicatedJvmAfterCompletedAndCooperativeControlsReturn() throws Exception {
        final Path dir = Files.createTempDirectory("forge-strict-worker");
        final Path marker = dir.resolve("returned");
        final Path log = dir.resolve("child.log");
        final List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-Xmx768m");
        command.add("-Duser.home=" + System.getProperty("user.home"));
        for (String argument : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (argument.startsWith("--add-opens=")) {
                command.add(argument);
            }
        }
        command.addAll(List.of("-cp", System.getProperty("surefire.test.class.path",
                System.getProperty("java.class.path")), getClass().getName(), marker.toString()));
        final Process child = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            Assert.assertTrue(child.waitFor(120, TimeUnit.SECONDS), "native boundary child hung");
            Assert.assertEquals(child.exitValue(), BenchmarkEvaluationBoundary.ABANDONED_EXIT, Files.readString(log));
            Assert.assertTrue(Files.isRegularFile(marker), "child aborted before the cooperative controls completed");
        } finally {
            child.destroyForcibly().waitFor();
            Files.deleteIfExists(log);
            Files.deleteIfExists(marker);
            Files.delete(dir);
        }
    }
}
