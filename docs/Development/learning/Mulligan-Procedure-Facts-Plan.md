# F3-E4-T4-ST4: forced/final scalar procedure facts

**Selected / In progress**, following completed ST3. Contribution: distinguish
actual no-ask procedure branches and finalization facts from native AI choices.
Depends on the [wire contract](Mulligan-Wire-Implementation-Contract.md), existing
ForcedKeep context and strict procedure consumer. No new schema, budget, public
identity, policy change, model input or outcome authority.

## Deliverable and boundaries

In MulliganService's existing false canMulligan branch, emit ForcedKeep from
already-held procedure fields before the existing game-over check/keep call.
Do not repeat canMulligan, ask a controller, query tuck count or manufacture a
keep request. It is selection of the forced branch, not successful keep.
Recording-off and standalone rules do not acquire provenance. Native and
observer exception behavior follows the existing typed observation seam.

Collector emits AI_MULLIGAN_PROCEDURE with exactly the existing protocol's
FORCED_KEEP_SELECTED or FINAL_HAND_FACT payload. Forced facts use the borrowed
effective built-in procedure and known original-game participants, without
retaining rule/player/context. Final facts mirror only the actual event's
PlayerView ID and handSize, including non-AI participants; no current hand,
cards/names, mulligan total, callback parent or completed startup is inferred.

Bind scalar publication to the original enabled recording permission at the
successfully written GAME_STARTED mapping. No-start, copy, unknown participant,
closed/failed collector and closed/restored old permission cannot publish facts.
Keep only detached known-start participant IDs, no new engine registry/history.
Control-specific AI admission does not apply to these public procedure facts.

Preserve privileged full STARTING_HAND_FINALIZED unchanged and write it before
the mirror. For decisions-only output, bypass that full handler and its live-hand
walk, then write only the scalar mirror. Both sinks receive the same detached
fact/index; no rules event or EventBus replay. Actual post-outcome position stays
visible; finalization after cancellation does not prove Play or a reward.
Forced/final records enter neither callback nor choiceEvidence ledgers; their
counts mean observed records only. Writer failure remains visible and retires
capture through existing collector health/close behavior.

## Behavior acceptance and review

Test the actual service's short circuit and original getter/ask counts,
Houston forced branch before its independent bottom, mixed Original no-ask,
exhausted/zero-hand rules, forced selection followed by cancellation or native
keep error, off/no-provenance and observer Runtime/Error behavior. Update prior
ingress assertions to include newly real forced facts without weakening their
request/close tests.

Test the actual collector with full/filtered/each-only streams, known non-AI
participants, final event scalar deliberately different from current hand,
decisions-only hand lookup that throws if touched, original event once/order,
post-outcome, permission restoration, unknown/copy/no-start and failed writes.
Use existing strict exports/old-header refusal and pairwise artifact comparisons.
Pin clean-source module examples and seeded games, compare original native event
order to ST3 controls. Review/fix demonstrated current or prior bugs first.

Initial limitations: no opportunity denominator, whole-procedure transaction,
cross-question lineage, natural rare-branch completeness or learning readiness.
T5 owns the final all-rule/rare/resource/lifetime manifest and epic exit review;
T6/F2/F4/F5 retain their prior broader scopes.
