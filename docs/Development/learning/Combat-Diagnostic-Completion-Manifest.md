# F3-E2-T6: initial combat diagnostic delivery manifest

Status: **Complete (scoped), initial COMBAT_DIAGNOSTICS_V1 delivery**.
Parent F3 → F3-E2. ST1 source/test/artifact audit, ST2 actual Commander diagnostics
and ST3 scoped exit review are complete. Source audit baseline `ee7b82072d7`;
Commander producer `20056acc1d5`. The [wire contract](Combat-Wire-Implementation-Contract.md)
defines this delivery. This manifest does not grant model permission or prove AI
strength. Reactive and mulligan recording remain separate F3 epics.

## Implemented boundary and branch evidence

| Boundary | Actual delivered behavior | Evidence and limits |
| --- | --- | --- |
| Attack declaration | Original own-control native callback, pre/post assignment; actual heuristic/banding/entered-search/expiry/filter/repair checkpoints and primitive worker receipt; engine cost/repair/retry/declared/close. | [Stage tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatStageTest.java), [worker tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatWorkersTest.java), [native continuation tests](../../../forge-gui-desktop/src/test/java/forge/ai/CombatEngineContinuationTest.java). Actual changed search and decline/retry are focused units, not claimed in the normal heuristic artifact. |
| Block declaration | Actual defending subject/chooser, native heuristic/expiry/required-block stage, assignment and later engine facts. | [Recorder tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatRecorderTest.java), [multi-opponent collector](../../../forge-gui-desktop/src/test/java/forge/view/SimulationCombatEngineEvidenceTest.java). Team rollback hook exists, but team roots are unsupported; it does not extend the capability. |
| Full blocker order | Actual multiple-blocker legacy question, received order frozen before native sorting, original returned object stored, then applied/close. | [Capture/controller tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatOrderDamageTest.java), [actual engine tests](../../../forge-gui-desktop/src/test/java/forge/ai/CombatOrderDamageContinuationTest.java). Size≤1/nonlegacy branches bypass callbacks as before. |
| Full attacker order | Actual blocker-controller choice for multiple attackers, independent of turn/attacker ownership. | Same engine tests and [native collector fixture](../../../forge-gui-desktop/src/test/java/forge/view/SimulationCombatApplicationTest.java). The fixture supplies an explicit shared-blocker arrangement; it is not a policy-quality sample. |
| Blocker insertion | Actual new blocker and prior stored order, including late combat phases; original result stored and applied/closed. | Same controller/engine/collector units. Empty prior order/nonlegacy append remain direct native operations without a fake choice. Validity is diagnostic preservation of prior relative order. |
| Damage allocation | Actual attacker/blocker calls, caller first/normal step and exact received opposition/nullable remaining/defender/override. Native null map DEFER, nonnull empty MAP, null-key DEFENDER, zero/negative int32 and unavailable result remain distinct. | Actual engine defer requeues before evidence and the next invocation gets a fresh request. Native first/normal consumption and invalid null-map failure are tested; no damage outcome/reward is inferred. Null Integer values are an explicit UNSUPPORTED capture prefix, not normalized zero. |

Every root is source-free V2: no fake ability/action/resolution keys or inputContext.
[386 Java cases](../assessments/F3-E2-T5/application-validation.json) pass in the
final selected regression run. The tests exercise actual units/modules/native
helpers and failures, rather than asserting only that a line executed.

## Shared lifetime, failure and bounded work

- [Ingress defaults](../../../forge-gui-desktop/src/test/java/forge/ai/CombatContextIngressTest.java)
  preserve original virtual dispatch, mutations, aliases and native exceptions.
  Exact original native controllers alone capture supported questions; null,
  wrong origin/argument aliases, foreign/LKI subjects, copied games, replacement,
  team/variant/delegated perspectives and noncombat phases refuse optional work.
  Ordinary Constructed and Commander are the declared formats; Commander actual
  smoke is evidenced by ST2 below.
