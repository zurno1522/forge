# F3-E1-T2-ST1: combat callback and mutation inventory

Source baseline: `66d2a0a5ff2`. **Complete (scoped), design/source inventory only.**
[Source manifest](../assessments/F3-E1-T2/combat-sources.json) pins the inspected
files/methods. ST5 supplements the original ST1 inventory with the native parallel-worker path.
No combat recording, schema, legal-action mask or runtime result
is delivered here. Reactive/mulligan and shared closure/export inventory remain
F3-E1-T2-ST2/ST3/ST4; the parent task is not complete yet.

## Actual entries and branch classifications

| Entry / native path | Actual question and mutation | Classification / what must remain distinct |
| --- | --- | --- |
| PlayerControllerAi.declareAttackers → AiController.declareAttackers | Received attacker and mutable Combat. May declare an empty or multi-defender mapping. | Composite operation, not an offered list or a sequence of independent creature picks. Actual controller's player and affected attacker may differ. |
| Attack override | A supplied attackOverride is consumed once, legality-checked per edge and added to Combat, then returns before normal heuristic/cost/repair path. | Simulation/search application; not a fresh real-game policy decision. A real/copy guard is necessary, but a controller method name alone does not prove origin. |
| Normal attack heuristic | AiAttackController is created before the outer armed region. declareAttackers chooses defenders/requirements/attacks and may use RNG; banding reinforcement mutates the same Combat afterward. | Internal planning and successive assignment stages. Helpers also run for predicted or virtual combat outside the engine declaration. Do not globally wrap the helper and label all calls committed choices. |
| Parallel forced-attack work | For !nextTurn, a daemon pool checks each possible attacker under withDeadline. Expiry is caught in the worker and returns zero; timed invokeAll results are currently ignored. Interruption restores the interrupt flag. finally closes combatClosed under the Combat monitor, then shutdownNow; workers check that fence before adding/removing attack edges. | Worker return zero is not a policy pass or proof all work completed. Outer return/expiry alone cannot certify worker completion. Observe aggregate facts after the join/fence on the engine thread; never install choice capture inside worker mutation locks or retain a root frame in tasks. |
| Attack search refinement | Existing heuristic mapping is copied; conditional real own-attack Flat Monte Carlo may replace all attackers when rollout evidence changes the set. Shared-team attacks disable this replacement. | Search recommendation/application after a heuristic baseline, not another original offered legal set. Preserve actual rollout/fallback distinctions. |
| Attack expiry and native repair | Deadline expiry keeps partial work. Outside the deadline, attack-cost feasibility removes own attackers; illegal declaration removes/replaces only that player's part, uses one legal fallback mapping and may call the heuristic again. | Partial recommendation, cost filter and repair/retry. The fallback mapping is not an exhaustive domain. Teammate edges must remain owned by their declarer. |
| PhaseHandler attack continuation | Engine can retry declaration; removes absent combatants, taps candidates, requests exert/enlist choices, pays actual attack costs, removes failed payers, restores taps/retries and finally fires GameEventAttackersDeclared. | Controller return is not engine commitment. Feasibility filtering is not actual payment. Preserve declaration-attempt versus later final facts without moving the event. |
| PlayerControllerAi.exertAttackers / enlistAttackers | Native batch subsets from supplied attackers; exert uses current attack aggression, enlist separately computes available positive-power payment creatures and returns a sorted/truncated subset. | Additional subordinate attack-cost choices omitted from the original baseline table. Batch result is not a payment fact or an enumerated domain; empty supplied lists bypass these callbacks. |
| PlayerControllerAi.declareBlockers → AiController.declareBlockersFor | Received defender and mutable Combat; actual deciding player can differ. Native block controller works for the chooser's benefit when declaring for someone else. | Composite assignment; chooser, affected defender and turn player need separate roles. Delegated/team views are unsupported in the proposed first scope. |
| Normal block assignment | assignBlockers may return early, clears/rebuilds assignments and runs heuristic stages; direct additional/given virtual-blocker/attacker variants reuse it for predictions. | Planning mutations and partial progress. Do not record all shared-helper calls as real selections or invent a per-blocker alternative list. |
| Block deadline completion | Expiry disarms the limit, keeps prior assignments, adds required/greedy lethal-prevention blocks and removes illegal own blocks outside the deadline. | Timeout completion/repair, not uninterrupted policy output. A constructor failure must retain native begin/arm/end cleanup behavior. |
| Block controller/engine continuation | Outer controller can undo invalid own team blocks. PhaseHandler can repeat a combined team declaration, pay block costs, remove failed/illegal assignments to a fixed point, then emit GameEventBlockersDeclared per defender. | Native result, team repair, cost repair and committed fact are separate. Empty blocks and no callback due to cannot-block/replacement are different. |
| CamouflageEffect → declareBlockers | AI first assigns a normal baseline; effect removes those assignments and later randomizes/reconstructs blocker piles. PhaseHandler can instead skip its ordinary callback after replacement. | Same controller method has an effect-resolution caller. It cannot be classified by phase or controller method alone, nor can later randomized piles be called the original recommendation. |
| orderBlockers | Callback only with multiple blockers and legacy ordering enabled. Helper sorts the received collection and returns a new concatenated order; Combat stores it. | Genuine permutation request with before-call mutation boundary; snapshot the offered order before sorting. Size≤1/nonlegacy fast paths are applications without this callback. |
| orderBlocker | Incremental insertion for a newly blocking card when an old order exists and legacy ordering is enabled. Old relative order must remain fixed. | Distinct insertion question omitted from the initial table. No old order means direct application; nonlegacy appends directly. Cannot flatten this into a new unrestricted permutation. |
| orderAttackers | Multiple attackers blocked by one blocker, legacy ordering only; helper sorts the received collection and returns the preferred order for Combat storage. | Different subject/controller roles from orderBlockers. Size≤1/nonlegacy bypass is not an unobserved selector result to fabricate. |
| assignCombatDamage → distributeAIDamage | Received combatant, opposition, nullable remaining list, damage, nullable defender and overrideOrder. Banding/Defensive Formation can change who assigns; overrides may order copied opponents inside allocation. | Composite allocation operation, not one numeric pick. Caller-supplied role/order flags are required context; turn player/card controller cannot substitute for chooser. |
| Damage map and retries | Attacker allocation may return null to defer shared-blocker trample assignment; Combat moves that attacker to the end and retries. A map's null key means the defending entity's allocation. Other fast paths assign damage without a callback. First/double-strike steps repeat related work. | Null map=defer, null map key=defender, empty map and zero damage are distinct. Do not label a null return failure, declare a retry another independent action or lose strike-step identity. |
| DamageDealEffect → assignCombatDamage | Divide-on-resolution (Master of the Wild Hunt path) passes an LKI source, card recipients, no remaining list/defender and overrideOrder=true; then deals noncombat damage. | Same callback also serves noncombat effect allocation. Needs origin/scope proof; combat phase or allocation-map shape is insufficient. |

