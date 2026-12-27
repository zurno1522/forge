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
