# Offline phase advance measurement

ST5d.2c.7a checks timing and attribution in a single-threaded TestNG
fixture. See [the results and limitations](../../../learning/Adaptive-Search-Budgeting.md#st5d2c7a--offline-advance-marker-qualification).
Recheck the retained observations from this directory with Python 3.

```bash
python3 -B check.py
python3 -B -m unittest discover
```

For a fresh run, start at the Forge root with JDK 21 and set
`CP` to the absolute desktop test classpath including TestNG and
`FlatMcTestBase`. The probe was built against Forge at `f8612816d93`.
Use a fresh directory per run. The modified classes belong only on
this disposable classpath. Keep all raw JFR files and logs local.

```bash
set -eu
STUDY="$PWD/docs/Development/assessments/F4-E4-T5/advance-profile"
TMP=$(mktemp -d)
mkdir "$TMP/classes" "$TMP/home"
python3 -B "$STUDY/prepare.py" "$TMP/src"
cd forge-gui-desktop
javac --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$STUDY/AdvanceProbe.java"
timeout 480 java -XX:FlightRecorderOptions=stackdepth=128 \
    -Duser.home="$TMP/home" -Dstudy.dir="$TMP" -Djava.awt.headless=true -Xmx1g \
    -cp "$TMP/classes:$CP" org.testng.TestNG -d "$TMP/out" \
    -testclass forge.ai.simulation.AdvanceProbe > "$TMP/run.log" 2>&1
grep 'Total tests run: 1, Passes: 1, Failures: 0, Skips: 0' "$TMP/run.log"
grep '^SAMPLE [0-7] ' "$TMP/run.log" > "$TMP/samples.txt"
java "$STUDY/ReadBoundaries.java" "$TMP" > "$TMP/events.txt"
python3 -B "$STUDY/check.py" "$TMP"
```

* Two negative warmup blocks are excluded. Each measured block has
  three seeds (7150–7152), MAIN then RESPOND, with marker order
  alternating by block and seed. Recording uses the JFR profile
  configuration in blocks 1, 2, 5 and 6.
* Each SAMPLE holds block, seed index, mode, markers enabled, candidate,
  raw score, pick, thread, ordered sites, loops, choices, passes,
  submissions, attempt-relative advance start and end, total picker
  charge and first rollout time. All timings are nanoseconds.
* MARK holds block, JFR start and end in epoch nanoseconds around
  one existing clock read, direction, attempt offset and thread.
  STACK holds block, sample time, thread and missing/truncated flag.
  LOSS invalidates a block. A sample at an uncertain edge is excluded.
* Compare paired picker charges for markers within a block and JFR
  across adjacent blocks with markers off, holding mode and seed fixed.
  A nominal threshold crossing describes elapsed time only. Each
  run uses a 5 s soft and 10 s hard allowance for fixed work.

## Reversed recording order

ST5d.2c.7a.1 runs in a fresh JVM. Add `-Dstudy.mirror=true` to
the Java TestNG command above and use `check.py --mirror "$TMP"`
to analyze its output. Eight warmup blocks precede measured blocks
1, 0, 3, 2, 5, 4, 7, 6. The checker verifies work against the
original observations as well as within the repeat. The combined
comparison pairs JFR with markers against the adjacent block with
both disabled. Recheck the retained repeat with
`python3 -B check.py --mirror mirror`.
