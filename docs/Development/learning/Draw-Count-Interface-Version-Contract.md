# F2-E3-T2-ST1: Typed draw-request interface and version contract

**Status: Complete (scoped), design only.** Parent: [F2-E3-T2](Feature-2-Training-Contract.md).
Audited source revision: `ee454b0ec5abd93ddd88f4ae382ea0bca3be3658`.
The [source receipt](../assessments/F2-E3-T2-ST1/source-inventory.json) pins the
inspected files and documentation-only validation scope.
This specifies the next implementation slices for
[DRAW_COUNT_REQUEST_V1](Draw-Count-Request-Scope-Decision.md), the
[permitted input contract](Draw-Count-Input-Contract.md) and
[eligibility rules](Draw-Count-Eligibility.md). No runtime fields, API, profile,
derived artifact or certification are implemented by this document. Subsequent
[V30 ST2/ST3 implementation](../Simulation-Native-Draw-Request-Input.md) now emits
and reads the typed request; [V31 hand-limit capture/reader](../Simulation-Chooser-Hand-Limit-Input.md)
is also implemented. Derived family artifacts remain F2-E4-T3.

## Decisions and ownership

| Concern | Selected design | Primary implementation owner |
| --- | --- | --- |
| Engine-to-controller metadata | Add an engine-owned final NumberChoiceContext and a distinctly named chooseNumberWithContext method. Base implementation delegates to the original plain virtual chooseNumber. | F2-E3-T2-ST2 |
| Native AI selection | Share the current plain selector path without nesting two recording wrappers. Initially support typed capture on the exact native PlayerControllerAi class; preserve subclasses through original virtual dispatch. | F2-E3-T2-ST2 |
| Typed request wire | Reuse the existing receivedParameters component with new DRAW_COUNT_REQUEST kind; retain generic NUMBER_RANGE prompt and existing choice lifecycle/result. Planned next profile V30. | Producer: F2-E3-T2-ST2; consumer compatibility: F2-E3-T2-ST3 |
| Effective hand limit | Separate chooser-only component, outside players and request parameters, with tagged LIMITED/UNLIMITED semantics. Planned subsequent profile V31. | F2-E1-T3 |
| Family dataset | Optional derived request dataset/rejection ledger, separately versioned and explicitly requested. General diagnostic exports/readiness retain their meanings. | F2-E4-T3 |

Profile numbers 30 and 31 were **planned allocations** after the V29 baseline. They
were not emitted at design delivery. V30 is now implemented by ST2/ST3; V31
is now implemented by F2-E1-T3. Recheck future allocations before implementation; if another
selected change consumes them, update this contract/consumer tests rather than
reuse a number for different semantics. No unrelated schema or budget change is
included. Choice schema, action/decision IDs, lifecycle and engine ordering stay
unchanged.

## Engine carrier and controller seam

Add the following engine-owned types/signature under forge-game; names are the
specified API design, subsequently implemented by ST2:

```java
public record NumberChoiceContext(Origin origin, SpellAbility ability,
        Player chooser, int minimum, int maximum) {
    public enum Origin { DRAW_UPTO }
}

public int chooseNumberWithContext(SpellAbility sa, String title,
        int min, int max, NumberChoiceContext context) {
    return chooseNumber(sa, title, min, max);
}
```

Put the carrier in `forge.game.player`, beside the existing
[ZoneChangeSelectionRequest](../../../forge-game/src/main/java/forge/game/player/ZoneChangeSelectionRequest.java).
Construction retains only received arguments, with no getters, validation,
script parsing, policy computation or collections. Final record/enum accessors
are bounded. The carrier lives only for this invocation; published payloads
contain detached values. Do not cache it on the game/controller or add a
ThreadLocal, ambient effect lookup, new ID allocator or engine-to-forge-ai import.

Only the audited up-to numeric site in
[DrawEffect.resolve](../../../forge-game/src/main/java/forge/game/ability/effects/DrawEffect.java)
constructs DRAW_UPTO metadata, after original confirmation/limit/nonpositive
guards. Replace its final controller call with the distinctly named contextual
entry, passing the same executing ability, title, zero, adjusted maximum and
actual drawer. The original default path still invokes the same plain selector
once. Do not move confirmation, limit calculation, title construction, controller
lookup or drawing across the existing choice boundary.

