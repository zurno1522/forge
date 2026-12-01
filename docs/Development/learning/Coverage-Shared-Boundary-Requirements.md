# F3-E1-T2-ST4: shared coverage requirements and inventory exit review

Source baseline: `84aba9710b0`. **Complete (scoped), inventory/design requirements.**
The [source receipt](../assessments/F3-E1-T2/shared-sources.json) pins common
capture, ownership, entry clock, action tracker, collector and reader constraints.
The [combat](Combat-Boundary-Inventory.md), [reactive](Reactive-Boundary-Inventory.md)
and [mulligan](Mulligan-Boundary-Inventory.md) manifests supply actual branches.
No new runtime API, profile allocation, event/choice type or model permission is
selected by this document. F3 implementation remains Planned.

## Shared boundary matrix and primary design owners

| Concern / established source behavior | Required design before implementation | Primary owner / dependencies |
| --- | --- | --- |
| Original controller / perspective | Reuse recording/copy/closed guards and exact current original controller ownership before new getter work. Distinguish chooser, subject, turn player and delegated/team participants. An AI-looking class/name is not permission. | F3-E2-T1-ST1 shared actor/origin proposal; reactive ST1 and mulligan ST2 apply their own ingress. |
| Real versus predicted work | Game.isRecordingAiDecisions excludes copies/closed observations. Same-game heuristic predictions and hypothetical helpers still require actual caller/operation classification. Do not instrument a shared low-level helper globally as a real choice. | Each family ST1 origin contract; shared proposal anchored in F3-E2-T1-ST1. |
| Source-free questions | Current AiChoiceRecorder only opens with a same-game SpellAbility host and schema-1 requires ability/source IDs. Attack/block/keep/bottom operations often have no spell source. | F3-E2-T1-ST1 owns the common source/origin proposal first; F3-E4-T1-ST2 depends on it for pre-play lifetime. No fake card, ability or main-phase parent. |
| Actual entry and freezing | Capture before native mutation; entry clock and view are successive reads, not an atomic engine snapshot. Current entry clocks already allow UNESTABLISHED phase/null turn player. Parent/later clocks cannot repair a child view. | Family input designs plus F3-E1 manifests; F3-E4-T1-ST2 must preserve truthful pre-play stage rather than invent MAIN1. |
| Composite mutation | Whole combat assignment, ordered permutation/insertion, reactive list/hold and bottom batch are different result types. Hypothetical inner scoring/removal is not a series of engine prompts. | Combat ST2/ST3, reactive ST2/ST3, mulligan ST1/ST3. |
| Own current inputs | Reuse bounded own/public observations only under an audited family permission. V31 hand-limit permission is native draw-request-specific and is not a default permission at these new entries. Raw pools/deck/library scores remain diagnostic until approved. | Respective family input contracts under F2 principles; no extension of the certified draw tuple by numeric version comparison. |
| Source provenance / versions | Recorder/reader have closed type/boundary/profile sets. Reactive parent is not MAIN_PHASE_PLAY_SELECTION; source-free records cannot silently weaken schema-1 required IDs. | F3-E3-T1-ST3 parent migration; F3-E2-T1-ST1 common source proposal; F3-E4-T1-ST3 procedure shape. Allocate versions only after concrete schemas are reviewed. |
| Lifetime / identity | Use run/game/actual operation namespaces, existing full-width IDs and explicit parent/attempt ownership where valid. No fabricated action for a pass, mandatory parent for a resolution/pre-play choice, name-based join or retained cross-game registry. | Combat ST2, reactive ST3, mulligan ST2. Common identity design belongs with F3-E2-T1-ST1, not a second independent allocator per family. |
| Selection versus execution/commit | AiActionTracker owns explicit selected SpellAbility aliases/generations and closes/supersedes attempts. A combat proposal can be changed by cost/repair; a bottom batch precedes movement. Link actual facts explicitly, not via card-ID coincidence or the last decision. | Combat ST2, reactive ST3 and mulligan ST1/ST3; F1 integrity conventions are reused, not reimplemented as duplicate completed work. |
| Deadlines and failure | Preserve native begin/arm/disarm/end, caught expiry and policy fallback. Observation failures must remain visible but cannot change callback count, native result/exception or trigger a different smart-policy catch branch. | Each family defines truthful result vocabulary and actual-module failure/timeout tests before code. Combat void-return expiry needs native evidence, not an invented timeout from elapsed time. |
| Parallel work / root frames | Reactive evaluation uses a daemon FutureTask with partial/empty return and possibly live workers after cancellation/join/unsupported stop; F3-E1-T2-ST6 repairs that source inventory and F3-E3-T1-ST2/ST3 own bounded evidence/late close. Forced-attack workers swallow expiry as zero and have a Combat mutation fence; outer completion does not prove complete worker results. Capture explicit primitive native outcomes after the join/fence, never propagate root frames into worker closures or emit from worker mutation locks. Unknown worker completion stays unknown. | F3-E1-T2-ST5 source repair; F3-E2-T1-ST2 timeout/result and retention design. |
| Close during work | Existing gates/collector close fence publication; copied/retired/stale scopes cannot publish later snapshots. New callbacks need explicit close ownership and cutoff accounting, not an ambient game/controller lookup after native return. | Family lifecycle designs; retain F1 retirement/failure evidence. No asynchronous policy authority is introduced. |
| New event volume / accounting | Existing standalone ledgers use a declared boundary set and original-controller scope; parent/search ledgers have different denominators. Required/empty/forced/bypass/repeated paths cannot all be counted as independent policy choices. | Family source accounting and report migration. Preserve unknown opportunities, known omissions and pending cutoff work separately; do not claim global coverage. |
| Capture budget / cost | Existing fixed original-player allowances/admission remain the starting policy. More priority passes can exhaust input work while records still have their lifecycles. Do not silently drop examples, increase budgets or infer inverse-propensity weights. | Family capture design with existing F2-E5/E6 constraints. Only demonstrated new cost concerns justify a separately owned measured change; no new optimization campaign is required by this inventory. |
| Pregame / setup | TraceRun attaches/configures the game before start. Normal mulligans follow GAME_STARTED but precede Play, so participant mapping normally exists. Setup failure before start is different; earlier starting-player/hand-variant decisions are not automatically included. | F3-E4-T1-ST1/ST2 explicit procedure/closure; preserve initial shuffles and all original start/hand/finalization event positions. |
| Full / filtered / import | Preserve shared event indices/order, source hashes and run/game identity; import one representation per run. Stage/publish new artifacts transactionally; old readers reject unsupported capabilities and new readers preserve old meanings. | All family consumer designs, reusing existing spool and publication units. No persistent DB or whole-dataset in-memory copy. |
| Learning and claims | Faithful recording does not grant model permission, certify new family tuples, make heuristic pools legal masks or label a pass/keep as optimal. Outcome/source facts cannot backfill unavailable entry data. | Prospective F2 family contracts; F4 experimental eligibility and F5 objective/adapter stay separate. Existing native draw certification remains unchanged. |

