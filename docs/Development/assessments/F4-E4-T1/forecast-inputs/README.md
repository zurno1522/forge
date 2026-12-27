# Combat forecast input study

[ST72b](../../../learning/Commander-Runner-Qualification.md#st72b--fixed-combat-prediction-counters)
uses an isolated build of Forge at `aa569fc7c76` and JDK 21. Keep
these hooks on the disposable classpath only. The native worker test
enables the dedicated benchmark process boundary, which can halt its
JVM. Run this suite in a fresh process with a fresh home.

From the repository root, set `CP` to the absolute desktop test
classpath including TestNG, Mockito and FlatMcTestBase.

```bash
set -eu
STUDY="$PWD/docs/Development/assessments/F4-E4-T1/forecast-inputs"
TMP=$(mktemp -d)
mkdir "$TMP/home"
python3 -B "$STUDY/prepare.py" "$TMP/src"
javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/src/"*.java "$STUDY/"*.java
cd forge-gui-desktop
timeout 180 java -Xmx1g -Duser.home="$TMP/home" -Djava.awt.headless=true \
    -Dforge.benchmark.combatTiming=true -cp "$TMP/classes:$CP" \
    org.testng.TestNG -d "$TMP/results" \
    -testclass forge.ai.ForecastProbe,forge.ai.BenchmarkCombatTimingTest,forge.ai.FlatMonteCarloFidelityTest \
    > "$TMP/probe.log" 2>&1
python3 -B "$STUDY/reconcile.py" "$TMP/probe.log"
cd "$STUDY"
python3 -B -m unittest discover
```

`worker-windows.txt` preserves the four lines for the two worker
comparisons. FORECAST_WINDOW contains game type, outer visits, empty
visits, aborted visits and elapsed nanoseconds. The original worker
reader validates COMBAT_WORKER_V1. Each window must contain the
worker's prediction time and fit within its full execution. One
observation per game type makes the match unambiguous in this
fixture. Do not apply this join to multiple workers in live games.

An explicit ForecastStudy scope covers one decision in one game on
one thread. Questions snapshot opponent order, exclusions and request
parameters. LIFE groups general remaining-life queries. BASELINE and
TRIAL identify the two calls inside attacker selection. BOARD and
DANGER identify board evaluation and combined danger checks. Visits
keep the actual opponent and post-exclusion creature pool at the
entry to blocking. The pool precedes legality and tactical filters.
Null and empty exclusions both remove nothing. Membership uses
card IDs and game timestamps. Do not infer equal game state from
matching questions or pools. Only completed outer requests enter
the distinct counts. Nested requests are counted separately.
Visit depth follows the worker timer, which may have already closed
when scoring asks another question. No game object is retained by
the resulting measurements.

## Paired cost check

For ST72c compile the test sources and generated hooks together
as above. Use the same JDK and original CP. From forge-gui-desktop
run the following with two fresh homes.

```bash
for vm in stock study; do
    mkdir "$TMP/$vm-home"
    if [ "$vm" = stock ]; then
        paths="$CP:$TMP/classes"
        stock=true
    else
        paths="$TMP/classes:$CP"
        stock=false
    fi
    timeout 240 java -Xmx1g -Duser.home="$TMP/$vm-home" -Dstudy.stock="$stock" \
        -Djava.awt.headless=true -cp "$paths" org.testng.TestNG -d "$TMP/$vm-results" \
        -testclass forge.ai.ForecastCost > "$TMP/$vm.log" 2>&1
    grep '^COST ' "$TMP/$vm.log" | sed "s/^/$vm /" > "$TMP/$vm.txt"
done
cat "$TMP/stock.txt" "$TMP/study.txt" > "$TMP/cost.txt"
python3 -B "$STUDY/cost.py" "$TMP/cost.txt"
```

Recheck [the retained observations](cost.txt) with `python3 -B cost.py`.
Each row lists VM, COST, seed index (add 29100), life, order, recording
flag, free attacker and subsequent blocker bit masks, first random long
after selection, request and visit counts, and elapsed nanoseconds.
Bits 0 to 2 represent Rumbling Baloth, Centaur Courser and Grizzly Bears.
The last two counts are unavailable with recording off and encoded as
zero. Six negative seed indices warm each VM. The two stock calls per
board and seed measure repeat variation in the same order as the
corresponding unrecorded and recorded study calls.

The retained cost observations use the probe version in
`a2adbfa4c66`, before adding separate rating lookup and computation
counters. Use that revision for the historical overhead comparison.
ST72d.1 adds a RATING_CHANGE line with the starting rating, the
second query after a controlled hand change, the result after a
cache clear and the number of computations. The fixture asserts
the recomputed hand-size change. It leaves any future earlier
invalidation free to take effect.

## Defender cache lifetime

For ST72d.2 run the paired JVM commands using
`forge.ai.RatingBoundary` as the test class. Replace the COST
extraction with `grep '^RATING_BOUNDARY ' "$TMP/$vm.log"` and
compare the five lines from the two logs directly. The direct
and advance cases deliberately warm the rating. PRIORITY inserts a
native priority call and the CLEARED cases clear the shared cache
as experimental controls. PREVIOUS is the player who led before
the draw. CURRENT is the player with four cards after resolution.
A successful process alone does not establish that both observed
declarations used the current board.

ST72d.3 uses the same two classpath orders with
`forge.ai.NativeForecast` as the test class. Compare
`grep '^NATIVE_FORECAST ' "$TMP/$vm.log"` for each VM. The calls
use a real AI selection and payment followed by the simulator's
stack resolver and attack declaration. NORMAL keeps the cache.
CLEAR is an experimental control. PREVIOUS means seven lands
remain on the attacked side after losing Sol Ring. CURRENT means
the attack moved to the player with ten lands.

## Copied attack declaration experiment

For ST72d.4 repeat the first isolated build instructions in a fresh
directory, adding this command immediately after prepare.py and
before javac.

```bash
python3 -B "$STUDY/prepare_refresh.py" "$TMP/src"
```

Run from forge-gui-desktop with the temporary classes first.

```bash
timeout 180 java -Xmx1g -Duser.home="$TMP/home" -Djava.awt.headless=true \
    -Dstudy.refresh=true -cp "$TMP/classes:$CP" org.testng.TestNG \
    -d "$TMP/refresh-results" \
    -testclass forge.ai.NativeForecast,forge.ai.RatingBoundary,forge.ai.RefreshIsolation,forge.ai.FlatMonteCarloFidelityTest
```

The flag enables the fresh-target assertions. Only the extra source
preparation adds the experimental refresh. For the negative control,
repeat in a new directory without prepare_refresh.py, keeping the
assertions active. The three new tests should fail on the baseline
at the copied defender or rating assertions. Never put the altered
classes on the ordinary game or benchmark classpath.

## Late rating publication

ST72d.5a uses the same fresh build steps above. After prepare.py
and before javac, run the following from the repository root.

```bash
python3 -B "$STUDY/prepare_policy.py" "$TMP/src" bypass --publication
```

Add `-Dstudy.bypass=true` alongside `-Dstudy.refresh=true` and
prepend `forge.ai.PublicationProbe,` to the ST72d.4 test list.
For the negative control use `refresh --publication` in a fresh
build and omit `-Dstudy.bypass=true`. Only PublicationProbe should
fail, at the final target check. Both properties select assertions.
The generated source selects the policy.

The producer waits after the board evaluator returns, before the
cache stores the score. The attacking thread changes the hand only
after this signal. It allows publication and waits for completion
after any invalidation and before constructing the attack controller.
The timeouts bound failures. Never use these gates for timings.

## Declaration costs and attack payments

For ST72d.5b use the same desktop CP as above and a fresh TMP.
Start at the repository root. Run sequential JVMs. Never add the
publication gates to these builds.

```bash
set -eu
STUDY="$PWD/docs/Development/assessments/F4-E4-T1/forecast-inputs"
TMP=$(mktemp -d)
for policy in baseline bypass refresh clear; do
    dir="$TMP/$policy"
    mkdir -p "$dir/home"
    build="$policy"
    if [ "$policy" = clear ]; then build=baseline; fi
    python3 -B "$STUDY/prepare.py" "$dir/src"
    python3 -B "$STUDY/prepare_policy.py" "$dir/src" "$build"
    javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$dir/classes" \
        "$dir/src/"*.java "$STUDY/"*.java
    (cd forge-gui-desktop && timeout 240 java -Xmx1g -Duser.home="$dir/home" \
        -Djava.awt.headless=true -Dstudy.policy="$policy" -cp "$dir/classes:$CP" \
        org.testng.TestNG -d "$dir/results" -testclass forge.ai.DeclarationCost) > "$dir/log" 2>&1
    grep '^DECLARATION ' "$dir/log" >> "$TMP/declarations.txt"
done
python3 -B "$STUDY/declarations.py" "$TMP/declarations.txt"
```

Each row records policy, seed index, cost, whether the hand
changed, final defender, tapped land count, next random long and
elapsed nanoseconds. The baseline retains pre-draw ratings.
The clear control empties the cache immediately before timing.
The timer includes the advance from the first main phase through
declaration and payment. Setup, copy, warming, hand change and
reading the next random value lie outside it. The fixed positions
use the same dormant study hooks. Discard four warmup seeds per
JVM. Compare each seed only with its matching board and cost.

## Random draw attribution

ST72d.5b.1 uses only the baseline build from the declaration study.
Run it with `-Dforge.undo.debug=true -Dstudy.draws=true` instead of
the policy property in a fresh JVM and home. These debug settings
select paired warm and cleared free attacks with no time estimates.
Extract the lines and compare with the archived ST72d.5b reference.

```bash
grep '^DRAWS ' "$dir/log" > "$TMP/draws.txt"
python3 -B "$STUDY/draws.py" "$TMP/draws.txt"
```

Each row gives policy, seed, prior hand change, actual attack,
next long, calls within the advance, subsequent tie choice, old
and recipient IDs, and counted stacks from MyRandom. After reading
the long, the trailing player draws two cards to tie the leaders.
Clear the cache in both arms, verify equal ratings and call the
normal defender chooser. This controlled follow-up measures
sensitivity to the random sequence. It is outside the advance.

## Trigger rating check

For ST72d.5c repeat the declaration build for baseline, bypass
and refresh. Add `--trigger` to prepare_policy.py, run only
`forge.ai.TriggerRatings` and inspect the DETAIN lines and TestNG
assertions. Use a separate fresh directory per build. Expect two
negative controls. Baseline fails on the attack after the hand
change. Bypass fails on a stale score during detain. Refresh
passes both cases. The hook reads the score before combat-specific
adjustments and checks the actual DetainAi stack. Only this fixture
uses the stack walker. Do not time it.

## Paired evaluation workers

ST72d.6 uses prepare.py alone. Use the ST72c paired cost commands
in two fresh dedicated JVMs, running study then stock. Add
`-Dforge.benchmark.combatTiming=true`, use `forge.ai.WorkerCost`
instead of ForecastCost and replace the extraction and analysis
commands after TestNG with the following.

```bash
    grep -E '^(WORKER_BEGIN|WORKER_END|COMBAT_WORKER_V1) ' "$TMP/$vm.log" > "$TMP/$vm.txt"
done
cat "$TMP/study.txt" "$TMP/stock.txt" > "$TMP/worker-cost.txt"
python3 -B "$STUDY/worker_cost.py" "$TMP/worker-cost.txt"
```

Only retain successful TestNG runs. WorkerCost enables dedicated
process containment. The legality callback injects a fixed workload
on the native evaluation thread. Java checks defender and blocker
identity before emitting WORKER_END. The beginning marker identifies
VM, seed, game type, order and recording status. The end repeats
the key and supplies next random long, lookups, computations,
blocker trials and outer prediction nanoseconds. A single existing
worker record must fall between each pair. This association works
only for this serial fixture. Negative seeds are warmup. Report
the difference between the active and inactive worker durations
per seed and the corresponding order difference for stock.

## Callback CPU measurement

For ST72d.7 repeat the paired workers in stock then study order
with `-Dstudy.cpu=true` and a fresh build and homes. Keep the
earlier reference. On a JVM with current thread CPU time enabled,
the final two WORKER_END values are elapsed CPU and monotonic wall
nanoseconds in the legality callback. The worker samples the CPU
clock inside the wall interval, surrounding the optional scope,
two defender selections, the block, result capture and close.

```bash
cat "$TMP/stock.txt" "$TMP/study.txt" > "$TMP/worker-cpu.txt"
python3 -B "$STUDY/worker_cost.py" --cpu "$TMP/worker-cpu.txt"
```

Pass a different ST72d.6 worker-cost.txt as the positional argument
to compare with a local first run. The checker requires the same
recorded workload and random values across JVM orders. CPU costs
exclude work on other threads, including concurrent garbage collection.