Origin DRAW_UPTO has fixed documented semantics: requested number of card draws,
after native confirmation and native draw-limit adjustment. Do not add redundant
confirmation/absence-of-replacements boolean claims. A future origin needs its
own audit, permission/version rules and tests; the enum is not blanket permission.
The public carrier is not a cryptographic proof. Validity relies on the audited
producer/source capability and exact argument checks, not a payload's assertion.

### Preserve overload dispatch and subclasses

The [base controller](../../../forge-game/src/main/java/forge/game/player/PlayerController.java)
and human/test/custom controllers inherit the default contextual method. Its
ordinary virtual call preserves any override of the original plain selector.
The distinct name avoids ambiguity with the existing nullable Map overload.

The [AI controller](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java)
currently routes its plain overload through brains.chooseNumber; its map
overload routes through SpellApiToAi. Keep those paths separate. Refactor the
native plain path into a shared private implementation that accepts optional
typed metadata; both the old plain method and the exact native contextual method
use it. The callback remains the original brains.chooseNumber call.

The native contextual method must not call the old recording method inside
another recorder: that would emit two lifecycles and distort source accounting.
It invokes one recorder/helper and one original policy callback. Neither the
map nor discrete-number overload changes.

For an AI subclass (`getClass() != PlayerControllerAi.class`), the contextual
override delegates to the original virtual plain chooseNumber instead. This
preserves unknown overrides without reflection or a new ambient suppression
scope. Such a subclass does **not** claim DRAW_COUNT_REQUEST metadata through
this path; it may retain generic diagnostic recording if its old method does so.
Typed subclass coverage is explicitly unsupported, not a missing native callback
or a reason to bypass the override. Revisit separately if a real supported
subclass is needed. Do not add behavior based on class names to model features.

Null/unknown/mismatched metadata must never change the native returned value or
throw a new gameplay validation error. Null metadata delegates to ordinary
generic recording. Known non-null but invalid metadata produces an unsupported
parameter receipt on the native path. It must not become NONE or typed proof.
Unexpected observation failures use existing visible observation-failure handling.

## Same-entry witness checks

Inside admitted observation work, require the exact native carrier type,
DRAW_UPTO origin, executing ability object equal to the method argument, drawer
object equal to the original controller's actual player, same active game and
current controller ownership, and exact original minimum/maximum agreement.
Require minimum 0 and positive signed-int32 maximum for a COMPLETE draw receipt.
Do not compare executing ability identity to the public resolving root: native
wrappers/subabilities legitimately differ.

The new carrier matches received arguments; it is **not a freshness token**.
Two legitimate repeated calls may have identical ability/player/bounds. A reader
cannot detect an unaudited caller forging or reusing equivalent metadata from
those values alone. The audited producer creates it at each native seam and
retains it only through the synchronous call. Existing choice lifecycle IDs
separate published invocations. F5-E2 must later bind asynchronous inference
results to a live request; do not invent that mechanism or claim its protection
from this carrier. Closed/foreign/mismatched evidence can be refused where the
current ownership/lifetime checks actually prove the mismatch.

Retain existing hidden/off/copy/closed/interrupted/unsupported-perspective
bypasses before inspecting metadata or allocating capture state. A malformed
carrier is not authority to evaluate unknown scripts/objects or hidden effects.
Receipt construction stays in the existing optional observation isolation;
there is no additional policy invocation or legality probe.

Distinguish record admission from input-view admission: diagnostic options are
normally built before the input budget/hash ticket. A bounded original-chooser/
perspective precheck for the new typed receipt must therefore precede its extra
carrier reads, reusing the existing ownership/perspective rules without issuing
a second ticket or allocating capture state. Refused typed evidence uses the
unsupported parameter receipt while the original callback/generic facts remain.
Hand-limit getters run only inside admitted input capture. Do not assume that
being inside the existing options supplier already proves input admission.