## Initial design order and explicit exclusions

Recommend F3-E2-T1 combat contract first, beginning with actual own attack
assignment ingress and its later repairs/commit, then deciding how block/order/
damage and attack-cost children join that scope. This is a design recommendation,
not permission to implement only an outer wrapper and mark combat complete.
Legacy-order-only callbacks can be skipped by the engine; they must not be the
sole evidence that default combat coverage exists.

Reactive and mulligan contracts follow the source-free/lifecycle principles and
can have independent design increments. Initial ordinary original-AI contexts
exclude shared-team/delegated/predicted/copy/unknown-origin work unless explicitly
audited. Camouflage/noncombat damage reuse, smart-policy hidden library use and
truly earlier startup choices have named owners and cannot be included by phase
or matching card name. No engine search/selection or deadline behavior changes.

No feature-ready or schema number is allocated by this inventory. Candidate
coverage is observed native work, not an exhaustive enumeration. Unsupported
views and source-wide opportunity counts remain unknown; known direct/forced
engine paths stay distinct from optional policy selection.

## Meaningful implementation test obligations

Future tests must run actual producer/engine/reader units through:

- Original callback-once, before/after mutation and detached payload behavior;
  copied/predicted/foreign-controller, unsupported origin and closed admission.
- Native attack/block cost and team/legality repair, timeout completion and engine
  committed facts; insertion/permutation and damage null/defer/null-key/strike cases.
- Real response/hold/wait/no-candidate/config/error/timeout routes and later list
  execution/repeated priority, with original exception/RNG behavior preserved.
- London/Houston/other declared rules, total versus remaining counts, forced/no-ask,
  smart fallback and batch mutation/movement, source-free pre-play/setup closure.
- Exact new version/type/null/role/domain validation, unchanged legacy/default
  artifacts, full/filtered shared data, source identity, cancellation/censoring and
  all-artifact rollback under real write/publication failures.

These are behavioral acceptance, not test-count targets. Documentation-only
inventory does not need new runtime tests. Source hashing/anchors, actual caller
crosschecks and link/hierarchy/whitespace validation are the evidence here.

## Parent exit review and priorities

F3-E1-T2-ST1–ST7 are Complete (scoped), including the parallel-worker repair: the known controller/engine branches,
mutations, bypasses, actors, planning/copy paths, deadline/fallback and consumer
constraints have source-pinned manifests. No runtime recording is claimed.
Mulligan ST7 additionally qualifies final-hand/scry facts emitted after a
cancelled keep question: they do not certify a successful startup.
Current design assumption corrected: ordinary mulligans are after GAME_STARTED,
not before it. No remaining inventory-scope defect was established.

Gaps are assigned to F3-E2-T1-ST1/ST2/ST3, F3-E3-T1-ST1/ST2/ST3 and
F3-E4-T1-ST1/ST2/ST3; these contracts precede implementation. The existing
OptionalDraw repair is F4-E1-T2 Complete; adjacent RepeatDraw/DrawAi audit is
F4-E1-T3 Planned, and the existing London PR review/backport is F4-E1-T4 Planned
before affected baselines. F4-E1-T1 charter remains a separate design candidate.
Next selected design is F3-E2-T1, preserving the five-feature order and the
initial F2 contract's narrow completion. No learner, campaign or deferred
optimization is activated by closing this source inventory.
