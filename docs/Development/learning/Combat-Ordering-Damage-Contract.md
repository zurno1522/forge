# F3-E2-T1-ST3: ordering, insertion and damage result contract

**Complete (scoped), design only.** Source baseline `274e8d3800d`;
[receipt](../assessments/F3-E2-T1/ordering-damage-sources.json).
The [inventory](Combat-Boundary-Inventory.md), [origin/actor contract](Combat-Origin-Actor-Contract.md)
and [attempt/commit design](Combat-Assignment-Commit-Contract.md) are dependencies.
No new callback, permission, profile, result wire or implementation is delivered.
ST4 consolidates exact V2 fields/bounds and implementation stories.

## Distinct engine questions and actors

| Native question | Received facts / actual chooser | Result meaning |
| --- | --- | --- |
| orderBlockers | Attacker card and actual blocker collection; Combat asks its attacking player's controller only for multiple blockers with legacy ordering. | Full ordering of the received group; helper sorts the supplied collection before returning its new result. |
| orderAttackers | Blocker card and attackers it blocks; actual blocker controller receives the legacy multiple-attacker request. | Full ordering with different subject/actor roles, not the attacker's decision. |
| orderBlocker | Attacker, newly blocking card and existing old order; attacking player's controller, only when old order exists and legacy ordering is active. | Constrained insertion. Removing the new card from a valid result preserves old relative order. It is not a free new permutation. |
| Attacker damage allocation | Combatant, opposition, nullable remaining attackers, supplied damage, actual defender and overrideOrder; Combat computes assigningPlayer, including banding/Defensive Formation roles. | Map allocation or a defer sentinel; not a simple numeric selection or proof of actual damage. |
| Blocker damage allocation | Blocker, current attackers/alternative recipient group, damage, nullable defender, no remaining list and overrideOrder; banding can change the assigning player. | Allocation to received card recipients and, when supplied, a defender. Do not derive actor from subject controller or side from defender-nullness. |
| Noncombat divide-on-resolution | DamageDealEffect supplies LKI source, card recipients, no remaining/defender and overrideOrder=true. | Noncombat effect allocation despite reusing assignCombatDamage. Explicitly outside initial combat capability; plain legacy behavior remains. |

Subject/card controller, actual chooser, turn player and target/defender remain
separate roles. Original-controller/perspective/copy gates apply per question;
no inherited declaration-role equality proves allocation permission. Delegated/
banding roles require explicit supported input scope or stay unavailable. Raw
received facts never grant another player's hidden knowledge.

## Additive caller witness and original behavior

Use engine-owned final typed ordering and damage request carriers constructed
at the actual Combat call sites. They retain exact received references/scalars,
with no iteration, rule evaluation, copies or validation during construction.
Ordering origin distinguishes full blockers, full attackers and blocker insertion.
Damage origin distinguishes attacker/blocker allocation and includes the actual
first-strike/normal assignment step from the caller, not a guessed phase string.

Distinctly named contextual controller entries delegate to the original virtual
methods for base/non-AI/unknown subclasses. Exact native AI uses one shared native
helper and one source-free observation, following ST1's compatibility pattern.
Validate receiver/game/current Combat, origin, subject and exact supplied collection/
scalar identity before capture; invalid/null metadata must not alter callback,
return object, exception or input mutation. No low-level helper instrumentation.

The same helper orders temporary opposition copies inside damage allocation when
overrideOrder applies. Those internal calls are strategy computations, not new
engine ordering requests. DamageDealEffect retains its plain legacy call until a
separate effect-allocation contract is approved. Legacy-order bypasses and direct
engine damage assignments do not fabricate controller choices.

## Capture before mutation; retain result algebra

For full ordering, snapshot the original received sequence before native sorting.
For insertion, separately snapshot the new card and prior immutable-in-meaning
order. Do not serialize a later mutated list as the original offered order or
rerun the heuristic to recreate it. Preserve aliases/actual return identity for
the engine; only detached observation data can be canonicalized.

