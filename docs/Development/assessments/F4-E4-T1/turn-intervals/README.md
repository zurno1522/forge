# Turns outside Monte Carlo search

The [ST73 review](../../../learning/Commander-Runner-Qualification.md#st73a--existing-evidence-for-turns-outside-search)
keeps the unprofiled workload90 case separate from the marked
20/2 and 2/3 games. With the original plan and run directories,
Python 3 and JDK 21, run from this folder.

```bash
python3 -B outside.py "$WORKLOAD90" | diff - workload90.json
python3 -B turn_profile.py "$PROFILE_A" "$PROFILE_B" | diff - marked.json
python3 -B -m unittest discover
```

Each profile directory needs run.jfr. The reader verifies the
archived recording and progress digests and exports temporary
events using ReadLive. Only the main thread's matched original
evaluation and attack waits are subtracted. Unmatched waits stay
in the residual. Thread samples outside a matched wait stay
unattributed to its worker. Priority and evaluation details
overlap except for the caller partition within replacement lookup.

## Land entry questions

ST73e uses a separate fixed fixture. Set CP to the absolute desktop
test classpath with TestNG and FlatMcTestBase. From the Forge root
run the following on JDK 21. Keep the generated class off ordinary
game and benchmark classpaths.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
python3 -B "$U/prepare_land.py" "$TMP"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/AiController.java" "$U/LandQuestions.java"
cd forge-gui-desktop
for vm in study stock; do
    paths="$TMP/classes:$CP"
    stock=false
    if [ "$vm" = stock ]; then paths="$CP:$TMP/classes"; stock=true; fi
    timeout 180 java -Xmx1g -Duser.home="$TMP/$vm-home" -Dstudy.stock="$stock" \
        -Djava.awt.headless=true -cp "$paths" org.testng.TestNG -d "$TMP/$vm-results" \
        -testclass forge.ai.LandQuestions,forge.ai.LandPlannerTest > "$TMP/$vm.log" 2>&1
    grep '^LAND ' "$TMP/$vm.log" > "$TMP/$vm.txt"
    cut -d' ' -f1-6 "$TMP/$vm.txt" > "$TMP/$vm.choices"
done
diff "$TMP/stock.choices" "$TMP/study.choices"
```

LAND gives hand land count, Forest in play, selected zero-based
index, tapped bit mask, next random long, planner questions,
fallback questions and distinct card identities. Hand order is
Hinterland Harbor, Forest, Island and a second Forest, taking the
first two to four. Both builds directly verify each tap answer
after reading the next long. Only the study observes the calls
inside land selection.

## One-choice reuse

ST73f repeats the above test in a fresh directory with
`--reuse` appended to prepare_land.py. Add `-Dstudy.reuse=true`
only to the study JVM to require exactly one computation per
card object. The flag enables assertions. The disposable generated
source changes behavior. Keep the original classpath first for
the stock JVM. Compare the LAND fields as above and additionally
compare the three ENTRY lines.

```bash
grep '^ENTRY ' "$TMP/stock.log" > "$TMP/stock.entry"
grep '^ENTRY ' "$TMP/study.log" > "$TMP/study.entry"
diff "$TMP/stock.entry" "$TMP/study.entry"
```

These independent positions go straight from controller selection
to a legal LandAbility resolution. No extra predicate calls occur
between selection and play. ENTRY gives scenario, selected index,
battlefield tap state and next long. Scenarios 0 and 1 use Harbor
without and with a Forest on the battlefield. Scenario 2 uses
Island, Mountain and Raging Goblin. All tests check the land
play limit and the actual battlefield card.

## Closed interval accounting

ST73h exercises an in-memory function with ordered boundaries.
Supply the original game, turn and thread identity independently,
along with the two native turn clocks and four priority-call deltas.
Within the turn, ordinals start at zero and are contiguous. A
normal exit closes the exact action and acting seat. Incomplete
or interrupted sequences are rejected. Repeated phase occurrences
remain separate. Land time is already included in priority time.
No capture adapter is installed. Run `python3 -B -m unittest discover`
in this directory for the accounting and profile tests.

## Fixed native turn capture

ST73i.1 uses the same absolute CP as the land study. Start in the
Forge root with JDK 21. The generator creates three instrumented
sources in a new directory. Keep all three first on the temporary
classpath. The fixture uses four AI seats, constructed game rules
and the benchmark progress writer with all search overrides off.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
python3 -B "$U/capture/prepare.py" "$TMP/src"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$U/capture/"*.java
mkdir "$TMP/check"
(cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
    -Duser.home="$TMP/check/home" -Dstudy.dir="$TMP/check" -cp "$TMP/classes:$CP" \
    org.testng.TestNG -d "$TMP/check/results" -testclass forge.view.TurnFixture,forge.view.CaptureIsolation)
python3 -B "$U/verify_capture.py" "$TMP/check/single"
```

The checked-in capture/single contains one replayable reader input.
The fixture stops after the second turn opens. MATCH_END marks the
end of this test window only. It has no campaign receipt or winner.
The two progress rows at turn openings and the closing row give
independent time and priority checks. The opening of turn two closes
turn one. Its own partial interval stays separate. Frame ordinal
starts at zero per turn. The CAPTURE header records original game
ID, Java thread ID, edge count and total planner and fallback
queries. Edges give turn, ordinal, relative nanoseconds, action
boundary, phase or action name and seat. Read the separate event
sequence to check phase order, payments, damage and triggered work.

## Fixed turn comparison

ST73i.2 reuses the classes and variables from the preceding build.
Run the following from the repository root with Bash. Each TestNG
invocation uses a fresh JVM and home. The test checks where all
three engine classes were loaded from. On stock, the temporary
directory is last so only the fixture and helper are available there.

```bash
set -eu
for vm in studyA stockA stockB studyB
do
    dir="$TMP/$vm"
    mkdir "$dir"
    paths="$TMP/classes:$CP"
    stock=false
    reverse=false
    if [[ $vm == stock* ]]; then
        paths="$CP:$TMP/classes"
        stock=true
    fi
    if [[ $vm == *B ]]; then reverse=true; fi
    (cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
        -Duser.home="$dir/home" -Dstudy.dir="$dir" -Dstudy.stock="$stock" \
        -Dstudy.repeat=true -Dstudy.reverse="$reverse" -cp "$paths" \
        org.testng.TestNG -d "$dir/results" -testclass forge.view.TurnFixture)
done
python3 -B "$U/turn_cost.py" "$TMP" "$TMP/turn-cost.jsonl"
python3 -B "$U/turn_cost.py" "$U/turn-cost.jsonl"
```

Each JVM runs two fresh positions per seed, using 73300 plus
the seed index. Indices −3 through −1 warm up the JVM. Include
them in fidelity checks only. Indices 0 through 11 contribute
two paired observations per seed across A and B. In studyA the
first run records for odd indices and the second for even indices.
StudyB reverses that order. Each stock observation controls for
the same position index, order and JVM block.

The raw reader checks all three progress rows and the event
sequence against capture/single. Only the defending seat and
next random value may vary across seeds. Each active capture
must also pass interval accounting and reproduce the ordered
actions and seats. The compact [rows](turn-cost.jsonl) retain
clock inputs in ns, seat counts, defender, next random value
and active boundary, planner and fallback totals. The second
command recomputes comparisons only. Rechecking each individual
event requires the raw run directories.

Wall and current Java thread CPU clocks bracket progress start,
gameplay and progress finish, including the final snapshot.
Native elapsed stops before that final write. Position setup,
hook registration, export and test assertions are outside the
measured window. Other workers' CPU is excluded. Keep signed
paired differences separate from median absolute differences.

## Whole game capacity

ST73j checks V11 progress against the four original plans, receipts
and [archived identities](../../F4-E4-T5/advance-profile/live-results.json).
From this directory supply the directories containing plan.json
and runs, in schedule order. Use the existing archived runs only.

```bash
python3 -B capacity.py "$REF20" "$MARKED20" "$MARKED2" "$REF2" | diff - capacity.json
```

The [results](capacity.json) count a minimum of three edges per
accepted turn and four per priority call. This assumes the original
controller calls counted by V11 each went through mainLoopStep.
The last snapshot closes the final turn. A null overflow turn means
the lower bound alone cannot establish overflow. These counts
cannot reconstruct play, stack, land or phase timings.

## V11 operations and side file

ST73k uses the same JDK and absolute test classpath as the
[fixed fixture](README.md#fixed-native-turn-capture). From the repository
root run a new build. The optional fourth generated class is the
child adapter. This exercise compiles it and runs only TestNG.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
python3 -B "$U/capture/prepare.py" "$TMP/src" --child
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$U/capture/"*.java
mkdir "$TMP/v11"
(cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
    -Duser.home="$TMP/v11/home" -Dstudy.dir="$TMP/v11" -Dstudy.operations=true \
    -cp "$TMP/classes:$CP" org.testng.TestNG -d "$TMP/v11/results" -testclass forge.view.TurnFixture)
python3 -B "$U/verify_operations.py" "$TMP/v11/single"
python3 -B "$U/verify_operations.py" "$U/capture/operations/single"
```

The retained fixture terminates during the third opening. FIXTURE_END
contains the test's independent native clock and terminal counters.
In a disposable child, the same export runs only after the native
outcome and progress have flushed. It writes edges.txt and then
edges.sha256 containing the child, progress and edge file digests
in that order. A partial export cannot qualify a timing study.
The fixed fixture also has a second phase observer for comparison.
The verified Game and thread are bound in memory during capture.

For an existing marked development run, use
`python3 -B "$U/verify_operations.py" "$ROOT" --slot 20/2/candidate`
with plan.json and runs under ROOT. This requires a normal receipt
and validated V11 operations progress. A slot cannot be verified
using the fixture terminal. The side files are diagnostic only.
The verifier reports time before the first turn separately and
reuses the ST73a no-picker test. A turn containing any search
remains in the report with noPicker false.

## Mixed search fixture

ST73l uses the same compiled classes and absolute CP as ST73k.
Run both JVMs sequentially with search active only on seat 2.
The retained [mixed input](capture/operations/mixed) includes
the extra random draw after the test window. Compare outcomes
with stock running the same search profile. Timing can affect
how many rollouts finish and what is played.

```bash
set -eu
for mode in stock captured
do
    dir="$TMP/$mode"
    mkdir "$dir"
    stock=false
    paths="$TMP/classes:$CP"
    if [[ $mode == stock ]]; then
        stock=true
        paths="$CP:$TMP/classes"
    fi
    (cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
        -Duser.home="$dir/home" -Dstudy.dir="$dir" -Dstudy.stock="$stock" \
        -Dstudy.search=true -cp "$paths" org.testng.TestNG -d "$dir/results" -testclass forge.view.TurnFixture)
done
python3 -B "$U/verify_operations.py" "$TMP/captured/mixed"
cmp "$TMP/stock/mixed/outcome.txt" "$TMP/captured/mixed/outcome.txt"
```

The reader checks that picker time fits inside the same seat's
priority time on that turn. Both picker and nested land times
are subsets of priority time. Do not add them to turn duration.
This comparison requires attack search to stay disabled. Seat
totals cannot identify which individual priority invocation hosted
a particular picker when multiple invocations are possible.

## Matched build preflight

ST73m uses the earlier 20/2 reference plan, config and runtime
snapshot as ARCHIVE. The original source paths may no longer exist.
Recover each jar in order from
`runs/<planDigest>/runtime/<sha256>.jar` and verify its bytes.
Preserve the original config and plan. Work in a fresh PAIR
directory with stock and marked class directories, plus reference
and capture subdirectories for the new plans and configs.

* Use the recovered classpath with JDK 21, javac --release 17 and
  annotation processing disabled. Compile AiController and
  CommanderBenchmarkProgress normally and compile PhaseHandler
  and CommanderBenchmarkChild with -g. Preserve the original
  package layout in stock. Use the same flags on the generated
  sources in marked. Compile TurnCapture there as well. Include
  marked first when resolving its classes in a second compiler pass.
* Keep the restored classpath for reference. In capture update
  copies of forge-game.jar, forge-ai.jar and forge-gui-desktop.jar
  from the corresponding forge/game, forge/ai and forge/view
  output packages. Never modify an archived jar.
* For each build run the original Java command with a fresh
  inspection home and the matching classpath. Invoke
  forge.view.CommanderBenchmarkChild with --inspect, a new
  inspection.json path and the four pinned registrations in
  plan deck order. Update the inspection and jar entries with
  their new paths and hashes. Give each game its own fresh home.
  Update only executionConfigDigest on each new copy of the plan.
* From this directory run
  `python3 -B review_pair.py "$ARCHIVE" "$PAIR"`.
  The check reopens the files and compares the complete plans,
  runtime, class contents, profiles and printing inventories.
  [This assessment](pair-review.json) identifies the local pair.
  Paths and jar packaging can change digests on another build.

The check reads existing artifacts. It launches no games.

## Paired diagnostic reports

Use Python 3.11 or newer from this directory on finished development
artifacts. PAIR contains reference and capture subdirectories, each
with plan.json, config.json and its own runs. For retained inputs
the [preflight](pair-review.json) fixes the allowed plan digests.

```bash
python3 -B diagnostic.py "$PAIR" 20/2/candidate pair-review.json | diff - diagnostic-20-2.json
```

The reference supplies native clocks and search counters only.
For capture the reader verifies all side files and summarizes
the same observations twice, once by phase and once by outer
activity. Each accounts for the entire duration since the first
turn opened. The noPicker subset includes only turns with no
search, as defined in ST73a. All times include waits on other
threads. Child CPU includes startup and all JVM workers.

For the second pair use the [reversed preflight](reverse-review.json)
and its own root containing both arms. Capture ran first. Only
the two home paths changed between the pairs.

```bash
python3 -B diagnostic.py "$REVERSE" 2/3/candidate reverse-review.json | diff - diagnostic-2-3.json
```

## Priority call timing

ST73o reuses the same complete recordings. The reader rechecks
the slot, edges and seat totals before excluding all turns with
any search. Each call includes its nested land selection. Report
times in nanoseconds. Percentiles use nearest rank. The longest
list identifies turn, original boundary ordinal, seat and phase.
The 100 ms grouping is descriptive and imposes no limit.

```bash
python3 -B priority_cost.py "$PAIR/capture" diagnostic-20-2.json | diff - priority-20-2.json
python3 -B priority_cost.py "$REVERSE/capture" diagnostic-2-3.json | diff - priority-2-3.json
```

## First different search gate

ST73p compares the opening searches in verified V11 order.
The prefix must agree on turn, seat, mode, route, first candidate
index, candidate count, first status, check sites and work counts.
These are structural controls. The files contain no exact board
or candidate identities. Counter differences belong to the turn
ending at each snapshot, including the last partial turn.

```bash
python3 -B early_calls.py "$PAIR" diagnostic-20-2.json | diff - opening-20-2.json
python3 -B early_calls.py "$REVERSE" diagnostic-2-3.json | diff - opening-2-3.json
```

## Unordered skip reasons

For each seat on each no-picker turn ST73r checks reason totals
against the number of completed priority calls. If a reason has
k calls its least possible elapsed time is the sum of the shortest
k calls in that seat and turn. The greatest uses the longest k.
Sum these independently across seat and turn groups. Different
reasons can share the same extremal calls, so never add upper
bounds or lower bounds across reasons. These are constraints
from missing order, independent of statistical confidence.

```bash
python3 -B skip_bounds.py "$PAIR/capture" diagnostic-20-2.json | diff - bounds-20-2.json
python3 -B skip_bounds.py "$REVERSE/capture" diagnostic-2-3.json | diff - bounds-2-3.json
```

## Fixed evaluation waits

ST73s uses a separate temporary generator. Run from the repository
root with JDK 21 and the same absolute desktop test classpath CP,
including Mockito. The generator modifies only temporary copies
of the ST73k classes. It excludes the live child.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
python3 -B "$U/waits/prepare.py" "$TMP/src"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$U/waits/"*.java "$U/capture/TurnFixture.java" "$U/capture/CaptureIsolation.java"
mkdir "$TMP/tests"
(cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
    -Duser.home="$TMP/tests/home" -Dstudy.dir="$TMP/tests" -cp "$TMP/classes:$CP" \
    org.testng.TestNG -d "$TMP/tests/results" \
    -testclass forge.view.WaitProbeTest,forge.view.CaptureIsolation,forge.view.TurnFixture)
```

The interruption test deliberately interrupts the caller inside
the native Future.get path. Forge prints the caught exception.
Require all five tests to pass. The file waits.txt starts with
WAITS, the SHA-256 of edges.txt and the priority and evaluation
counts. P rows hold turn, entering priority ordinal, seat and
evaluation count, including zero. Each E row gives worker thread,
preparation start, launch, wait start and end, get outcome,
cancellation start and end, interrupted join flag, worker entry
and exit, and native worker outcome (1 returned, 2 expired, 3 threw).
All timestamps use the same match-relative monotonic ns clock.
Absent intervals use −1 at both ends. A cancelled task that never
entered the worker uses outcome 0. Live workers at the join check
invalidate the capture. The native worker outcome describes the
evaluation body and can differ from the caller's get outcome.

### Worker interval accounting

Run these commands after the fixed evaluation build. Both runs
use fresh JVMs and homes. The V11 fixture includes two turns and
the next opening. For the retained evidence, replace the input
folders to wait_cost.py with waits/examples/single and
waits/examples/mixed in this directory.

```bash
for mode in single mixed
do
    dir="$TMP/$mode"
    mkdir "$dir"
    search=false
    if [[ $mode == mixed ]]; then search=true; fi
    (cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
        -Duser.home="$dir/home" -Dstudy.dir="$dir" -Dstudy.operations=true \
        -Dstudy.search="$search" -cp "$TMP/classes:$CP" org.testng.TestNG \
        -d "$dir/results" -testclass forge.view.TurnFixture)
    python3 -B "$U/wait_cost.py" "$dir/$mode"
done
```

The reader first verifies native progress and the turn edges.
Every priority occurrence must have exactly one P record,
including calls without workers. Within one call evaluations
run sequentially. The controller partition is preparation before
launch, thread launch until get, get itself, cancel and join, and
the remaining time. The last category includes any exception
handling before cancellation. A worker can start or finish before
get, run through cancellation or never enter the callable. Its
elapsed time and its intersection with get are separate measures.
Neither measures worker CPU. The repeated example is a focused
native worker test with a manually opened priority scope. Its
unit test uses the original start and end from the retained edges.

### Incremental wait recording cost

ST73s.3 uses the same 15 seeds and orders as ST73i.2. The baseline
is the previous turn recorder. Reuse TMP, U and CP from the fixed
evaluation build. Compile the baseline without worker timing.
Run four JVMs sequentially with TestNG. No extra data is written
during the measured window beyond the original progress updates.

```bash
python3 -B "$U/capture/prepare.py" "$TMP/previous-src"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/previous" \
    "$TMP/previous-src/"*.java "$U/capture/TurnCapture.java" "$U/capture/TurnFixture.java"
for vm in waitsA previousA previousB waitsB
do
    dir="$TMP/$vm"
    mkdir "$dir"
    classes="$TMP/classes"
    reverse=false
    if [[ $vm == previous* ]]; then classes="$TMP/previous"; fi
    if [[ $vm == *B ]]; then reverse=true; fi
    (cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
        -Duser.home="$dir/home" -Dstudy.dir="$dir" -Dstudy.repeat=true \
        -Dstudy.reverse="$reverse" -cp "$classes:$CP" org.testng.TestNG \
        -d "$dir/results" -testclass forge.view.TurnFixture)
done
python3 -B "$U/wait_matrix.py" "$TMP" "$TMP/wait-matrix.jsonl"
python3 -B "$U/wait_matrix.py" "$U/waits/matrix.jsonl"
```

For each seed and block subtract the baseline from the new build
at the same activation and order. For the incremental column,
subtract the dormant difference from the active difference
within each pair before aggregating. Each block has 12 measured
pairs. The retained matrix supports recomputing these differences
and the duration totals. Raw validation requires the original
directories. For the mixed control repeat the search-enabled V11
fixture in two new homes, using the previous classes first and
then the new ones. Compare the complete outcome.txt files and
the seat counters, search outcomes and availability in progress.

### Time inside Future.get

ST73s.4 splits the controller wait into the part before the
worker entry marker, the part overlapping the measured worker
body, and the part after the worker exit marker. A cancelled
evaluation that never started has its own category. Clip worker
times to the get interval before calculating durations. When the
worker finishes before get the whole interval follows the exit.
When the worker starts after a timeout the whole interval precedes
entry. The four getNanos durations sum to controllerNanos.wait.
Reproduce the measured totals with the retained matrix command
above. Durations describe elapsed time. JVM scheduling, other
threads, bookkeeping and preemption can all contribute.

## Commander worker recording

ST73t uses the [matched build preflight](README.md#matched-build-preflight)
with a fresh pair of homes and plans. From the repository root run
`python3 -B "$HERE/waits/prepare.py" "$PAIR/src" --child`, with HERE
pointing to this directory. Include waits/WaitCapture.java alongside
the generated sources in marked. Keep the fixture and test classes
in a separate copy for TestNG. Use the extra flag below to require all
three WaitCapture classes in the checked build.

From this directory, before gameplay, save the reviewed identities
as in [this preflight](wait-pair-review.json). Run the second command
only on the completed 20/2 candidate pair.

```sh
python3 -B review_pair.py "$ARCHIVE" "$PAIR" --waits > "$PAIR/review.json"
python3 -B worker_game.py "$PAIR" "$PAIR/review.json"
```

The child writes waits.sha256 after native completion and the edge
binding. It contains the hashes of edges.sha256 and waits.txt in
that order. The reader checks these against the reviewed child,
progress and edge hashes and reconciles every call to the verified
turn and seat. The two bindings detect missing or mixed artifacts.
They provide no authentication against deliberate replacement.
Priority distributions use nearest rank across calls, with separate
groups for calls with and without an evaluation. A repeated evaluation
still belongs to one call. Seat numbers identify the acting player.
Worker and get intervals overlap. Only controllerNanos components
can be added to recover the full priority duration.

### Remaining priority intervals

The same worker_game command reproduces [the ST73t and ST73u
report](worker-20-2.json). Within a priority call, otherNanos partitions
controllerNanos.other. The first evaluation begins just before sorting
a nonempty list. A normal return ends at the get marker. Other outcomes
end at the cancellation completion marker. The gap from the failed
get to cancellation start belongs to beforeCancel. The remaining
intervals are before the first evaluation, between evaluations,
after the last one and the full call if none ran. Each nested land
choice must fit in a single such interval. Subtract it there and
report it once as land. Absent components are zero. Totals must
reconcile for each call and with the independent land clock for
every turn. Rank the five busiest turns without picker activity by
total other time, retaining chronological order for ties.

## Fixed ability enumeration

ST73w extends the [fixed wait build](README.md#fixed-evaluation-waits)
in another temporary directory. Use the same JDK and CP, run from
the repository root and keep generated classes ahead of stock for
the recorded position.

```bash
TMP=$(mktemp -d)
python3 -B "$U/enumeration/prepare.py" "$TMP/src"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$U/waits/WaitCapture.java" "$U/enumeration/"*.java "$U/capture/TurnFixture.java"
mkdir "$TMP/tests"
(cd forge-gui-desktop && timeout 240 java -Xmx1g -Djava.awt.headless=true \
    -Duser.home="$TMP/tests/home" -Dstudy.dir="$TMP/tests" -cp "$TMP/classes:$CP" \
    org.testng.TestNG -d "$TMP/tests/results" -testclass forge.view.EnumerationProbeTest)
```

The ENUM header binds enumeration.txt to the SHA-256 of waits.txt,
then gives the priority and selection counts. P gives turn, priority
entry ordinal, seat and number of getSpellAbilityToPlay invocations.
Each S reports the enumeration count and whether the own-stack copy
check caused an immediate pass. OWN identifies that check and MAIN
identifies the ordinary list construction in any phase. Both carry
start and end nanoseconds from progress.start, deduplicated input
card count and the returned list size before filtering. Recording
does not enumerate cards again. Selections are capped at 8,192.
The generator accepts only a fixed build directory.

### Enumeration clock checks

Use TurnFixture in fresh homes as for the fixed wait controls,
with study.operations=true for single and study.search=true for
mixed. Use each classpath in turn with stock first, the fixed
wait build first and then the enumeration build first. Compare
outcome.txt including NEXT across all three. Compare turn,
seat, priorityCalls, search counters and availability on every
verified V11 progress row. Compare the clock-free action sequence
and worker frequencies across both instrumented builds.

From this directory the two retained enumeration fixtures can
be replayed offline.

```bash
python3 -B enumeration_cost.py enumeration/examples/single
python3 -B enumeration_cost.py enumeration/examples/mixed
```

A selection can be absent, can return before either enumeration
site or can produce an empty list. Each enumeration must fit
entirely in one interval outside evaluation and land choice.
The gapNanos and siteNanos tables partition the same duration.
The shape digest preserves ordered priority identity, selection
boundaries, own-stack passes and the site, gap, card and ability
counts without elapsed times.

### Incremental enumeration recording cost

Use the [wait timing protocol](README.md#incremental-wait-recording-cost)
with the enumeration classes at TMP/classes. For the baseline use
waits/prepare.py instead of capture/prepare.py and compile
waits/WaitCapture.java instead of capture/TurnCapture.java. The
generator supplies the marked TurnCapture. Run the four fresh JVMs
as enumerationA, waitsA, waitsB, enumerationB. Select the baseline
classpath for waits* and set study.reverse=true for *B as before.
From this directory run the following checks.

```bash
python3 -B enumeration_matrix.py "$TMP" "$TMP/enumeration.jsonl"
python3 -B enumeration_matrix.py enumeration/matrix.jsonl
```

The first command validates the raw clocks, position and action
sequence before retaining summaries. The second checks and aggregates
the retained rows. Both builds must agree on worker multiplicity and
observed outcomes. Only the enumeration build records list sizes and
sites. Its two orders must match on each seed's ordered enumeration
shape. This checks sizes and paths, without recording ability identities.
The measured cost excludes writing the diagnostic files. CPU refers
to the controller thread. Report active and dormant differences as
well as their paired difference. A build effect shared by both modes
can disappear in the paired difference.

ST73w.4 repeats the same positions in new homes, retaining the
compiled directories. Launch enumerationB, waitsB, waitsA,
enumerationA. The two-file form below checks each matrix and
matches every fixed position across runs. It reports the second
file in B then A block order. The one-file form assumes A then B.
Neither compares times between different seeds.

```bash
python3 -B enumeration_matrix.py enumeration/matrix.jsonl enumeration/repeat.jsonl
```

ST73w.5 uses waitsB, enumerationB, enumerationA, waitsA, with the
same compiled classes and fresh homes. This puts the wait-only
build in the outer two positions. The sign is always enumeration
minus wait-only. Compare with the original using the same checks.

```bash
python3 -B enumeration_matrix.py enumeration/matrix.jsonl enumeration/swap.jsonl
```

## Within-build enumeration controls

ST73x reuses the ST73w probe in a disposable fixed build. Each turn
gets a new capture. A constructor argument controls whether it allocates
an EnumerationCapture, records list timings and exports enumeration.txt.
Turn and worker recording stay active. The second build includes just
the turn and wait probes. Use JDK 21 on PATH, Bash and the absolute
desktop test classpath CP as for ST73w. Run from the repository root.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
export CP
bash "$U/toggle/run.sh" "$TMP" build
bash "$U/toggle/run.sh" "$TMP" smoke
python3 -B "$U/toggle_check.py" "$TMP"
```

The two smoke JVMs run three copies of the same position each.
The first JVM alternates on, off, on. The second has no enumeration
probe. Compare the event sequence and next random value, verify
each wait file and its priority owners, then compare enabled list
paths. Require no enumeration output on the four disabled turns.
Each JVM records its compiled class hashes before launch.

### Measure the same build

After the smoke check, use the same compiled directories and CP.
The script runs toggleA, waitsA, waitsB and toggleB sequentially
in fresh JVMs. Both modes keep all turn and worker observations.
Only toggleA and toggleB enable list recording, alternating it
between the two positions for each seed. B reverses A's order.

```bash
bash "$U/toggle/run.sh" "$TMP" measure
python3 -B "$U/toggle_matrix.py" "$TMP" "$TMP/matrix.jsonl"
python3 -B "$U/toggle_matrix.py" "$U/toggle/matrix.jsonl"
```

The first reader checks the compiled files against each launch
manifest, native progress, actions, event order, wait owners and
list evidence. The second rechecks the retained summaries. Exclude
seeds −3 through −1 after validation. Early uses seeds 0–5 and
late uses 6–11. Both include A and B. Each group uses signed
per-pair differences. All costs exclude the post-turn diagnostic
exports.

* within subtracts disabled time from enabled time for each
  seed in one JVM.
* baselineOrder subtracts the matching positions in the wait-only
  build, preserving which position in the first JVM was enabled.
* adjusted subtracts baselineOrder from within before aggregation.
* disabledVsBaseline compares the two builds at the disabled
  position. Both record worker and turn clocks there.

The comparison includes a short warmup and just two JVMs per
build. Each seed repeats the same fixed board. These pairs cannot
establish a production overhead bound or predict a campaign result.

The disabledElapsed section uses the same disabled position in
the two builds after warmup. Native elapsed time spans progress
start through the fixed endpoint. Outside priority is the remainder
after subtracting all verified priority windows. Priority contains
prepare, launch, wait, cancel and other. Only signed totals across
the same pairs are additive. Worker execution can overlap wait and
is excluded. Controller CPU is available only for the entire turn.

### Fixed controller CPU clocks

ST73z uses a fresh output directory, JDK 21 with controller CPU
and compilation monitoring enabled, and the same exported CP.
Run from the repository root after defining U as above.

```bash
set -eu
TMP=$(mktemp -d)
bash "$U/toggle/run.sh" "$TMP" build-cpu
bash "$U/toggle/run.sh" "$TMP" smoke
python3 -B "$U/controller_cpu.py" "$TMP"
```

The disposable recorder samples ThreadMXBean at every existing
edge on the original thread. The CPU header binds edges.txt and
cost.txt by their SHA-256 digests, followed by start and end
controller CPU in nanoseconds and JVM compilation counters in
milliseconds. Each subsequent row contains turn, ordinal and
the absolute thread CPU clock. Validate the original turn edges
first. Reuse the same nesting and seat checks on the CPU clock.
Keep setup, marker gaps and finish time outside the turn windows.
Worker CPU is excluded. JVM-wide compilation time is contextual
and cannot be added to the measured controller CPU.

After the CPU smoke check, run the same finite matrix once in
the fresh CPU build directory. Keep the earlier ST73x rows in
toggle/matrix.jsonl as the behavior reference.

```bash
bash "$U/toggle/run.sh" "$TMP" measure
python3 -B "$U/controller_matrix.py" "$TMP" "$TMP/cpu.jsonl"
python3 -B "$U/controller_matrix.py" "$U/toggle/cpu.jsonl"
```

The raw reader rechecks the native edges and clock bindings. The
summary reader verifies the controller partitions and row identity
against ST73x. Both require monotonic compiler counters within each
JVM. The controller tables subtract wait-only from the matching
disabled position. Add signed totalNanos for disjoint categories.
Land is nested under priority. Outside priority includes combat,
play, stack, state, residual and setup or finish time outside turn
windows. Compilation medians cover both positions and are reported
separately for each JVM and seed group.

## Repeated fixed blocks

ST74.1 reviews existing data with `python3 -B warmup_review.py`
from this directory. ST74.2 uses the same absolute desktop CP
and JDK 21 as ST73x on a Linux cgroup v2 host. Define U from
the repository root and use a fresh output directory. The run
command launches eight fixed TestNG JVMs and stops on failure.
The other commands below compile or read evidence.

```bash
set -eu
U="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
TMP=$(mktemp -d)
export CP
bash "$U/toggle/run.sh" "$TMP" build-blocks
python3 -B "$U/run_reliability.py" "$TMP"
python3 -B "$U/reliability.py" "$TMP" "$TMP/blocks.jsonl"
```

Each directory name includes JVM, repeat and position identity.
The turn directory is block_seed_order and the game number must
equal 1 + 24 × block + 2 × seed + order. Check all four blocks
against ST73x. Each row retains clock readings and a digest of the
defender, next random draw, priority counts, worker ownership and
the enabled enumeration paths and sizes. The raw reader additionally
checks event and action order, clocks, class manifests and worker
completion. Keep raw artifacts to repeat those checks.

Keep the launcher's environment.json alongside the compact file.
To review compact evidence without starting TestNG, supply both
paths to the reader. Both input modes verify that the launch
schedule and class manifest digests match the data.

```bash
python3 -B "$U/reliability.py" "$TMP/blocks.jsonl" "$TMP/environment.json"
```

To reproduce the recorded ST74.2b comparison with no new JVMs,
use the [eight compact samples](toggle/blocks.jsonl) and their
[launch record](toggle/blocks-environment.json).

```bash
python3 -B "$U/reliability.py" "$U/toggle/blocks.jsonl" "$U/toggle/blocks-environment.json"
```

The report shows wall time and original controller thread CPU
separately. A2 and B2 refer to the first measured block. A3 and
B3 refer to the last block. The suffix letter selects the activation
order. Each issue names the run, JVM or matched group, and failed
timing criterion. Invalid inputs stop the reader before a verdict.
