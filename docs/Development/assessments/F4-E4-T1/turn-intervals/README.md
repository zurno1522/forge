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