## Proposed first coverage boundary

Start with diagnostic own-declaration operations for original uncontrolled native
AI in real ordinary games. Declare decisions for attack/block assignments at the
controller entry, but retain internal application/repair classifications and later
engine facts separately. Shared teams, delegated control, rollout overrides,
virtual/predicted combats and effect-resolution alternatives remain explicit
unsupported cases until their contracts are approved. Do not modify engine
selection, RNG, deadlines, cost processing or event order to make capture easier.

No exponential assignment enumeration is proposed. Supplied pools, current
creatures, one engine legal fallback and searched sets have different coverage.
They may be diagnostics; none automatically gains F2 model-input permission or
becomes a full legal-action mask. Future first-family eligibility can remain
false while faithful diagnostic capture is implemented under its own contract.

Ordering, incremental insertion, allocation and exert/enlist are included in the
inventory, not silently claimed delivered with attack/block declarations. A
supported operation needs a fresh pre-mutation snapshot and truthful own lifetime;
final engine facts cannot reconstruct earlier alternatives or reasons.

## Concrete gaps assigned before implementation

- **F3-E2-T1-ST1 — Caller origin and actor contract:** distinguish phase action,
  effect-resolution reuse, original controller, affected player, team/delegation,
  planning/copy and simulation override. Decide explicit caller metadata and
  permission gates; do not infer an origin from phase, card name or stack shape.
- **F3-E2-T1-ST2 — Staged assignment and commitment:** define whole-operation
  proposal, search replacement, expiry, feasibility/actual costs, repair/retry and
  engine commit associations, including exert/enlist children. Callback return
  cannot certify the final declaration; no fabricated main-phase parent.
- **F3-E2-T1-ST3 — Ordering/allocation result algebra:** separate permutation and
  constrained insertion; preserve received order before mutation, null/defer
  versus null-key defender semantics, strike steps, repeated attempts and direct
  engine bypasses. Define supported versus unavailable domains and joins.

These design subtasks precede any F3-E2 recording implementation. ST4 will attach
shared closure, identity, schema/export and availability requirements; this source
inventory does not allocate a profile, ID scheme or new event type implicitly.

## Acceptance and review

All five originally listed combat methods plus incremental orderBlocker and
exert/enlist entries have explicit classifications and native bypass/caller paths.
Reviewed engine callers through attack/block cost and legality processing,
Camouflage and noncombat damage reuse, helper prediction paths, timeout cleanup,
search replacement and damage defer/retry semantics. Source hashes and method
anchors are checked; local links/hierarchy/whitespace are validated.

No runtime bug was established by this documentation slice. The discovered design
gaps have the owners above; none is implemented prematurely. No unit test or game
was added merely for this source-only inventory. Future module tests must cover
real callback-once/mutation/exception/deadline behavior, predictor/copy bypass,
unsupported actor/origin and actual engine commit/full-filtered ordering.

### ST5 inventory repair: parallel deadline/fence path

F3-E2-T1-ST2 review found the earlier inventory had not explicitly classified
AiAttackController's parallel forced-assignment branch. **F3-E1-T2-ST5** fills
that current/prior-scope gap: inspect task construction, worker withDeadline's
caught expiry/zero return, timed invokeAll, ignored future results, interrupted
wait and combatClosed/shutdown fence. The synchronized fence prevents late
workers from mutating Combat after the engine thread proceeds; observation must
not weaken it or add collector/observer locks inside that monitor.

No native runtime bug is established here. Future timeout semantics are owned by
F3-E2-T1-ST2: distinguish observed outer expiry, worker expiry/cancellation, wait
interruption and unknown completion. If extra outcome evidence is needed, use
bounded primitive counters/native results at their actual production points;
freeze after the native fence without new waits, worker callback emission or
policy/RNG changes. Zero/native return or elapsed duration cannot synthesize a
complete worker outcome. Source-only validation; no new test/game is claimed.
