# Guarded spell repeatability

[Protocol and scope](../../../learning/Adaptive-Search-Budgeting.md#st5e5a--fixed-spell-repeatability).
Run `python3 -B repeatability.py` here to check the retained V11 picker
observations with the same clock, score and copied-operation readers as
the Commander benchmark. Run `python3 -B -m unittest discover` to test
the pair and pruning analysis.

## Interpreting a row

Each invocation builds a fresh board. The scripted first option is
Rumbling Baloth. The challenger is Collected Company. The focal
library contains either six or ten Leatherback Baloths among 32 cards.
The remaining cards are Forests. The only other affordable spell in
hand after either initial play is Grizzly Bears. Each scored simulation
must report at least one follow-up submission. Submitting a play and
resolving it are separate events. The real picker uses its usual hidden
information shuffle. Only the study harness sees the fixture and seed.

Each stream repeats the same seed across all eight conditions.
In the condition number, bit 0 selects 750 instead of 450 ms,
bit 1 selects 1,000 instead of 2,000 ms remaining, and bit 2
disables pruning while preserving the six-round ceiling. The
fixed approval order exercises the picker after candidate collection.
This is a four-player test position with constructed hands and libraries.

For each board and budget the 16 pruned searches form eight
independent stream pairs. The adjacent pairs never move if a search
fails. Agreement uses only pairs with two scored recommendations,
including decisions reached by pruning. Keep counts of how often
both recommended the override. A pruned search is checked against
its own unpruned stream. Same depth requires equal scored sample
counts for **each** option. Even with the same input seed, elapsed
limits can lead to different numbers of completed rounds.

## Rebuilding in an isolated directory

Use JDK 21 and the absolute Forge desktop test classpath CP, including
the built test classes, TestNG and the runtime jars at the study revision.
From the Forge repository root, run the following only for a separately
planned repeat. The smoke run (0) uses separate seeds.

```bash
set -eu
U=docs/Development/assessments/F4-E4-T5/decision-repeatability
D=$(mktemp -d)
export CP
bash "$U/run.sh" "$D" build
for run in 0 1 2; do
    bash "$U/run.sh" "$D" "$run"
    python3 -B "$U/repeatability.py" "$run" "$D/$run/rows.jsonl"
done
cat "$D/1/rows.jsonl" "$D/2/rows.jsonl" | gzip -n > "$D/observations.jsonl.gz"
```

## Fixed round counts

Run `python3 -B fixed_rounds.py` to compare one and six rounds in
[the separate workload records](depth.jsonl.gz). The reader checks
the budget records as well to exclude repeated effective seeds.
Runs 3 and 4 use conditions 0 and 1 for one and six rounds,
respectively. The local picker deadline is disabled in both,
with the outer five-second AI deadline retained. These runs do
not measure the 450 or 750 ms policy. In a separate reproduction
use the build instructions above with runs 3 and 4 and concatenate
their rows in that order. Preserve misses even if one depth failed.

## Checking the margin on the same samples

Run `python3 -B margin_review.py` here. Each path gives four
recommendations in order, 0 for Baloth and 1 for Company.

1. Actual one-round rule with a 160-point margin.
2. One-round mean with the normal 80-point bonus.
3. Six-round mean with that same bonus.
4. Actual six-round rule including the paired comparison.

The [scores](scores.jsonl) came from separate runs 3 and 4
with `JAVA_TOOL_OPTIONS=-Dflatmc.trace=true` set for both launches.
To extract them from a reproduction, pass its directory as the
only argument. The extractor expects exactly this fixture and
writes records to standard output after checking both runs
against the retained search outcomes. Only the replay has
per-round values. Timing from the replay is excluded.

## Turn allowance comparison

Run `python3 -B turn_consistency.py` here. The [288 observations](turns.jsonl.gz)
are runs 5 and 6, with fresh streams and reversed condition order.
Use the build instructions above with 5 and 6 only for a separately
planned reproduction. Append their rows in numerical run order.

| Condition | Already spent | Turn allowance, in condition order |
| --- | ---: | --- |
| 0–3 | 1,500 ms | 2, 3, 4, 5 s |
| 4–6 | 2,500 ms | 3, 4, 5 s |
| 7–8 | 3,500 ms | 4, 5 s |

Each board and condition has eight independent pairs. Agreement
excludes pairs missing either scored recommendation. Only positive
balances are tested. Each row after the first within a prior charge
includes a second comparison against the preceding allowance on
the same streams. Counts of gained and lost comparisons are separate
from changes between two returned picks. Reusing the streams across
conditions does not increase the number of independent positions.

## Base request comparison at four seconds

Run `python3 -B base_consistency.py` here to check the [recorded calls](base.jsonl.gz)
from runs 7 and 8 against runs 5 and 6. Reproduce with the same build
procedure and runs 7 and 8 only, concatenated in numerical order.
Each JVM starts with eight calls on excluded stream −1. The reader
checks these calls for order, treatment and seed reuse. Only streams
0–7 enter the comparison. Run 8 reverses board and condition order.

| Condition | Base request | Turn balance | Extended limit |
| --- | ---: | ---: | ---: |
| 0 | 750 ms | 4 s | 1.5 s |
| 1 | 1,500 ms | 4 s | 3 s |
| 2 | 750 ms | 2.5 s | 1.5 s |
| 3 | 1,500 ms | 2.5 s | 2.5 s |

Each cell measures agreement between adjacent independent streams.
`acrossRequests` instead holds the stream fixed. `previousToWarmed750`
compares the earlier 4 s trial at 2.5 s remaining to condition 2.
Order and process history differ between studies. A changed pick
does not isolate JVM warm-up as its cause.
