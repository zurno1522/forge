# F3-E4-T3-ST2: inactive mulligan recorder and pending-frame review

**Complete (scoped), inactive.** Baseline `9abc8e21aac`;
[receipt](../assessments/F3-E4-T3/recorder-validation.json). Together with the
[capture core](Mulligan-Capture-Core-Review.md) and finite V2 accounting increment,
this completes ST2. It activates no controller, trace header or production row.

## Delivered boundary

AiMulliganObservation owns one original controller, one shared V2 ledger, a
root-free preparation lease and at most one pending frame. Pure preflight leaves
an existing finished association untouched for plain/unsupported requests. Actual
factories recheck authority before admission. A preparation lease snapshots the
existing one-way Game/Player permissions; restoring recording/control cannot bind
an old preparation or revive a completed old frame. Fresh questions use the same
original State and next admission. Reentrancy cannot overwrite an active frame.

No factory, native getter, publication or callback runs under its lifetime guard.
Retirement clears the coordinator's native roots and retires the pending core
without waiting for paused preparation, projection or native code. Callback close
releases the whole native request and bounded entry Card bindings; only the
original continuation permit, bounded detached data and intrinsic root-free
question identity remain. A later independent question may retire the old frame,
without inventing an ENGINE_CLOSE or a successful redraw.

The adapter calls its native boolean/view callback once, preserving null, empty,
aliased/mutating views and original escaping RuntimeException/Error objects.
STARTED and the native terminal are immutable source-free choice V2 records;
policyPath remains UNKNOWN until actual native hooks exist. Elapsed time brackets
only the callback. Runtime failures in metadata/preparation/publication report
health outside the native smart catch. Tests include an observation Expired that
must not become native timeout/fallback. A native failure dominates a secondary
observer failure, and callback refs still close in finally.

STARTED/terminal publication return differs from collector write receipt. Missing
start/terminal and authoritative retirement cannot resolve an engine association.
Subscriber Runtime failures remain visible through Game health; a generic list
subscriber creates no writer receipt. An authoritative failing subscriber retires
the source before any terminal can publish. V1 accounting is refused explicitly.

## Evidence and gap assignment

The final regression gate passes **629 Java cases**, including **46 actual
recorder cases** and the 40 core cases. Native standard keep/bottom and actual
smart bottom are exercised. Controlled smart keep collaborators prove the actual
controller catch enters standard fallback only for its native failure. Tests
also cover original native failure identity, pending replacement, plain/reentrant
calls, publication/subscriber failures, blocked retirement, authority restoration,
four-player Commander and the sixteen-player boundary. Team, variant, controlled,
controlling-other, replaced, copied, full/hybrid simulation and unsupported format
paths allocate no capture State. These are module tests, not production games or
a benchmark/heap/CPU claim. No demonstrated current-ST2 defect remains.

Review identified an **activation dependency**, owned by **F3-E4-T4-ST1**:
reuse primitive planning suppression around supported native callbacks before
ST3 activation. This prevents hypothetical selectors inside mulligan scoring
from becoming independent questions. The initial plan put all T4 hooks after
activation; move this bounded prerequisite ahead, as was done for reactive
coverage. No new ThreadLocal carrying Game/request/owner, child lineage, policy
or budget is needed. Remaining native policy stages/engine close/move/forced/final
facts remain T4. ST3 owns paired activation, retirement and real writer/export
validation; T5 owns the final all-rule/rare-path manifest. Broader lineage and
learning/benchmark authority retain their existing owners.

## Planning prerequisite follow-up

**F3-E4-T4-ST1 is Complete (scoped), inactive** after its
[receipt](../assessments/F3-E4-T4/planning-suppression-validation.json).
Eleven of 58 focused cases first failed against the preceding adapter; all 58
now pass. The broader gate passes 679 Java cases, including existing native
worker marker and legacy numeric/choice regressions. Twelve new cases exercise
real nested selector callbacks rather than only reading a marker flag.

Supported prepared keep/bottom callbacks use the existing primitive suppression
inside the native timing boundary setup, restoring in finally before terminal
projection. Missing STARTED and retirement during scoring cannot lift the local
restriction. Native callbacks and escaping objects remain exact; subsequent
ordinary choices record normally. Preexisting planning cannot create a fresh
mulligan State/question. Existing suppression accounts refused children as
UNCLASSIFIED/omittedUnsupported before examining their ability/boundary; it does
not invent child lineage or a family denominator. Plain unsupported calls remain
unmarked. No new ThreadLocal/native root, worker, profile, budget or policy is
introduced. No demonstrated current-scope defect remains. Paired ST3 activation
is the next selected item; all other T4/T5/T6 work retains its prior ownership.