The model projection additionally requires rules-state BEFORE_SELECTOR entry,
the owning choice's RESOLUTION stage and actual public resolving-stack state.
Planning/native no-stack calls can retain truthful diagnostics but do not gain
this initial model permission. If a projection cannot satisfy these conditions,
use PARAMETERS/UNSUPPORTED or UNRESOLVED_BINDING, retain the original callback
and keep eligibility false. Other planning parameter kinds retain their existing
permissions. Do not automatically whitelist the new kind at every numeric/entity
boundary.

## V30: received draw-request parameters

Reuse [AiReceivedParameters](../../../forge-ai/src/main/java/forge/ai/AiReceivedParameters.java)
and its temporary exact-role carrier. A successful native request replaces that
plain callback's previous NONE receipt with this specific received shape. It is
not parsed from the old parameter map. Generic old plain/map calls retain their
existing receipts; titles/API/name matches never create DRAW_COUNT_REQUEST.

Illustrative fragments, **not complete messages or current output**:

```json
{
  "callbackParameters": {
    "schemaVersion": 1,
    "coverage": "COMPLETE",
    "kind": "DRAW_COUNT_REQUEST",
    "values": {"drawer": {"type": "PLAYER", "id": 1}, "minimum": 0, "maximum": 3},
    "reason": null
  }
}
```

This stays under the existing diagnostic `options.callbackParameters`; its
schema remains 1 because the declared new kind/profile defines the extension.
The existing unsupported receipt remains exact (`kind:null`, `values:null`,
reason UNSUPPORTED). No foreign/mismatched identity is published as successful
proof. Original options coverage OBSERVED_RANGE and raw range values remain.

```json
{
  "schemaVersion": 30,
  "profile": "PERMITTED_CHOICE_VIEW_V30",
  "coverage": {"receivedParameters": "RECEIVED_CALLBACK_PARAMETERS_V1"},
  "policy": {
    "receivedParameters": {"kind": "DRAW_COUNT_REQUEST", "drawer": "p1", "minimum": 0, "maximum": 3},
    "prompt": {"kind": "NUMBER_RANGE", "minimum": 0, "maximum": 3}
  }
}
```

The diagnostic drawer ID is a join only. The policy drawer must bind the exact
represented current player and equal policy.chooser. Require the projected,
diagnostic and original range values to agree. No new source/ability/action IDs
are added. Existing selection `{value, optionIndex:null, domainMatch}` and
STARTED/COMPLETED/DECLINED/ERROR behavior are unchanged; actual invalid returns
are retained, never clamped into labels.

Advance all producer context envelopes to V30, including hidden/unavailable and
unrelated boundaries, so the version does not reveal a hidden family. Reuse
coverage.receivedParameters and existing PARAMETERS omissions: no new top-level
policy/coverage key, source-accounting slot or entry boundary is needed in V30.
Projection uses the existing parameter work unit plus one per three fields
(four units for a fully projected request); no integer-domain enumeration.
No budget increase or admission/RNG change is authorized.

The current [Python parameter reader](../../../tools/decision-records/received_parameters.py)
must add exact DRAW_COUNT_REQUEST shape/role/scalar rules and minimum profile 30.
Update [choice_events](../../../tools/decision-records/choice_events.py) to permit
it only at NUMBER_SELECTION/CONTROLLER_NUMBER_RANGE with own entry, original
bounds and correct actor. The [context validator](../../../tools/decision-records/input_context.py)
must enforce rules basis and public stack resolution; the owning choice checks
stage/timing. Diagnostic receipts can be COMPLETE without an available policy
projection; no diagnostic-to-feature fallback is allowed.

Update the new kind's refusal handling in received_parameters.arguments as well:
its current COMPLETE-receipt logic recognizes unresolved roles, not this new
permission refusal. For V30+ DRAW_COUNT_REQUEST only, accept a null parameter
projection with PARAMETERS/UNSUPPORTED when the owning rules/stage/resolution
checks demonstrate the explicit refusal above. Do not widen that exception to
other kinds or accept a refusal reason without its matching condition. Test
planning/nonresolution diagnostics separately from permitted resolution input.

## V31: separate effective chooser hand limit

F2-E1-T3 subsequently extends the inherited V30 envelope with exactly:

