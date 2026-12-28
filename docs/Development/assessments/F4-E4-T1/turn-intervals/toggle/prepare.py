"""Generate fixed-only TestNG sources. Both modes keep the original turn and wait probes."""
from pathlib import Path
import subprocess
import sys

if len(sys.argv) < 3 or sys.argv[3:] not in ([], ["--cpu"], ["--blocks"]) or sys.argv[2] not in ("toggle", "waits"):
    raise SystemExit("usage: prepare.py DEST toggle|waits [--cpu|--blocks]")
dest = Path(sys.argv[1])
base = Path(__file__).resolve().parents[1]
toggle = sys.argv[2] == "toggle"
parent = "enumeration" if toggle else "waits"
subprocess.run([sys.executable, "-B", base / parent / "prepare.py", dest], check=True)


def generate(path, changes):
    text = path.read_text()
    for before, after in changes:
        if text.count(before) != 1:
            raise ValueError(f"Review {path}: {before}")
        text = text.replace(before, after)
    (dest / path.name).write_text(text)


if toggle:
    constructor = "TurnCapture(Game game, CommanderBenchmarkProgress progress, Map<Long, Integer> seats, int capacity"
    write = '        enumeration.write(path.resolveSibling("enumeration.txt"), digest(path.resolveSibling("waits.txt")));'
    generate(dest / "TurnCapture.java", [
        ("private final EnumerationCapture enumeration = new EnumerationCapture();",
         "private final EnumerationCapture enumeration;"),
        (constructor + ") {", constructor + """) {
        this(game, progress, seats, capacity, true);
    }

    """ + constructor + """, boolean lists) {
        enumeration = lists ? new EnumerationCapture() : null;"""),
        ("return c.enumeration.select(", "return c.enumeration == null ? null : c.enumeration.select("),
        ("c.enumeration.open(c.number, c.sequence, seat);",
         "if (c.enumeration != null) { c.enumeration.open(c.number, c.sequence, seat); }"),
        ("c.enumeration.close();", "if (c.enumeration != null) { c.enumeration.close(); }"),
        (write, "        if (enumeration != null) {\n    " + write + "\n        }"),
    ])

# The separate wait build performs the same pair schedule without enumeration hooks.
generate(base / "capture/TurnFixture.java", [
    ("        if (OPERATIONS) {\n            Assert.assertFalse", """        Assert.assertFalse(STOCK || OPERATIONS);
        if (OPERATIONS) {
            Assert.assertFalse"""),
    ('                run(0, !STOCK, ROOT.resolve(SEARCH ? "mixed" : "single"));', '''                run(0, true, ROOT.resolve("first"));
                run(0, false, ROOT.resolve("off"));
                run(0, true, ROOT.resolve("last"));
                for (String dir : java.util.List.of("off", "last")) {
                    Assert.assertEquals(Files.mismatch(ROOT.resolve("first/outcome.txt"),
                            ROOT.resolve(dir + "/outcome.txt")), -1L);
                }'''),
    ("boolean enabled, Path folder) throws Exception {", """boolean recordLists, Path folder) throws Exception {
        final boolean enabled = true;"""),
    ("new TurnCapture(game, progress, seats, 8192);",
     "new TurnCapture(game, progress, seats, 8192" + (", recordLists" if toggle else "") + ");"),
    ('            events.add("NEXT " + MyRandom.getRandom().nextLong());\n            Files.write(folder.resolve("outcome.txt"), events);',
     '''            Assert.assertTrue(Files.size(folder.resolve("waits.txt")) > 0);
            Assert.assertEquals(Files.exists(folder.resolve("enumeration.txt")), ''' +
     ("recordLists" if toggle else "false") + ''');
            events.add("NEXT " + MyRandom.getRandom().nextLong());
            Files.write(folder.resolve("outcome.txt"), events);'''),
])

if sys.argv[3:] == ["--cpu"]:
    # Sample the same original game thread at existing edges. Do not
    # include JVM-wide compiler time in the controller's CPU budget.
    generate(dest / "TurnCapture.java", [
        ("    private final Edge[] edges;", """    private final Edge[] edges;
    private final long[] threadCpu;
    private static final java.lang.management.ThreadMXBean CPU =
            java.lang.management.ManagementFactory.getThreadMXBean();

    void writeCpu(Path folder, long start, long end, long compileStart, long compileEnd) throws IOException {
        if (!finished || invalid || ACTIVE.get() != this) { throw new IllegalStateException(); }
        try (var out = Files.newBufferedWriter(folder.resolve("cpu.txt"), StandardOpenOption.CREATE_NEW)) {
            out.write("CPU " + digest(folder.resolve("edges.txt")) + " " + digest(folder.resolve("cost.txt"))
                    + " " + start + " " + end + " " + compileStart + " " + compileEnd + "\\n");
            for (int i = 0; i < size; i++) {
                out.write(edges[i].turn + " " + edges[i].sequence + " " + threadCpu[i] + "\\n");
            }
        }
    }"""),
        ("edges = new Edge[capacity];", "edges = new Edge[capacity];\n        threadCpu = new long[capacity];"),
        ("        edges[size++] =", """        if (Thread.currentThread().getId() != thread) { invalid = true; return; }
        threadCpu[size] = CPU.getCurrentThreadCpuTime();
        edges[size++] ="""),
    ])
    generate(dest / "TurnFixture.java", [
        ("            long wall = System.nanoTime();", """            var compiler = ManagementFactory.getCompilationMXBean();
            Assert.assertTrue(compiler != null && compiler.isCompilationTimeMonitoringSupported());
            long compileStart = compiler.getTotalCompilationTime();
            long wall = System.nanoTime();"""),
        ("            long cpu = CPU.getCurrentThreadCpuTime();", "            long cpuStart = CPU.getCurrentThreadCpuTime();"),
        ("            cpu = CPU.getCurrentThreadCpuTime() - cpu;", """            long cpuEnd = CPU.getCurrentThreadCpuTime();
            long cpu = cpuEnd - cpuStart;"""),
        ("            wall = System.nanoTime() - wall;", """            wall = System.nanoTime() - wall;
            long compileEnd = compiler.getTotalCompilationTime();"""),
        ("            Assert.assertEquals(ai.getLandsInPlay().size(), 4);", """            capture.writeCpu(folder, cpuStart, cpuEnd, compileStart, compileEnd);
            Assert.assertEquals(ai.getLandsInPlay().size(), 4);"""),
    ])

if sys.argv[3:] == ["--blocks"]:
    generate(dest / "TurnFixture.java", [
        ("for (int seed = -3; seed < 12; seed++) {", """for (int position = 0; position < 48; position++) {
                    int block = position / 12;
                    int seed = position % 12;"""),
        ('ROOT.resolve(seed + "_" + order)', 'ROOT.resolve(block + "_" + seed + "_" + order)'),
    ])
