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

## Caller attribution

The [attribution check](attribute.py) uses Python 3.10 or later.
Run `python3 -B attribute.py` and `python3 -B attribute.py --mirror mirror`
here to reproduce ST5d.2c.7b.1. For fresh data, reuse the corresponding
recordings and previously verified event and sample files. Add
`--mirror` to the Python commands when processing the repeat.

```bash
java -Dstudy.frames=true "$STUDY/ReadBoundaries.java" "$TMP" > "$TMP/full.txt"
grep -v '^FRAME ' "$TMP/full.txt" | cmp - "$TMP/events.txt"
python3 -B "$STUDY/attribute.py" --extract "$TMP" < "$TMP/full.txt" > "$TMP/frames.txt"
python3 -B "$STUDY/attribute.py" "$TMP"
```

Each retained FRAME contains block, JFR sample time, Java thread ID
and named Forge methods from leaf to root. Generated hidden class
addresses are excluded. Preserve only complete, unambiguous samples
strictly inside matching advance brackets. Require the phase advance
and the expected rollout caller in the stack. Select the first
recognized operation under that advance. The rule counts trigger
handler work including trigger maintenance. A prediction of possible
combat damage during attacker selection remains in attacker selection.
Keep unsampled advances separate from sampled residual work.

## Match progress to marker identities

From the Forge root run
`python3 -B docs/Development/assessments/F4-E4-T5/advance-profile/audit_progress.py`
with the six original plan.json paths as arguments. Their parent
directories must contain the original runs directories. This local
audit requires the reviewed parent receipts and raw progress. It
uses the benchmark reader to validate both before checking the
retained hashes and uniqueness of advance boundaries. Columns give
policy, slot, calls, attempts, complete advances and copied choice
worker timeouts. See [the audit](../../../learning/Adaptive-Search-Budgeting.md#st5d2c7b2a--progress-and-turn-linkage).

For a marked game pass validated calls to `linkage.anchors` and
the resulting lookup to `linkage.link` with independently verified
turn windows and the original markers for that game. Preserve call
order per seat. The reader assigns activity to the turn that just
ended. A turn owner's seat may differ from the picker's seat.
Rejected linkage leaves attribution unknown for that recording.

## One live diagnostic pair

Use the existing V11 `operations` candidate settings from
[operation timing](../operation-timing.json) for both
sides, including the original schedule, limits, JDK 21, 1 GiB heap
and verified deck inputs. The reference uses the unchanged V11
build. Prepare only the instrumented build as follows from the Forge
root. Set `CP` to its original absolute classpath and `AI` and
`DESKTOP` to its original AI and desktop jar paths.

```bash
set -eu
STUDY="$PWD/docs/Development/assessments/F4-E4-T5/advance-profile"
TMP=$(mktemp -d)
python3 -B "$STUDY/prepare_live.py" "$TMP/src"
cp "$AI" "$TMP/forge-ai.jar"
cp "$DESKTOP" "$TMP/forge-gui-desktop.jar"
javac --release 17 -proc:none -cp "$CP" -d "$TMP/classes" "$TMP/src/"*.java
jar uf "$TMP/forge-ai.jar" -C "$TMP/classes" forge/ai
jar uf "$TMP/forge-gui-desktop.jar" -C "$TMP/classes" forge/view
```

For the marked side only, substitute those jars and add
`-XX:FlightRecorderOptions=stackdepth=128` and
`-XX:StartFlightRecording=name=Commander,settings=profile,dumponexit=true,filename=$RUN/run.jfr`
to the Java command with an absolute path. Use a fresh home and
`RUN` directory on each side. Update classpath hashes and the plan's
execution config digest, verify all runtime inputs and unchanged
schedule slots, then run the assigned slot once per side through
`run_slot.py`. Preserve plans, configs and receipts locally.

```bash
# On the marked side after the process exits
java "$STUDY/ReadLive.java" "$RUN/run.jfr" > "$RUN/events.txt"
# On each side with its own RUN containing plan.json, config.json and runs/
python3 -B "$STUDY/live.py" "$RUN"
```

The reader requires complete parent-verified progress. All durations
are nanoseconds. The interval identity lists turn, picker seat, call,
round, candidate and advance ordinal. Only the named caller's
execution samples feed the exclusive categories. Wait events on that
caller require a matching JFR thread start under the relevant method,
parent ID and time window. A single evaluation also requires its
worker ID. The attack executor is created anew per invocation. Only
worker samples inside the wait and after launch count. A normal
return from invokeAll can include canceled tasks. Parks include only
those captured by JFR. GC pauses, parks and waits may overlap and
must never be added to caller sample counts or elapsed time.

## Nested work

The live reader adds a `branches` breakdown when `detail` contains
defender selection or static checks. Sum these counts within their
parent categories only. The two board prediction branches require
a direct remaining-life forecast from the rating. `boardOnly` covers
other rating work. `boardLookup` is a sample in a lookup with no
visible computation frame and cannot prove a cache hit. The static
branches follow the first operation under the state check, with
direct filtering under affected-card selection kept separate.
See [defender attribution](../../../learning/Adaptive-Search-Budgeting.md#st5d2c9--defender-selection-inside-advances)
and [static attribution](../../../learning/Adaptive-Search-Budgeting.md#st5d2c10--static-recalculation-during-state-checks).