```text
coverage.chooserHandLimit:
  CURRENT_CHOOSER_HAND_LIMIT_V1 | UNSUPPORTED | UNAVAILABLE
policy.chooserHandLimit:
  {kind: LIMITED, maximum: signed-int32}
  | {kind: UNLIMITED, maximum: null}
  | null
```

The key is required in present V31 policies, absent in V1–V30; whole unavailable
contexts still have policy:null. Unrelated/unsupported boundaries have null and
UNSUPPORTED, not a default seven or unlimited. Whole unavailable contexts have
UNAVAILABLE. The projection is scoped to the admitted native draw-request entry,
not every player or every context. It adds no field to policy.players and does
not duplicate request parameters.

Read isUnlimitedHandSize once; if true, do not read/publish the inactive numeric
maximum. Otherwise capture getMaxHandSize exactly, including finite negative
values. Charge one component unit, one flag unit, and one finite-value unit when
needed (two or three units). A known required component refusal uses HAND_LIMIT
omission with an existing declared reason; unexpected getter failure remains
visible and uses existing whole-context CAPTURE_FAILED isolation. Budget or
closure failure follows existing whole-context refusal, with no late snapshot.
Do not expose a partial finite tag without its value or recalculate effects.

All envelopes advance to V31; new readers validate exact shapes, coverage/null
agreement, same-entry permissions and inheritance of V30 request semantics.
V30 typed requests remain useful diagnostics but cannot satisfy the full
hand-limit-dependent family input contract. Neither V30 nor V31 alone certifies
the family or changes general trainingReady=false.

## Reader migration and optional derived output

Ship/read-test support before producing each new profile. Old readers must
reject V30/V31 rather than silently discard unknown permission/shape fields.
New readers preserve V1–V29 bytes/unknowns and cannot insert new keys or infer a
native witness/hand limit into old contexts. Adding the context profile to the
registry does not certify a family tuple.

Default general diagnostic artifacts and their readiness meanings are unchanged.
For F2-E4-T3, select an explicit export option `--family draw-count-request-v1`
which adds `draw-count-requests.jsonl` and `draw-count-manifest.json` only when
requested. Use existing validated spool rows; do not require a full engine log,
replay a game, create an in-memory dataset copy or a persistent database.

The derived JSONL has one row for each retained NUMBER_SELECTION /
CONTROLLER_NUMBER_RANGE lifecycle, including refused examples. Exact row keys:
`drawCountDatasetSchemaVersion` (1), `family` (DRAW_COUNT_REQUEST_V1), `runId`,
`game`, `choiceId`, `sourceEventIndex`, `inputProfile` (string or null),
`inputActionEligible` (boolean), `eligibilityReasons` (ordered string list),
`input` (allowlisted projection or null), and `action` ({value:int32} or null).
The non-null input has exactly existing policy keys `turn`, `phase`, `turnPlayer`,
`chooser`, `players`, `cards`, `stack`, `prompt`, `receivedParameters`, plus V31
`chooserHandLimit`; exclude disclosedFacts and all diagnostics/metadata.
These nested fields retain their declared permission/local-association meanings;
the future model encoder must treat permitted card/mana collections as described
in the input contract, not use index/ID suffixes as scalar features.
Emit input/action only when all gates pass; original invalid values remain in
choices.jsonl. These join keys are excluded from model input. The manifest
declares schema 1, source hashes/producer provenance, capability tuple/validator
version, retained/accepted/refused counts and ordered reason counts. Refusal
reasons follow the eligibility design. No outcome/reward or global ready flag.
Require accepted + refused = retained, one unique example key per retained
lifecycle, empty reasons with non-null input/action for accepted rows, and
nonempty reasons with null input/action for refused rows. Several reasons can
apply to one row, so summed reason counts can exceed refused rows. Preserve
existing integer ID/index widths; only draw amounts have the native int32 bound.

