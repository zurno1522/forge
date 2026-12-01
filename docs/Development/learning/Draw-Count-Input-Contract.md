# F2-E1-T2: Permitted inputs for a self draw-count request

**Status: Complete (scoped), design only.** Parent: [F2-E1](Feature-2-Training-Contract.md#f2-e1-permitted-observations-perspective-and-timing).
Working family: conditional self up-to draw count from the
[F2-E3-T1 audit](Training-Contract-Audit.md). The user's continuation selects this
scope for design, not a pilot/objective or a claim of useful learning performance.
Source baseline: `b805d0a001edd761a105a6e2542530363c8e5601`.
The subsequent [request-only scope decision](Draw-Count-Request-Scope-Decision.md)
revises effect/applicability guarantees, without adding permitted fields or
loosening perspective/timing/missingness. The contract describes one current
native request, not every possible consequence of its draw operation.
The later [interface/wire contract](Draw-Count-Interface-Version-Contract.md#v31-separate-effective-chooser-hand-limit)
places this hand limit in a separate chooser-only V31 component after V30
native request support. [V30 is implemented](../Simulation-Native-Draw-Request-Input.md);
[V31 hand-limit capture/reader is implemented](../Simulation-Chooser-Hand-Limit-Input.md);
scoped family eligibility remains F2-E4-T3.

## Boundary and permission

Freeze one detached chooser view at `CONTROLLER_NUMBER_RANGE`,
`BEFORE_SELECTOR`, `RULES_STATE`, after native confirmation and draw-limit
calculation and before the existing number callback. Use the actual original
AI chooser, never the source controller, activator, main-phase parent or future
draw recipient inferred by name. Normal post-start resolution and an exact
same-entry request witness are required. F2-E2-T2 specifies that witness's semantics;
this document specifies observation permissions, not how to infer a family.

Only values authorized at this boundary can be features. A complete, valid
future family example requires this allowlist plus the semantic/domain and
eligibility contracts. V30 implements the typed native witness and V31 the hand-limit input; scoped
family validation/export is now [implemented](../Simulation-Draw-Count-Family-Export.md). Keep all existing exports `trainingReady=false`.

## Feature allowlist

This is a logical projection specification, not a new wire schema. Each feature
must be copied from its own frozen permitted component. No arbitrary JSON
flattening of the record, `policy`, request diagnostics or trace is allowed.

| Logical input | Permission, representation and missingness | Source / delivery gap |
| --- | --- | --- |
| Turn and phase | Existing policy turn integer and phase enum, with UNESTABLISHED retained as unknown. The initial family excludes an unestablished resolution phase. | [AiInputContext.Capture.build](../../../forge-ai/src/main/java/forge/ai/AiInputContext.java). |
| Chooser / turn-player relations | Local player references identify relationships within this view only. Do not encode raw ID, local-reference suffix, array position or a persistent participant identity as a numerical feature. Missing chooser/turn-player proof rejects the initial family. | Existing policy chooser/turnPlayer and current player bindings; F2-E4-T2 specifies validation. |
| Current players | For represented current players: life, handCount and libraryCount. These are current totals, not identities/order within hidden zones or original deck composition. Require all current players within the existing capture bound. | Existing `policy.players`; no new hidden-card reads. |
| Floating mana | Existing per-player floatingManaColors, treated as a multiset of colors rather than an ordered payment plan. Unknown/truncated required context fails initial eligibility. No spending/restriction semantics inferred. | Existing bounded mana projection; not a mana-source domain grant. |
| Chooser hand limit | Required tagged value: `LIMITED(maximum:int32)` or `UNLIMITED`. Finite signed values are preserved, including negative values; never clamp to zero or default seven. Missing is unavailable, distinct from unlimited. | **Implemented in V31.** [Player.getMaxHandSize / isUnlimitedHandSize](../../../forge-game/src/main/java/forge/game/player/Player.java); [PlayerView](../../../forge-game/src/main/java/forge/game/player/PlayerView.java) exposes both values. Owned by F2-E1-T3. |
| Current card presentations | Existing policy.cards fields only: owner/controller local relations, zone, tapped, faceDown, identityKnown, nullable name, current types/manaCost, nullable power/toughness and counters. Do not infer an unseen identity from a face-down presentation or a null field. | Existing `permittedCard` requires chooser visibility; private/opponent/library identities are not granted by this family. Current card data does not include a complete rule/keyword/ability description. |
| Card collections | Treat permitted presentations as a multiset with local relational references. Preserve multiplicity; do not break indistinguishable-card ties using IDs, engine iteration order, private library/hand positions or diagnostic bindings. References cannot carry memory across views. | Existing capture canonicalizes hidden-order presentations; the family encoder must not turn collection offsets into hidden ordering features. Broader durable knowledge remains outside this design. |
| Public active root stack | Existing policy.stack entries in their declared top-first order, kind/controller/source, public rootX and root target/dividedAmount fields, plus resolving/isResolving metadata. Only already proved local associations may be used. | Existing bounded root stack projection. A root target list is not a subability graph. Required unresolved/truncated stack or operation association rejects the initial family. |
| Current numeric request | Exact received minimum/maximum, plus typed native draw-request meaning and affected-chooser role when supplied by V30. A wrapper/subability request need not equal the public stack root. | V3+ already permits scalar range values; V1–V29 lack a draw caller witness; V30 supplies the typed native witness. F2-E2-T2 / F2-E3-T2 own semantics/implementation; no complete effect-graph proof is required. |

Permission to use a presentation does not establish that it contains every
strategically relevant characteristic. Names do not authorize looking up
privileged runtime state or treating a static card catalog as the actual effect
graph. A later model encoding or permitted public card-text vocabulary is F5
work against an explicit versioned contract, not an implicit feature expansion.

### Hand-limit meaning and capture design

[StaticAbilityContinuous](../../../forge-game/src/main/java/forge/game/staticability/StaticAbilityContinuous.java)
can set the unlimited flag without replacing the stored integer maximum.
Therefore two players with the same numeric getter can have different effective
limits. Read the unlimited flag at the same original game-thread entry: if true,
emit UNLIMITED and no numeric feature; otherwise emit the exact numeric maximum.
Do not recalculate continuous effects, inspect the effect's hidden source, or
use the display/localized string. Native scalar getters expose the current
player rule property, not permission to serialize their derivation.

The old numeric getter may remain diagnostic when unlimited; it is not an
effective model limit. Native OptionalDraw currently reads the numeric getter
without consulting the unlimited flag. This design preserves that callback's
behavior; it does not choose imitation, repair the heuristic, or make a native
return an optimal action. Distinct unlimited/finite inputs are still required
to describe the rules truthfully.

Freeze a detached tagged value within existing optional-input failure isolation.
Disabled/copy/closed/unsupported admission must not add getter work. Charge new
capture work under the unchanged budget rather than increasing it. A read error,
cancellation or missing supported component makes the family input unavailable;
it must not alter the original callback/result/exception or produce a late view.
F2-E3-T2/F2-E4-T2 must settle versioned component placement before capture is
implemented; do not add an optional unversioned key to V29.

## Excluded features and knowledge

Exclude `diagnostics`, raw game/card/ability/decision/action/choice IDs, event
indices/timestamps/elapsed time, profile/admission counters/seeds as strategy
features, original heuristic pools and their membership/order, AILogic, raw
scripts/parameter maps/localized prompts, selected values/domainMatch,
execution/resolution returns, deck manifests, game outcomes and future trace.
Versions/censoring/omissions are eligibility metadata, not a route to hidden
features. Inference budget and policy identity are adapter metadata.

Exclude `disclosedFacts` and historical/previous-view joins from this initial
feature projection. This avoids silently claiming durable identity or perfect
recall. Direct current public facts can still appear through the existing
current-card projection. Other receivedParameters kinds or unrelated callback
roles cannot be substituted for the approved draw-request witness.

The action range may exceed libraryCount: replacements or alternate game-loss
rules can change what a requested draw does. Do not cap it by library size,
hand size, heuristic return, or a guessed risk threshold. Domain permission is
separate from feature permission and strategic advice.

## Availability, perspective and timing

Initial eligibility conservatively requires a supported own-entry context with
status CAPTURED, no recorded omissions and complete required components,
including the new hand-limit meaning and typed semantics. This is a necessary
gate, not proof of complete Magic knowledge. Missing components stay unavailable;
unknown does not become zero, empty, false, unlimited or seven.

Reject planning/copy, controlled/replacement-controller, delegated or unsupported
team perspectives; hidden source/operation proof; unestablished or stale entry;
and any required association that depends on a later reveal. No parent context
can repair a child. A resolution choice with no parent decision/action can pass
its own future contract; a parent does not grant new permission.

The same permitted input/request must produce the same support decision when
hidden library identities/order, opponent hand identities or diagnostic IDs
change. In particular, a support predicate must not inspect hidden effects and
advertise their presence through fallback. E2's semantic design must respect
this invariant. The request-only design neither proves nor requires absence of
replacements; it requires proof of the native caller and actual request instead.

## Acceptance examples and implementation tests

These are design cases. No new producer or tests are delivered by this task.

| Case | Required behavior |
| --- | --- |
| Finite maximum 7, hand count 5 | Represent LIMITED(7) and handCount 5 independently. The range remains exactly the received range. |
| Unlimited true, stored numeric maximum 7 versus 19 | Both project UNLIMITED, with no numeric limit feature; changing the inactive stored number cannot alter the projection. |
| Finite maximum -2 | Preserve LIMITED(-2); do not normalize an engine rule property. Eligibility does not invent a minimum hand limit. |
| Missing/failed flag or finite getter | Input unavailable, not a finite seven or UNLIMITED. Original callback still runs once. |
| Mutation after entry | Earlier hand-limit/card/request values remain frozen. No snapshot from after selection. |
| Equal hidden worlds | Hidden permutations and equal-presentation card IDs cannot alter features or family availability. Authorized public count/limit changes can. |
| Truncation/partial view | Reject initial family eligibility, retain diagnostics and missingness. No hidden-zone prefix or later manifest backfill. |
| Unsupported chooser/copy/closed path | No new permission or additional capture getters; original behavior and exception identity persist. |

F2-E1-T3's future tests must exercise the actual capture boundary, tagged-value
semantics, work accounting/failure isolation and consumer version refusal.
Avoid a test that merely constructs the proposed JSON and checks itself.

## Review, ownership and completion

Source review establishes permission for current player rule properties via
Player/PlayerView, and shows why the numeric getter alone is insufficient.
Existing V29 inputs are reused under their original bounds. Documentation
validation covers local links/anchors, stable hierarchy IDs and whitespace;
no new full game, runtime test result, benchmark or readiness claim is made.

Current-item review resolved unlimited-versus-inactive-integer ambiguity, hidden
collection order, feature/metadata separation and unchanged domain bounds.
**F2-E1-T3** owns the concrete missing hand-limit capture after version placement
is specified. **F2-E2-T2** specifies the revised native request semantics;
**F2-E4-T2** owns initial eligibility and compatibility; **F2-E3-T2** owns the
typed domain witness/binding. Other history or broader semantic features need
their own selected designs. This task's input specification is complete; no
strategic-sufficiency or production-family certification is implied.
