# F3-E3-T4-ST6: detached scalar reservation, merge and source plan

**Design, inactive bridge, native activation and intermediate actual source gate Complete (scoped).** Selected after the direct coordinator
[heuristic increment](Reactive-Heuristic-Integration-Plan.md) and completed
[authority prerequisite](Reactive-Worker-Permission-Review.md). Source is
`4b93cd6cbe5`. This fixes the remaining native worker scalar path before activation.
It changes no wire field, quota, native policy, deadline or model authority.

## Existing seams and ownership

Invocation.beginWorker currently requests bank(false); workerFinished copies
only procedure facts. Native worker iteration expands costs once, checks the
existing deadline, observes legacy assessment callbacks, then has counter, storm,
combo/finisher and mass-reanimation/dark-depths skips before its actual opinion.
Last-state and host/cast-SA cleanup can throw. Its get catch discards the actual
partial approval list, using the native empty list; recording must never restore
those approvals. The worker still captures only Sink as its new observation root.

Candidate facts are coordinator-only and currently always partial. Their 64-row
cap counts reserved slots, with pending prebound assessments refusing complete
empty evidence. Worker banks already reserve at most sixteen twelve-unit scalar
slots (192 total) plus 32 control units per bank and eight receipts, from the same
512/shared allowance. Failed larger reservations do not consume work; unused
prepaid slots are neither refunded nor recycled. Keep those ceilings unchanged.

## One prefix, prepaid bridge

Add coordinator-only candidate reservation tokens with an empty scope tag,
capacity and one-shot finish state; no native ability, capture, Game or provider.
A Bank may retain that coordinator token; Sink and worker Assessment may not.
Candidate capacity queries never traverse an input list. Limit a scalar bank's
requested slots to min(remaining sixteen worker slots, remaining 64 parent row
reservations). Choose the largest existing 32 + 12*n reservation that fits.
Only a successfully charged bank may reserve that many candidate slots.

Candidate reservation consumes row capacity and increments a pending-bank count,
without another State/work admission. The bank charge prepays this fixed metadata
and the bounded drain/ordinal mapping; its scalar slots already pay for their
bounded identity, scalar/check, row/container and commit work. The bridge must not
charge the existing fourteen-unit coordinator identity row again, read another
native identity, allocate an unbounded intermediate list, or acquire work on exit.
No new free traversal is introduced: only the bank's own at-most-sixteen immutable
scalar records can be mapped. Existing final snapshot work remains separately
charged. If the conservative cost model later needs adjustment, retain the same
allowance and select a separate measured F2-E6 item; this is no CPU-cost claim.

Reserved candidate capacity stays consumed even when a bank uses fewer slots,
matching no recycling of the worker reservation. An unresolved bank cannot look
like an empty complete candidate history. At the exact original helper completion
boundary, close/drain once and append its bounded committed rows after prior
coordinator rows and before later coordinator work. Ordinals count represented
rows only, not unused reservations. Wrong scope, second merge, sealed/closed or
revoked source cannot append or reopen. A previously prepaid prefix may merge
after later work refusal while its frame remains live, without any new getter or
work. Prior rows/maps remain immutable.

Scalar missingness closes the parent candidate prefix at that helper; do not
silently skip a missing worker prefix then collect later coordinator rows as
though they were consecutive source coverage. Retain committed rows before the
first missingness; no further new candidate reservations/traversal. A failure
flag is reported once by the existing pool/coordinator health path, not again
by row mapping. A mapping RuntimeException is its own observation failure.
Candidate scope stays explicitly partial through activation; full source-scope
claims need the later ST6/T4 review. Procedure scope retains its separate meaning.

If candidate scope cannot admit scalar rows, keep possible procedure-only
observation distinct. A refused scalar prefix never grants another bank/ticket
or becomes native empty approval. A charged bank whose candidate token cannot
bind after cutoff closes scalar reads; terminal/procedure bookkeeping retains
its existing lifetime. Native work proceeds once with no observation handle.

## Typed check state without another worker root/allocation

Use a sealed package-private scalar-check interface implemented only by the
existing final coordinator Checks and detached worker Assessment. It accepts
fixed Check enums through typed setters; no arbitrary callbacks, native object,
root/provider or ambient lookup. Native canPlayAndPayFor/Face accepts that typed
state explicitly, copying only the same actual booleans from the direct-counter
increment. The worker Assessment already owns fixed check fields and Sink; do
not wrap it in another coordinator/check object or charge worker code through
State. Coordinator check-state charges stay unchanged.

Keep the storage unit's existing generic beginAssessment semantics for its callers.
Add a native heuristic entry whose three initial checks are NOT_REACHED. The
actual helper marks direct canPlay/canTarget UNKNOWN at entry, preserves spell
canPlayFromHost versus direct nonspell canPlay, and marks canPay UNKNOWN only at
its actual call. Reached returned booleans become PASS/FAIL. Skip/forced-PLAY
paths that never call the helper retain NOT_REACHED; forced WillPlay is a native
opinion rather than manufactured check success. Worker setters still check the
same primitive permission/local/interrupt gates and never read the engine.

## Native source activation in a later commit