- [Capture lifetime tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatCaptureTest.java)
  cover sampling, counter overflow, shared global work, per-question exhaustion,
  active getter failure, interruption, concurrent retirement and late-read fences.
  No unbounded copy/size/sort is used to establish snapshot completeness. Fixed
  maxima remain 512 work units per question, 128 items, 16 nonclosing evidence
  records plus one actual close, and 64 observed workers at five existing units
  per enrolled slot. These are upper bounds, not reservations or action caps.
- [Exact engine evidence tests](../../../forge-gui-desktop/src/test/java/forge/ai/AiCombatEngineEvidenceTest.java)
  refuse equal-but-distinct requests and mismatched native events, including a
  foreign same-ID player. Cost/repair/commit remain declaration-specific;
  application requires a matching order/map/defer native kind. Unknown-result
  cleanup releases the borrowed frame even when no start could publish.
- Worker slots reach only a bounded primitive sink. No frame/Game/task/Future
  crosses that boundary; retirement closes the sink and late updates cannot
  alter a frozen receipt. Cancellation overlaps native states; interruption
  keeps cancellation unknown. No Future.get/new join/wait/deadline or RNG change
  was added. Wrapper zero and expiry are distinct in actual tests.
- Native errors retain their identity; secondary observation errors are suppressed
  when a native failure is already escaping. Source health exposes unexpected
  getter failure. Engine evidence is detached before collector locking and is
  never recursively posted on EventBus. Original rules events retain their own
  fields/order, including initial shuffles before GAME_STARTED.
- One pending original-controller frame is intentional. Nested/unowned ingress
  is explicitly omitted/accounted and cannot overwrite an active native owner
  or borrow its stage/worker authority. An observed close retires live refs;
  an unobserved close remains unknown/censored, never fabricated on retirement.

## Actual artifacts and compatibility

[Declaration artifacts](../assessments/F3-E2-T4/actual-artifact-validation.json)
and [order/damage artifacts](../assessments/F3-E2-T5/actual-artifact-validation.json)
retain source/command/archive hashes and exact full/filtered comparisons.
The latter has one completed seeded native green/red game: 32 roots and 154
reconciled evidence records, all actual closes, no source/publication failures.
Two fixed-question stage prefixes remain honest diagnostic limits. A separate
controlled cutoff fixture supplies nine censored order/damage roots and 18
reconciled evidence records across both damage steps. It uses native Combat/AI
and real administrative draw/finish events; it is not a second normally played
or wall-clock-timed-out game. The same-case 661 native engine events retain every
field/relative order after excluding observation rows and eventIndex.

515 strict Python tests pass. Full/filtered data/choices/examples/validation bytes
agree within each case. The unchanged consumer files still match the earlier
33-stream/230-file historical byte receipt. Pre-V2 readers refuse both new inputs
before artifacts. Strict consumers retain invalid native diagnostics separately
from malformed protocol, missing closes from known closes, and execution TIMEOUT
from a successful game. Controlled fixture rows remain censored/trainingReady=false.
No number of passing cases certifies general seeded replay, CPU cost or strength.

## Owned gaps and explicit exclusions

| Owner/status | Remaining work or limitation | Completion/resumption condition |
| --- | --- | --- |
| F3-E2-T6-ST2 — Complete (scoped) | [Actual regular Commander smoke](../assessments/F3-E2-T6/commander-validation.json): normal game, ten attack roots/80 evidence, fixed-question partials, no missing closes/failures. | Full/filtered agree; actual block/damage callbacks did not enter, so those Commander branches are not game-tested by this sample. |
| F3-E2-T6-ST3 — Complete (scoped) | Final resource/lifetime/compatibility gap reconciliation and epic status. No current-scope defect remains unassigned. | Existing fixed allowances/primitive retention, 386-case runtime regression, 515 strict consumer cases and separate 58 health-boundary cases support the scoped exit; deliberate exclusions remain. |
| F2-E1-T4 — Planned | Safe combat inputs/actions/eligibility. Current references/order are diagnostic. | Separate model contract; no retrospective training-ready relabeling. |
| F4-E1 — Planned baseline/charter tasks | Policy quality and statistical/CPU comparisons. | Named benchmark design and affected baseline corrections; these traces are not a campaign. |
| F3-E3-T2–T5 / F3-E4-T2–T5 — Planned | Reactive and mulligan runtime coverage. | Concrete selected implementation after combat exit; their designs do not activate them automatically. |

