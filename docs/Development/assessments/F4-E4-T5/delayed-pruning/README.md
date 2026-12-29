# Delayed pruning in two-option searches

[ST5d.2d.2 protocol and interpretation](../../../learning/Adaptive-Search-Budgeting.md#st5d2d2--delayed-pruning-comparison)

Run `python3 -B compare.py` in this directory to verify the matrix and
print the study tables from [trials.csv](trials.csv). Use `python3 -B compare.py --sensitive` to check
[the 20/50-round study](sensitive.csv) against the original streams.
The [follow-up protocol](../../../learning/Adaptive-Search-Budgeting.md#st5d2d3--sensitivity-at-20-and-50-rounds)
uses only five and six hits and 40 fresh streams per position. No Forge build
is needed to check the saved observations. Treat the seed column as
text when importing into a spreadsheet to preserve all digits.

* Each row is a new four-player second main phase with four Forests per
  player. Each opponent has an empty hand and 32 Forests in the library.
  The focal library holds `hits` Leatherback Baloths and the rest Forests.
  The player has Rumbling Baloth (option 0, heuristic) and Collected
  Company (option 1). These are constructed positions for development.
* Adjacent stream indices (0 and 1, 2 and 3, etc.) within one position
  form disjoint pairs. A stream has the same seed across rules and caps.
  Compare choices within each pair for agreement and within each stream
  against disabled pruning at the same cap for reversals.
* `horizon` is the maximum rounds per option. `first` is the first
  eligible pruning round (0 disables pruning). `choice` identifies the
  recommendation. `dropped` identifies the eliminated option or −1 for
  none. `rollouts` counts both options together. With only two options,
  an elimination ends the search. A final-round elimination saves no work.
* `nanos` is the elapsed picker charge including copying. The fixture
  rotates condition order and includes JVM warm-up. Use rollout counts
  to compare work. Timing totals describe this run only.

## Rebuilding the fixture

The [TestNG probe](DelayedPruningProbe.java) is a research fixture for
the Forge desktop test classpath at revision `23330b24975`. Use an
isolated build with JDK 21 and the usual desktop test classes including
`FlatMcTestBase`. Copy `FlatMonteCarloPicker.java` from
`forge-ai/src/main/java/forge/ai/simulation/` into a temporary directory.
Make just these two edits to that copy.

1. In `Config`, after `public boolean pruning = true;`, add
   `int studyFirstRound = 2;`.
2. Change `if (cfg.pruning && r >= 1)` to
   `if (cfg.pruning && r + 1 >= cfg.studyFirstRound)`.

From `forge-gui-desktop`, with `CP` the desktop test classpath, `TMP`
the isolated directory and `STUDY` this directory, run the following
in a shell. Keep the temporary classes first on the classpath. Use a
single JVM, one thread for the fixture and a 960-second process limit.

```bash
mkdir -p "$TMP/classes" "$TMP/home"
javac --release 17 -proc:none -cp "$CP" -d "$TMP/classes" \
    "$TMP/FlatMonteCarloPicker.java" "$STUDY/DelayedPruningProbe.java"
timeout 960 java -Duser.home="$TMP/home" -Djava.awt.headless=true -Xmx1g \
    -cp "$TMP/classes:$CP" org.testng.TestNG -d "$TMP/output" \
    -testclass forge.ai.simulation.DelayedPruningProbe > "$TMP/run.log" 2>&1
```

For ST5d.2d.3 use the same isolated build with the current fixture
and add `-Dstudy.sensitive=true` before the main class. Save its rows
in `sensitive.csv` next to the original `trials.csv`. The checker verifies
that the studies have no common effective Java seed. The default mode
retains the initial positions, random streams and limits.

Check the TestNG result before extracting lines starting with `TRIAL `.
Remove that prefix and prepend the CSV header from this directory.
Run a copy of the checker beside the new CSV. Keep the original evidence
intact. A timeout, unscored attempt, fallback or missing condition
invalidates the complete comparison. Retain partial logs separately.

## Pairing sensitivity

The primary analysis uses the original adjacent pairs. The last six
lines from the checker are a supplementary check on that choice. If
`k` of the 40 searches at one position chose Company, then
`(C(k,2) + C(40-k,2)) / C(40,2)` is the expected agreement under a
random pairing of those same streams. Average over the positions in that study.
The check adds no new searches and gives no additional independent
observations.

## Stock picker cross-check

For each position, stream and horizon where either rule changed the
unpruned recommendation, replay the two-round and disabled rules on
the original build. Include stream 0 for each position and horizon
as controls. Use the same fixture without the assignment to
`cfg.studyFirstRound` and without the temporary picker. Compare every
column except elapsed time. The delayed rule needs the isolated build.

## Early margin study

[ST5d.2d.4](../../../learning/Adaptive-Search-Budgeting.md#st5d2d4--early-margin-and-later-switches)
uses only the unpruned searches in the sensitive study. Run these
commands here with Python 3.

```bash
python3 -B margins.py
python3 -B -m unittest test_margins
```

[Scores](scores.csv) contains one row per replay. The final two
columns are ordered, space-separated integer scores for each option.
Read values at the same index together. The first 20 pairs must match
in both runs, including their order. The checker reconstructs both
recommendations and verifies them against the original trials.
`toBaloth` and `toCompany` count changes from round 20 to 50 in the
first table. The three later groups describe only those changes.
In the second table, `toCompany` counts all Company recommendations.
`agreements` counts matches in the original 20 independent pairs.
`rePaired` is the expected rate under random pairing of those streams.
The screen uses only the first 20 rounds to decide whether to continue.

To reproduce with the desktop test classpath described above, use
the **stock picker** from the earlier study and a temporary copy of
the probe. The existing `flatmc.trace` flag is for isolated test games.
Keep the full log outside the repository. It can contain hidden state.
Set `STUDY` and `TMP` to absolute paths and run from `forge-gui-desktop`.

```bash
mkdir -p "$TMP/classes" "$TMP/home"
sed -e 's/^        cfg.studyFirstRound = first;$/        Assert.assertEquals(cfg.heuristicBonus, 80);\n        Assert.assertEquals(cfg.overrideMajorityPercent, 50);/' \
    -e '/int first = new int/a\                        if (first != 0) { continue; }' \
    "$STUDY/DelayedPruningProbe.java" > "$TMP/DelayedPruningProbe.java"
javac --release 17 -proc:none -cp "$CP" -d "$TMP/classes" "$TMP/DelayedPruningProbe.java"
timeout 960 java -Dflatmc.trace=true -Dstudy.sensitive=true \
    -Duser.home="$TMP/home" -Djava.awt.headless=true -Xmx1g \
    -cp "$TMP/classes:$CP" org.testng.TestNG -d "$TMP/output" \
    -testclass forge.ai.simulation.DelayedPruningProbe > "$TMP/probe.log" 2>&1
python3 -B "$STUDY/margins.py" --trace "$TMP/probe.log"
```

The parser expects the English card labels and TestNG summary from
this fixture. Only the final array per option is used. Timing with
verbose tracing is unsuitable for estimating normal picker cost.

## Draw model

[ST5d.2d.5](../../../learning/Adaptive-Search-Budgeting.md#st5d2d5--draw-distribution-and-expected-repeatability)
checks the score mapping on the recorded streams, then computes
choice probabilities for independent uniform draws. Run here with
JDK 21 and Python 3. No Forge classpath or new match is required.

```bash
python3 -B margins.py
java VerifyDraws.java scores.csv
python3 -B draw_model.py
python3 -B -m unittest discover
```

[VerifyDraws.java](VerifyDraws.java) uses the fixture order, sizes
and random seeds. Each round shuffles the first opponent's library
before the focal player's. The viewer knows their own hand. The
library starts with the eligible creatures followed by Forests.
Different players, visible cards or orderings would require a new check.

[draw_model.py](draw_model.py) counts unordered six-card subsets.
If there are H hits, the numbers producing zero and one creature
are C(32−H,6) and H × C(32−H,5). The rest produce two. Across N
independent rounds, let Z count misses and T count two-creature
results. Company must satisfy both 2Z < N and 15N + 226(T−Z) > 0.
For each Z passing the majority test, the code sums the weights of
all remaining T passing the score test using the binomial recurrence.
For Company probability p the chance of agreement across two independent
searches is p² + (1−p)². The calculation uses exact integers up to display.
The tests independently enumerate all six-card draws, short ordered
searches, and a longer cap with exact score ties.

## Bonus sensitivity

Run `python3 -B bonus_effect.py` for [ST5d.2d.6](../../../learning/Adaptive-Search-Budgeting.md#st5d2d6--sensitivity-to-the-heuristic-bonus).
Each bonus reuses the unpruned score pairs. The recorded picks are
always checked at 80 before computing alternatives. Each row gives
Company selections out of 40, changes from the default in each
direction, vetoes by the majority test, matching adjacent pairs out
of 20, and switches from 20 to 50 rounds at that bonus. The last
two columns are the independent-draw model. A change of bonus can
change pruning or the subsequent game, neither of which is modeled.

## Later samples

Run `python3 -B later_draws.py` here for ST5e.5d.1. The first
word in each count column refers to the early pick, the second
to the pick from rounds 7–50. Keep means Baloth and override
means Company. The 20-round rows verify shared prefixes only.
The early picks use the original one-round rule, the adjusted
mean on the same first draw or the original six-round rule,
all without pruning. The constant choices show the effect of
an uneven distribution of later recommendations.

Add `--split` for the [20-round design](../../../learning/Adaptive-Search-Budgeting.md#st5e5d3--disjoint-sample-design).
Repeat compares equal lengths starting at rounds 1 and 7.
Later compares the initial choice to rounds 7–20. Extended
compares rounds 7–20 with 7–50, which share the same prefix.
The last two columns count agreement with a constant pick.
All 40 streams per board must reconcile before reporting.