When complete/bound, the observed result can be checked as a permutation of the
received multiset, or as one insertion preserving the old relative order. A
partial prefix, stale/foreign/unbound reference, duplicate ambiguity or native
out-of-domain return remains diagnostic with explicit completeness/validation;
never clamp, reorder or substitute a legal result. A semantic invalid return is
not silently rewritten into a successful label. Malformed wire identities/types
remain validation errors; prospective family eligibility is a separate gate.

Current ordering pools/IDs/positions are diagnostic. No new permission to use them
as model features or to treat an observed ordering as an exhaustive legal-action
mask follows. Insertion's prior order is a genuine received constraint; offered
pool iteration/tie order must not become a hidden identity feature implicitly.

For damage allocation use an explicit tagged diagnostic result:

- **DEFER:** native map is null. In the attacker loop this defers shared-blocker
  trample assignment and requeues the attacker. It is not failure, empty map,
  zero allocation or permission to fabricate an applied result.
- **MAP:** native map is non-null, including an empty map. Each captured entry
  has a typed CARD recipient or DEFENDER recipient plus the exact amount. The
  native null map key is DEFENDER, distinct from a missing/unresolved card.
- **UNAVAILABLE:** observer cannot represent/capture the native result under its
  scope/budget/closure. This is capture missingness, not a native null/DEFER return.

DEFENDER binds only to the actual received defender (player, planeswalker/battle
or other allowed entity), not a guessed defending player. Null defender with a
native null-key entry is an unresolved/invalid semantic role, not a fabricated
recipient. Nullable remaining input differs from an explicitly empty list.
Map iteration order is not an ordering choice. Preserve observed zero/negative/
otherwise invalid amounts as diagnostic facts when representable; no normalization
or inferred total legality. Complete map coverage is not proved by a captured
prefix sum matching damage. Future teacher/input eligibility refuses unsupported
or invalid cases; this inventory cannot add engine legality checks.

## Application, retry and damage outcome

One actual callback has one choice identity and native terminal. Requeueing can
invoke another callback; first/double-strike steps can also invoke related work.
Carry explicit caller step/origin and actual application/defer facts. Only an
engine-provided retry/batch witness can join attempts; card-ID/phase equality does
not establish it. Without that witness, report observed invocations and unknown
unique-action grouping rather than double-counting them as independent whole
combat decisions. DEFER is never an applied allocation label.

Combat consumes a returned map/order afterward. Reuse ST2's transient emission
context for explicit applied/deferred/failed/closed evidence where supported,
without live request objects on EventBus payloads or a new global registry.
Observation cannot change the engine's requeue order, allocation map or direct
fast paths. Capturing a map does not prove application; application does not
prove dealt damage after prevention/replacement or an eventual life delta.
No reward, winner or action-success label is inferred. Source-free parent/action
associations must remain actual; internal helper ordering is not a fake child.

## Bounds, closure and required tests

Snapshot traversal is bounded under the original owner's admitted work permit;
partial/unavailable request and result have independent explicit reasons. Never
traverse an unadmitted/unsupported/closed or foreign collection for completeness,
retain engine objects in payloads, hold collector locks across native computation,
or continue late reads after retirement. Exact limits/charges/row fields are ST4;
this document does not silently allocate a profile or raise a budget.

Future tests must run real Combat/controller/helper/consumer units for legacy
multiple versus size≤1/nonlegacy bypass, input sorting and original-list freeze,
new-blocker constrained insertion, subject/chooser role changes, copied/effect
bypass, first/normal steps, shared-blocker defer/retry, null-key defender, empty/
zero/invalid/partial results, native exceptions and source/close failures. Verify
exact callback/return identity, no added helper choices, no native result repair,
full/filtered/source-width compatibility and unchanged engine ordering/RNG.

Reviewed all relevant native callers/helpers and immediate application semantics,
with source hashes/anchors, local links/hierarchy and whitespace checks. No
runtime test/game is claimed for this documentation-only slice. No remaining ST3
result-algebra design defect was established. The exact wire/procedure/worker/
budget consolidation remains ST4; parent combat design is not implementation.