Unsupported team/shared/delegated control, prediction/copies, unknown AI
subclasses, effect-resolution allocation and nested active-frame questions remain
outside this initial diagnostic scope. Original native behavior still runs.
Direct rules assignments and internal heuristic ordering are operations, not
missing root choices. Partial/omitted records never establish exhaustive legal
alternatives or absence of a decision. Exert/enlist/payment children retain their
existing F1 limits. Wider coverage requires its own explicit contract and scope;
there is no unowned defect established merely by these deliberate exclusions.


The Commander smoke completed normally under the existing heuristic baseline,
with original deck files, no Planechase and no model authority. Five legacy
unsupported entries stay UNCLASSIFIED before source visibility under
[F2-E5-T2](../Simulation-Invocation-Accounting.md); no hidden family name is
reconstructed. A separate 58-case health/sink/status selection passes; it overlaps
prior selections and is not added to their unique totals. Snapshot prefixes do
not certify strategic quality or complete late-game inputs. No current-scope
defect was established by this smoke; ST3 completes the scoped exit; the exclusions above remain.


## Scoped exit and next dependency

T3–T6 satisfy the initial diagnostic acceptance: six distinct native question
shapes, actual declaration/source/engine stages, faithful order/damage returns
and consumption, bounded ownership/retirement, visible failures, separately
reconciled evidence and native terminals, strict mixed-version export and
source-pinned actual examples. Review repaired the identified cross-game event,
interrupt-lifecycle, worker reservation/overlap and unpublished-defer retirement
defects in their own owning increments. The independently identified native
winning-attack mapping defect is owned/completed F4-E1-T7, with PR-008 logged.
No current-scope bug remains unassigned. No extra coverage-only tests were added
for this exit review; it reconciles the actual existing evidence.

Completion is scoped to the first manifest, not every combat choice/control
perspective, a legal-action mask, complete resource bound on the engine itself,
or a learned policy. Unsupported source branches remain explicit omissions;
partial results remain diagnostic, and known closes cannot prove actual dealt
damage or strategic success. Future model work stays F2-E1-T4, benchmark/campaign
claims F4, and policy authority F5. Selected next is contextual priority ingress
F3-E3-T2, following its already completed reactive design, before paired reactive
recording and source evidence. Pregame runtime follows its named dependencies.


## Authority restoration follow-up before mulligan source reuse

F3-E2-T3-ST2's [follow-up receipt](../assessments/F3-E2-T3/permission-followup-validation.json)
records a subsequently discovered lifetime defect. Earlier closure/replacement
fixtures did not cover temporary revocation followed by restoration. Old combat
captures could resume reads/work/late failure reporting or terminal publication
after recording-off/on or restored controller authority, including event=false
delegation. Nine failures in 48 actual capture/recorder cases prove the gap.

Combat capture now snapshots the existing one-way Game/Player permission tokens
once, like reactive capture. Revocation cannot revive an old question. Native
callbacks/return identities remain exact, actual noops remain open and fresh
future questions retain the original State/share and next admission. Blocked
getters returning or throwing after revocation discard late data/health/work;
old native terminals cannot publish under replacement authority.

All 48 focused cases and 539 selected Java regressions pass. Copy refusal already
worked before this repair. No new policy/schema/worker control or performance
claim. The earlier artifact/source manifest remains evidence at its declared
revision; this owned follow-up corrects its previously untested restoration
boundary without pretending old artifacts were produced by the repaired source.
No demonstrated current-scope defect remains; mulligan source work resumes.