Start an admitted detached heuristic slot at each actual expanded ability after
the existing deadline check and before legacy/native per-assessment work. Keep
legacy callback order/count and all native checks/continues/expansion/RNG/sorting
unchanged. A finally completes the slot at every skip/normal/native-error exit,
with the actually computed opinion or null. An in-progress native check that
throws stays UNKNOWN, and native cleanup errors keep their original identity.
No observation RuntimeException becomes a native empty result, worker expiry or
future failure. No new Invocation, Bank, candidate token, State/provider, Throwable
or coordinator recorder enters the task. Only Sink/detached scalar state crosses.

At the existing helper boundary, merge committed diagnostic facts even if native
get failed and discarded approvals; they remain observations, never substitute
native results/aliases. Local scalar cutoff still precedes unchanged cancel/
join/alive/stop, and permission/close checks discard in-flight private reads.
Partial worker expiry and native get outcome remain independent procedure facts.
Do not infer normal exhausted candidate work or final pass cause here. Exact
per-helper causal tokens and final-null branches are the next separate increment.

## Separate increments and actual acceptance

1. **Selected next: inactive typed state and prepaid bridge.** Add bounded bank
   request/candidate capacity/reservation/merge APIs, keep production bank(false),
   and exercise real pools/sinks/candidate snapshots. Prove prepaid source order,
   no identity getter or work on merge (including zero remaining work), unused
   reservation behavior, global reservation bound, missing/pending prefix,
   immutable earlier rows, wrong-scope/double/sealed/cutoff refusal and detached
   retained graph. Preserve existing direct/native/permission/factory cases.
2. **Native activation.** Explicit coordinator binding plus existing native loop/
   checks/finally/drain. Actual FutureTask/helper tests exercise repeated/real
   alternative instances, all meaningful skip/check/forced paths, partial expiry
   versus timed-get discard, optional getter failure, host/last-state cleanup,
   interruption/cutoff and no root propagation. Verify same native result/error,
   exact reached check/expansion/cleanup counts and original main-phase wrappers.
3. **Exact causal integration, then actual ST6 gate.** Pin helper-to-caller result
   relationships before code; distinguish earlier helper errors from later hold/
   fallback/veto/nonnull return and unknown scope. Fresh strict full/filtered games,
   controlled faults, old-reader refusal and engine order precede scoped T4 exit.

After each increment review/fix current or prior defects and update evidence before
progressing. T5 owns final branch/resource manifest, T6 planning-child lineage,
F2 model views and F4 native continued mutation/termination. No learner, objective
or campaign is introduced by this scalar diagnostic bridge.


## Inactive bridge completion/review

The [bridge receipt](../assessments/F3-E3-T4/worker-bridge-validation.json) records
339 selected reactor cases plus ten final focused bridge cases (one additional
health-once regression; 340 unique cases). Actual workers/pools/candidate snapshots
prove prepaid ordering, zero-work merge, no identity replay, unused capacity,
foreign/double/sealed/revoked refusal, missing/pending prefix, native generic
storage defaults and fixed failure health once. Existing direct/native/factory/
permission/retained-graph regressions pass. Production source probes stay disabled.

Review explicitly blocks a worker from overtaking unfinished coordinator work,
closes a failed bank's missing candidate prefix before later points, and tests
sealing and actual revoke/restore independently. No current inactive-bridge
defect remains unassigned. The sealed scalar interface reuses existing detached
Assessment fields without another worker wrapper/root or allowance.

Select native activation next under the source/acceptance specification above:
explicit coordinator reservation binding, per-expanded-ability detached heuristic
entry/skip/opinion/check/finally, bounded merge at original helper completion and
actual native/lifetime/exception/legacy tests. Candidate scope remains partial;
exact per-helper final-null relationships stay a separate later increment.


## Native source activation completion/review

The [native source receipt](../assessments/F3-E3-T4/worker-scalar-native-validation.json)
records 353 full selected reactor cases plus 26 final focused cases (355 unique,
fifteen scalar-native cases). Actual expanded/repeated/native-skip/forced/check/
partial-expiry/get-error/cleanup paths preserve native results and exact reached
call counts. Twenty native attempts still run when the recording prefix stops at
sixteen. Failed get discards approvals while preserving diagnostic facts; native
cleanup may fail after an opinion was computed without making it an approval.
Optional getter/factory failures remain coordinator health, distinct from native
error/expiry. Unowned helpers cannot borrow the root. Existing lifetime, cutoff,
legacy and actual retained-graph cases pass; compiled lambda parameters confirm
no new reactive root/token/provider capture. No current source defect is unassigned.

Production scalar probes are now active only on the explicit supported source.
Candidate scope remains partial and final-null worker relationships remain
UNKNOWN until their separate exact causal increment. Select a bounded clean-source
actual scalar output/export/order review next to catch natural integration gaps
before causal design. It is an intermediate source gate, not the final ST6/T4
completion gate or a CPU/strength/benchmark claim.


The [intermediate actual review](Reactive-Worker-Scalar-Artifact-Review.md) validates
4,120 candidate rows/3,728 HEURISTIC rows in three normal games, with native
heuristic ordering/returns preserved and strict paired exports. Sixteen actual
Commander prefixes reach the cap honestly. No current scalar-source defect remains
unassigned. The wire's absence of per-row helper ordinal is inventoried for T5;
a future required model-facing join belongs to F2-E3 contract design, not an
unplanned field here. Exact current-helper causal design/integration and final
ST6 actual gate are still outstanding.