An implemented/certified capability tuple plus V31 inputs is necessary before
any row can be eligible; an absent producer capability remains unsupported.
Certification is release/source/test evidence for the supported tuple, not a
new per-row proof flag or a cryptographic anti-forgery claim. Existing declared
profiles/kind and producer provenance identify the tuple; no new run-global
identity or attestation service is required.
The initial derived capability table names exactly
`(family=DRAW_COUNT_REQUEST_V1, observationProfile=PERMITTED_CHOICE_VIEW_V31,
requestKind=DRAW_COUNT_REQUEST, inputProjection=DRAW_COUNT_INPUT_V1,
eligibility=DRAW_COUNT_ELIGIBILITY_V1)` plus producer provenance. V31 inherits
the V30 request kind's schema-1 receipt. These names are validator/export
metadata, not new per-event fields. Reject unknown combinations instead of
accepting every profile numerically greater than 31. Reader certification
requires actual producer and validator tests, not a handwritten per-row flag.

The opt-in option does not authorize training. F4/F5 still decide objective
sufficiency and evaluation. Publish additional artifacts transactionally; a
validation/write failure must not leave a mixed partial artifact set. Do not
mix full and filtered records from the same run as separate examples.

Include both optional filenames in existing fresh-output, input-overwrite and
transactional publication/rollback checks before creating any final output.
With --validate-only, evaluate the family ledger/counts without writing files;
zero eligible rows is a reported result, not a stream error or certification.
Default CLI output and artifacts remain unchanged when --family is absent.

Extend coverage_audit and profile-specific report descriptions for the new
kind/component when their producer slice lands, with current availability and
unknown-invocation meanings. Do not call V30 a complete family input or update
legacy report prose/bytes merely because a newer reader understands V30/V31.
The derived manifest/ledger describe retained rows, never all draw opportunities.

## Required verification and implementation sequence

| Slice / owner | Meaningful acceptance before closing implementation |
| --- | --- |
| V30 engine/witness, F2-E3-T2-ST2 | Actual DrawEffect/direct/wrapper/subability calls; same and different source controllers; one original plain callback/one lifecycle; subclass/plain/map/non-AI dispatch; exact received bounds; null/foreign/mismatched/malformed metadata; disabled/copy/hidden/closed/failure paths and unchanged exception identity. |
| V30 consumer compatibility, F2-E3-T2-ST3 | Real producer fragments validated against own entry/range/actor; wrong boundary/profile/basis/stage/role/shape and invented witness refused; current partial/legacy diagnostic records stay unchanged. |
| V31 hand limit, F2-E1-T3 | Real capture finite/negative/unlimited and same inactive integer in different unlimited states; no inactive getter, mutation after entry, work charging, getter/capture failure, old-profile refusal and exact component null/coverage rules. |
| Derived validator/export, F2-E4-T3 | Actual validator/export unit gates, parentless chooser, retained invalid returns, legacy/partial refusal, stable reason counts/provenance, bounded spool use and transactional/default-artifact compatibility. No fake semantic certificate for a positive test. |
| Selected slice gap review | Preserve engine RNG/event order including shuffles before GAME_STARTED; validate real full/filtered smoke output when that slice emits new data. Do not call these correctness smoke games a strength benchmark or require speculative new optimization. |

Keep those owners/commits distinct. V30 producer and consumer changes must
land as a compatible revision before running V30 output through the exporter;
either coordinate ST2/ST3 in a selected batch or make the producer change an
unpublished intermediate commit until consumer support is present. V31 then
depends on that tuple, and derived eligibility depends on required producer
components plus validation/certification. No automatic implementation is selected
by completing ST1; the next candidate is a bounded ST2/ST3 implementation batch.

## Review and remaining limits

Source review covered original numeric overloads, engine-owned carrier patterns,
existing parameter receipt/projection/version checks, current role/budget gates
and strict context/player schemas. The review resolves subclass dispatch versus
double recording, generic-map versus typed-context meaning, per-chooser hand
limit placement, V30-without-hand-limit eligibility, and opt-in derived artifacts.

Custom AI typed coverage remains unsupported initially. The public carrier
cannot prove an unaudited producer trustworthy, and this design grants no
complete effect/Markov/strength guarantee. Test the actual new units when they
exist; this documentation-only task adds no runtime tests, game results or
performance claims. Validation is source inspection, local links/anchors,
hierarchy/status and whitespace checks. At design delivery producers emitted V29; the subsequent ST2/ST3 batch emits
V30 with validated reader support. All current exports remain trainingReady=false.
