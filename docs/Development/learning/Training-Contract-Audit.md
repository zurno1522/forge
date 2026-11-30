# F2-E3-T1: Training-contract audit and first-scope proposal

**Status: Complete (scoped), design/source audit.** Parent:
[F2-E3](Feature-2-Training-Contract.md#f2-e3-model-facing-action-domains-and-safe-bindings).
Audited runtime/consumer revision:
`3db9f09272d74a2362ddf5f54c56a9d86346050f` on `goldfish-trace`.
The [source and validation receipt](../assessments/F2-E3-T1/source-audit.json)
pins the inspected implementation and existing regression files.

**Recommendation:** first specify a **self up-to draw-count request during
resolution**, conditional on the native confirmation having already accepted.
Use an integer value action with the exact supplied inclusive bounds. This is
a proposed F2 contract slice, not selection of F5's pilot, objective or model.
Its semantic witness, input allowlist and family eligibility are still missing.
No existing row becomes training-ready; runtime and export formats are unchanged.

Subsequent continuation selects this recommendation as a working scope for the
input/semantic/eligibility design batch. See the [execution plan](Execution-Plan.md)
for current status. The [input specification](Draw-Count-Input-Contract.md) and
[eligibility design](Draw-Count-Eligibility.md) are complete; the
[semantic audit](Draw-Count-Semantics.md) initially found a blocker in the
restricted proposal. The later [request-only scope decision](Draw-Count-Request-Scope-Decision.md)
resolves the design by explicitly replacing that guarantee, not by proving the
old predicate. The findings and ST3/ST4 restrictions below retain their
historical audit scope; the decision and execution plan govern current scope.

## Scope and evidence rules

This completes F2-E3-T1-ST1 through ST4: inventory, readiness matrix, scope
recommendation, draft contract/examples and owned follow-ups. It does not
complete the feature or implement the recommendation. Feature status remains
**In progress**. The [execution plan](Execution-Plan.md) controls subsequent work.

The audit reconciles current producer/consumer code with the historical
[observation contract](../Simulation-Observation-Contract.md),
[typed requests](../Simulation-Prompt-Input-Context.md),
[bindings/completeness requirements](../Simulation-Context-Bindings.md) and
[export documentation](../../../tools/decision-records/README.md).
Older contracts' proposed requirements and historical next-step instructions
are not implemented evidence or current scheduling instructions.

This is a contract-family inventory, not F3's exhaustive source-branch inventory
or a count of runtime invocations. Existing fixture tests establish particular
boundary/validator behavior; they do not establish strategic sufficiency,
population coverage, performance or learning improvement.

## ST1: Existing boundaries and capabilities

Current producers emit `PERMITTED_CHOICE_VIEW_V29`, schema 29. A higher envelope
version inherits earlier capabilities; it does not change an unsupported
boundary into a supported one. Choice/event/export versions are independent.

| Family / boundary | Actual receipt, timing and return | Implemented capability and limits |
| --- | --- | --- |
| Parent main-phase play selection | Own MAIN1/MAIN2, empty stack; snapshot before the operation; evaluated candidates, selected actions and execution links. | [AiController.beginDecisionCapture](../../../forge-ai/src/main/java/forge/ai/AiController.java) and [AiDecisionRecorder](../../../forge-ai/src/main/java/forge/ai/AiDecisionRecorder.java): `OBSERVED_EVALUATIONS_NOT_ALL_LEGAL_ACTIONS`. Assessment rejection, affordability and engine legality are distinct. Search summaries contain no per-action value distribution. |
| Controller numeric range | Both [PlayerControllerAi.chooseNumber](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java) range overloads; `CONTROLLER_NUMBER_RANGE`, `BEFORE_SELECTOR`; actual integer return. | [AiNumberChoiceRecorder.controllerRange](../../../forge-ai/src/main/java/forge/ai/AiNumberChoiceRecorder.java): V3 prompt preserves bounds; V16 adds audited typed map receipts. Negative/reversed bounds and out-of-range returns are preserved. No general effect/unit meaning. |
| Controller numeric list | `CONTROLLER_NUMBER_OPTIONS`, `BEFORE_SELECTOR`; values and supplied related player; actual integer return. | V3 permits the whole list, including order/duplicates, at most 64 values. Diagnostic enumeration has a separate 256-entry cap. A duplicate value has no unique ordinal label. [AiPromptInput](../../../forge-ai/src/main/java/forge/ai/AiPromptInput.java), [AiInputContext.prompt](../../../forge-ai/src/main/java/forge/ai/AiInputContext.java). |
| Entity/zone/spell selectors and repeated operations | Effect entities after actual delayed reveal; independently entered zone/spell operations and picks; exact received bounds, roles and some prior returns/proposals. | V3/V4 constraints/current diagnostic associations; V6–V15 add bounded operations, requests and local histories; V16/V18 add typed roles. [Repeated choices](../Simulation-Repeated-Choice-Contract.md), [zone request](../Simulation-Zone-Request-Contract.md), [spell requests](../Simulation-Spell-Ability-Request-Contract.md). Pool membership/count/order remain diagnostic; roles/history have separate grants. |
| Heuristic target pools and final target applications | Actual named selector entries are distinguished from postselection target additions, cached search applications and revalidation operations. | [Target entry](../Simulation-Target-Entry-Context.md), [nested planning](../Simulation-Nested-Target-Context.md), [search entry](../Simulation-Search-Input-Context.md). Public bindings do not authorize a heuristic shortlist or make an application a fresh choice. |
| Trigger preparation/copy/retarget operations | Operation entry before preparation or clear/rechoose/restore/reaim work; returned boolean/final target facts are distinct from an atomic selector. | [Trigger preparation](../Simulation-Trigger-Preparation-Input-Contract.md) adds V17 received mandatory semantics; [copy entry](../Simulation-Copy-Target-Input-Contract.md) retains unsupported received parameters. These operations do not supply a complete selectable target domain. |
| Mode planning/controller operation | `CHARM_MODE_HEURISTIC` before selector; `CONTROLLER_MODES` before operation; stored/returned plans may be cached. | [AiModeChoiceRecorder](../../../forge-ai/src/main/java/forge/ai/AiModeChoiceRecorder.java) explicitly classifies both as planning. V5 grants received min/max/repeat only. Mode identity, definition order, costs and full dependent-mode semantics are not model inputs. |
| X and payment | Separate announcement, maximum-X calculation, cost visitor, payment routine, tie/source selectors and discard/sacrifice/exile operations/picks. | V19–V26 add received payment/calculation context and selected histories; [payment inventory](../Simulation-Payment-Boundary-Inventory.md). Heuristic X bounds are not legal ranges; selected sources/cards are proposals, not successful payment. |
| Draw/damage heuristic calculations | `DRAW_AMOUNT_TARGET_POLICY` and named damage play/trigger/life-drain helper entries, before native calculations. | V27/V28 typed mandatory/operation inputs and native boolean/rating/reason returns. [Draw calculation](../Simulation-Draw-Policy-Calculation-Contract.md), [damage calculation](../Simulation-Damage-Policy-Calculation-Contract.md). These are not the resolving draw-count controller choice proposed below. |
| Combat, reactive priority/pass, mulligan/bottoming | Some engine facts and subordinate callbacks exist; complete decision alternatives/requests do not. | Owned by [F3](Feature-3-Decision-Coverage.md). Pregame identity/closure needs its own contract; do not move pre-start shuffles or relax old start-order validation. |
| Other callback families, including confirmation | Native callbacks still run. Auditing numeric/entity maps does not instrument binary confirmation, all votes, card-state or other choice families. | [Remaining callback inventory](../Simulation-Remaining-Callback-Input-Contract.md). No universal invocation denominator or manufactured choice records. The selected draw-count slice is conditional on reaching its callback. |

### Shared observation and loss semantics

[AiChoiceRecorder](../../../forge-ai/src/main/java/forge/ai/AiChoiceRecorder.java)
classifies the actual chooser, stage, rules/planning basis and own entry timing.
It freezes inputs before the callback, invokes the original callback once and
retains the actual return/exception. STARTED plus terminal records can exist
without a main-phase decision or action parent. Such a parent is not required
for a legitimate resolution choice and cannot be inferred from card identity.

[AiInputContext](../../../forge-ai/src/main/java/forge/ai/AiInputContext.java)
projects current permitted players/cards, bounded public root stack data,
request inputs and delivered facts. It omits complete rules text, subability
semantics, persistent card identity and complete history. Player fields include
life, hand/library counts and floating-mana colors; **maximum hand size is not
currently captured**. Visibility proof is required even for apparently public
objects. Controlled/replacement-controller and shared-team perspectives are
unsupported; simulation copies do not acquire a new recording authority.

Policy is partial knowledge. Diagnostics, full trace, manifests, later reveals,
outcomes and selected results cannot supply missing earlier features. Current
`c`/`p`/`s` references are local associations; raw IDs are joins, not model keys.
An option can bind to a public card without permission to expose the pool that
contained it. Related-player null means no supplied role, not a guessed player.

Capture limits include 16 players, 128 represented cards, 512 card visits,
8 root stack entries, 16 targets per root, 64 numeric prompt values and a fixed
256,000-work game allowance shared across original players. These are capture
limits, not legal-action limits. V29 adds admission metadata, with prefix as the
default and optional deterministic hash-four thinning. ADMITTED does not prove
capture/delivery. Sampled out, exhausted, interrupted, hidden, unsupported and
failed inputs remain explicitly unavailable. Prefix/partial/absent data is not
an empty domain or a probability-weighted complete training population.

## ST2: Per-family readiness matrix

**P** = proved for the named limited capability; **M** = missing a scoped
specification/implementation; **U** = unsupported or expressly excluded as a
model capability. A mixed cell identifies what is proved and what remains.
No row is presently certified for training.

| Family | Permitted input / timing | Effect meaning | Domain origin / permission | Action binding / ambiguity | Lifecycle and outcome use |
| --- | --- | --- | --- | --- | --- |
| Main-phase parent | P: bounded entry view; M: selected-task allowlist | M: action/ability semantics beyond diagnostics | P: observed assessments; U: complete legal mask | P: selected/attempt/stack links; M: authorized candidate tokens | P: parent outcome/censor logic; M: task-specific eligibility |
| Numeric range | P: exact bounds at rules entry, audited map fields; U: general planning prompt | M: caller/units/affected-role proof | P: supplied bounds permission; M: caller-specific feasible-range claim | P: exact value + observed-domain match; M: named operation/live-request contract | P: standalone terminals/censoring; M: family eligibility and optional outcome join |
| Numeric list | P: whole ≤64 list + supplied role | M: SetLife/dice/ChooseNumber meanings differ | P: supplied list permission; U: truncated prefix as full list | P: value; M: value-level duplicate contract for selected scope | P: standalone lifecycle; M: repeated/pregame semantics as applicable |
| Entity/zone/spell picks | P: received bounds/roles and some local history | M: selected effect semantics | U: independent offered-pool grant missing | P: some exact current public associations; M: complete unambiguous selectable set | P: supported nested lifecycles; M: family/sequence eligibility |
| Target pools/applications | P: named entry/application timing | M: specific operation sufficiency | U: heuristic pool as legal/model domain | P: application/provenance facts; M: domain and bindings | P: execution/resolution facts; U: effect success inferred from legal execution |
| Trigger/copy/retarget operations | P: audited own operation entries / some typed flags | M: operation-specific semantic sufficiency | U: operation return/final targets as a selectable domain | P: actual native result/target facts; M: selector/commit interpretation | P: operation closure; U: completed operation as successful reselection |
| Modes | P: received scalar bounds in planning | M: costs, dependent modes and cache causality | U: mode identities/membership/order | P: diagnostic stored/returned plan; M: feature-safe mode actions | P: native return; U: every return as fresh selection |
| X/payment/repeated resources | P: named received scopes/progress | M: complete costs and successive-resource meaning | U: heuristic bounds/ties/source pools as all legal plans | P: actual proposals/results; M: authorized executable plan | P: links/terminal facts; U: selected proposal as paid cost |
| Draw/damage calculations | P: helper entry + typed flags | P: native helper scope; M: task interpretation | U: boolean/rating return as an offered action domain | P: native return, not reconstructed scores | P: helper lifecycle; U: helper success as action/effect reward |
| Combat/reactive/mulligan | U: complete new-family request; P: limited existing facts only | M: family designs | U: domain not implemented | M: selection/repair/commit boundaries | M: new-family closure, especially pregame |

Evidence keys are the source/contract links in ST1, plus
[input_context.validate](../../../tools/decision-records/input_context.py),
[choice_events.input_boundary / prompt_arguments / selection / rows](../../../tools/decision-records/choice_events.py)
and [export.dataset_rows](../../../tools/decision-records/export.py).
Current validators prove schema consistency and diagnostic association rules,
not the missing semantics/domains in this matrix.

Standalone `choices.jsonl` has `censored` and `trainingReady=false`; it does not
currently expose its own `outcomeEligible`/`outcomeLabel`. Parent `dataset.jsonl`
does expose those fields. A future consumer cannot discard parentless choices
or borrow an unrelated parent's label. Error/incomplete/post-outcome choices and
aborted/nonnormal games are censored. A normal valid choice and an eventual game
outcome are still different facts. An earlier definitive failed execution does
not, by itself, prove every subsequent choice invalid. F2-E4 owns eligibility;
F4 owns evaluation handling; F5 owns the learning target/reward.

## ST3: Recommended first scope

Recommend the request in
[DrawEffect.resolve](../../../forge-game/src/main/java/forge/game/ability/effects/DrawEffect.java):
after native optional confirmation, after
[StaticAbilityCantDraw.canDrawAmount](../../../forge-game/src/main/java/forge/game/staticability/StaticAbilityCantDraw.java),
and before `chooseNumber(sa, title, 0, actualNum)` and `drawCards`.
The affected player is the controller's chooser, and the unit is a requested
number of cards to draw. The supplied upper bound already reflects the native
draw-limit adjustment. The native AI uses
[AiController.chooseNumber](../../../forge-ai/src/main/java/forge/ai/AiController.java);
for `OptionalDraw`, it considers current hand/library counts and maximum hand
size. That last dependency provides a concrete observation gap, not a reason
to read the hidden library contents.

This slice has a direct integer-to-operation binding, no entity-pool grant,
no duplicate ordinal issue and no need to enumerate an unbounded integer range.
It is more interpretable than a generic numeric-family contract, less coupled
to repeated allocation than
[SetLife redistribution](../../../forge-game/src/main/java/forge/game/ability/effects/LifeSetEffect.java),
and avoids [dice-dependent subability meaning](../../../forge-game/src/main/java/forge/game/ability/effects/RollDiceEffect.java)
and generic [ChooseNumber](../../../forge-game/src/main/java/forge/game/ability/effects/ChooseNumberEffect.java)
semantics or mode/payment domains. Record volume was not the reason
for the recommendation. It may be a useful interface trial without producing
a measurable strength gain; F4/F5 must assess its usefulness separately.

Proposed initial restrictions:

- One current self draw-count request in a normal post-start game, an original
  uncontrolled AI chooser and `RULES_STATE` / `BEFORE_SELECTOR` entry.
- A public, auditable draw operation with a proved affected chooser and known
  operation semantics. Require complete association to the actual resolving
  operation; a matching source name or generic root API is insufficient.
- Initially exclude dependent follow-on choices/subabilities, repeated or
  multi-recipient allocations, reveal/remember-dependent effects, custom draw
  replacements/linked payoffs and unproved historical/control semantics.
  F2-E2-T2 must make this applicability predicate precise using permitted facts;
  hidden-state tests cannot decide policy availability or leak through fallback.
- Require `minimum=0` and a positive native-int maximum. Zero is a valid action,
  distinct from decline/confirmation rejection. Fixed/zero-draw paths that never
  call the selector are not invented choices. No arbitrary new action cap.
- The earlier `confirmAction` remains native. Skipped confirmations create no
  draw-count sample. This contract cannot claim to learn whether to accept the
  draw offer, or represent the full optional-draw decision population.

These restrictions are a proposal. No actual card corpus, real-game eligibility
count or coverage rate is established. For example, Trade Secrets has linked
choices and repeated draws; matching its `Upto` flag would not prove support.
If a useful, permission-safe population cannot satisfy these restrictions,
revise the proposal before implementation rather than quietly broadening it.

## ST4: Draft input/action and eligibility contract

Working design name **SELF_UPTO_DRAW_COUNT_V1** is a proposal identifier only.
It is not an emitted profile, reserved schema number or readiness declaration.
Keep request identity/eligibility metadata, feature projection, observed teacher
return, execution evidence and eventual outcomes separate.

### Field and domain requirements

| Component | Proposed requirement / use | Current evidence and gap owner |
| --- | --- | --- |
| Identity and lifetime | Join by run/game/choice; one own entry and terminal. Resolution choices may have null decisionId/actionId. Request handle remains adapter metadata. | P: F1 lifecycle; M: family lifetime/eligibility specification, F2-E4-T2. Raw IDs never enter features. |
| Timing/perspective | Original chooser, rules-state entry before number selection and after native confirmation/bound calculation; no controlled/team/planning context. | P: existing numeric wrapper and refusal rules; M: caller-stage witness, F2-E2-T2. Never infer from parent phase or later draw event. |
| Request semantics | Typed draw-count operation, affected chooser-local player role, cards-as-unit, exact supplied bounds and conditional-after-confirmation stage. | M: generic range has no typed draw caller witness. F2-E2-T2 specifies it; F2-E3-T2 later implements the approved domain/binding witness. No localized title, AILogic or raw script used as a feature. |
| State allowlist | Review turn/phase/turn-player/chooser; player life/hand/library counts and mana; permitted current cards/stack as bounded observations. Every used field needs an explicit entry-time permission and missingness rule. | P: existing policy fields; M: selected-family list, F2-E1-T2. This table does not authorize copying the entire policy envelope or assuming perfect recall. |
| Hand-limit input | Include a typed current chooser maximum-hand-size meaning, with a separate no-maximum representation if supported. | M: absent today despite native OptionalDraw dependence. F2-E1-T2 specifies meaning/permission; any producer change needs its own implementation story. Do not guess a constant seven. |
| Relevant rules/operation | Prove supported draw behavior and exact resolving-operation association; include required public rule facts or reject unknown semantics. | P: bounded root stack fields; M: complete applicability/effect witness, F2-E2-T2. No root-only snapshot or card-name lookup certifies a subability or all replacements. |
| Action domain | Integer values `0..maximum` inclusive, full **current request** domain for the audited caller. Use symbolic bounds; retain exact signed-32-bit native values and reject bool/float/overflow. | P: supplied bound permission; M: versioned family domain declaration/validation, F2-E3-T2. This is not all legal game actions and does not promise that all requested cards will be drawn. |
| Return binding | Action is the integer value, not an index or stable card identity. The observed return must match the current request and be in range. Preserve an invalid native return as diagnostic evidence; do not clamp it into a teacher label. | P: actual return/domainMatch; M: family-level acceptance, F2-E3-T2 / dependency F2-E4-T2. Reusing the same value in another request grants no shared action identity. |
| Availability | Required fields must be present and semantically complete under the selected capability. Initial conservative proposal rejects whole PARTIAL/UNAVAILABLE contexts and any required unresolved association. | P: omission/admission metadata; M: explicit versioned acceptance/reason specification, F2-E4-T2. Later component-specific admission is a separately reviewed extension. CAPTURED alone never proves sufficiency. |
| Teacher/result eligibility | Require COMPLETED in-domain return and uncensored lifetime for an observed-choice example. A legal returned count is a requested draw, not actual draw success or a quality label. | P: standalone closure/censoring; M: scoped validator, F2-E4-T2 design, later implementation story. F5 decides whether/how to use a valid heuristic return. |
| Outcome access | Keep eventual game status/outcome in label/evaluation data only. If an objective needs it, use a verified chooser-participant-game join; never fabricate one from a parent or future card identity. | M: task-specific join/export requirements, F2-E4-T2. Timeout/error/forced administrative draw/post-outcome data supplies no competitive reward. F4/F5 decide scoring/targets. |
| Compatibility | Bind observation profile, request/domain capability and eligibility version separately. Existing V1–V29 partial examples retain original meaning and trainingReady=false. | M: migration/capability design, F2-E4-T2. No new profile number assigned by this audit. |

The family allowlist must settle the semantics of no maximum hand size, omitted
required public rules, and effects active outside the bounded card/stack view.
There is no completeness claim based on `CAPTURED`, absence of reported
omissions, or a static card catalog. Requiring a restricted, partially observed
task does not require complete Magic state; it does require truthful limits and
a useful declared population. These are implementation-blocking design details.

### Runtime adapter obligations for F5-E2

A later adapter must associate the result with one live request, validate its
native integer type/range and supported scope, and retain authoritative engine
checks. Reject a stale/foreign/invalid result and invoke the native fallback
once before action side effects. Do not run the native selector first to obtain
its answer and then run it again on fallback. Do not restart confirmation,
recalculate random outcomes, or repeat a draw after a failed inference.

The present `DrawEffect` passes the native callback's integer directly into
`drawCards`; it does not establish that a future model result has already been
validated. Request/result validation must be added deliberately by F5-E2 under
its selected contract. This audit neither implements the adapter nor changes
the engine's handling of existing AI returns. Preserve engine RNG and event
ordering, including shuffles before `GAME_STARTED`.

### Acceptance example specifications

These are **future contract examples**, not new wire messages or validated
training rows. Each positive presupposes the proposed semantic witness,
allowlist, resolving association and complete required inputs. Tests for their
implementation should exercise the real producer boundary and consumer unit;
today's generic numeric fixtures cannot prove them.

| Example | Input/return or mutation | Expected scoped behavior |
| --- | --- | --- |
| Positive: zero | Self up-to draw count, exact bounds 0..3, normal supported context, terminal value 0. | Valid observed integer choice; zero requested draw. No DECLINED or invented draw-success label. |
| Positive: native limit | Public supported draw-limit rule reduces the supplied maximum from an earlier calculated 5 to 1; native receipt is 0..1 and return is 1. | Domain is 0..1, not 0..5. Freeze at the actual selector entry without rerunning limit calculation. |
| Positive: parentless | Supported resolution callback with null decisionId/actionId, own STARTED/COMPLETED and valid game/chooser. | Retain as an independent example if all family checks pass. Missing main-phase parent is not a missing chooser. |
| Negative: equal numbers, different effect | Range 0..3 from voting, counter removal, bidding or an unknown generic numeric caller. | Reject for unsupported/missing draw semantics even though bounds/result match a positive example. |
| Negative: unsafe inference | Same public source name but dependent subability, unknown replacement behavior, unknown affected player or unproved resolving association. | Reject unsupported semantics/binding; do not infer from title/API/IDs/later events. |
| Negative: invalid value | Native return 4 for 0..3; or proposed policy result true, 1.5, overflow or stale-request value. | Keep original native diagnostics; no valid teacher label. Future adapter refuses invalid policy result before drawing and falls back once. |
| Negative: malformed range | Negative/reversed/non-native-int bounds; or a maximum of zero on a path that should have skipped the selector. | Retain diagnostic truth where structurally valid; reject from this proposed family rather than normalize or manufacture a choice. |
| Negative: incomplete inputs | PARTIAL, missing hand-limit meaning, unresolved required rules/operation, sampled out, budget exhausted, failed or unavailable capture. | Explicitly ineligible under the initial conservative proposal. No manifest, hand-size constant or future trace repair. |
| Negative: wrong lifetime | Planning/copy/control/team/pregame input, ERROR or missing terminal, nonnormal/aborted game or post-outcome completion. | Reject from the supported example population; preserve original records/censoring. |
| Boundary: declined confirmation | Native confirmation rejects before number selection. | No draw-count callback/example. Count only with a separately supported confirmation-family capability, never as numeric zero. |
| Invariance | Permute hidden library identities/order while all permitted state and request facts remain equal. | Same feature projection and supported-scope decision. No hidden-dependent availability signal. Local diagnostic joins may differ. |
| Preservation | Mutate callback-owned state after capture, run disabled/copy paths, inject observation failure or exercise inference failure later. | Prior snapshot stays frozen; original callback/exception/RNG/order semantics persist; failures remain visible and no duplicate draw occurs. |
| Compatibility | Read old V3 range/list or current V29 generic range with no new capability. | Validate original diagnostic contract; retain trainingReady=false; no inferred family certification. |

Formal rejection codes and wire shapes are deliberately left to F2-E4-T2 and
F2-E3-T2 after the scope is accepted; this document does not create an unversioned
parallel schema. Any rejected row can remain useful for diagnostics/coverage.

## Owned follow-ups and decisions

Each gap has one primary task; references from other epics are dependencies.
All items below remain **Planned / blocked on scope review**, not an active batch.

| Primary owner | Concrete output / acceptance and dependencies |
| --- | --- |
| F2-E1-T2 | Specify the selected draw-count field allowlist, hand-limit/no-limit meaning, per-field timing/permission and missingness. Require hidden-world invariance and forbid future/manifest/diagnostic repair. Create bounded capture implementation work only after absent fields are specified. |
| F2-E2-T2 | Prove the draw caller/stage/unit/affected-player semantics and a permission-safe applicability predicate. Audit confirmation conditioning, draw-limit calculation, resolving association and excluded linked/replacement behavior. Demonstrate equal-number/different-effect counterexamples and a useful supported population; revise scope if that cannot be shown. |
| F2-E3-T2 | After F2-E1/E2 designs and project-owner scope review, specify/implement the versioned typed request/domain witness and value binding with producer/consumer compatibility. Verify exact bounds, no clamping, no extra callback/RNG work and no diagnostic pool permission. Its concrete implementation subtasks are still blocked pending those decisions. |
| F2-E4-T2 | Design family/capability eligibility, explicit rejection reasons, native-int handling, compatibility and any required standalone outcome join. Separate valid request/teacher return, available outcome and learning-target eligibility. Create implementation stories after the specification; do not flip global readiness. |
| F3-E1-T2 | Keep confirmation and other uninstrumented branches in the full coverage inventory; determine whether a separate confirmation design is needed. The proposed conditional numeric scope does not authorize or require implementing that family now. Combat/reactive/mulligan epics keep their existing owners. |
| F4-E1-T1 | Assess whether this conditional, possibly sparse family can support a useful comparison; declare the population and distinguish interface validity, imitation and strength claims. Charter remains a separate design task; no corpus/seeds/campaign selected here. |
| F5-E1-T1 | Later choose the pilot and learning signal against accepted F2/F3/F4 milestones. A valid heuristic draw count is not proof of optimality or an automatic reward. Remains blocked. F5-E2 receives the live-request/fallback obligations above when its adapter work is decomposed. |

Project-owner decisions before dependent implementation: accept/revise the
conditional draw-count family; approve its exact observation/semantic boundary
and required dependency designs; and agree whether its limited decision
population is useful for the eventual pilot. No neural architecture, training
objective, runtime transport, competitive success threshold or held-out corpus
is selected by this recommendation.

## Validation and gap review

Existing Python prompt, numeric, standalone-choice and exporter suites pass
**94 tests** at the audited source revision; see the receipt for the exact
command. Inspected Java tests cover real controller entry, frozen requests,
duplicates, whole-list refusal, planning/copy bypass and original callback
behavior; they were **not rerun** for this documentation-only change. No new
tests, full game, Maven run, benchmark or performance claim is made here.

Documentation validation checks local links/anchors, hierarchy IDs/parents and
whitespace. Source/design review specifically checked: numeric value permission
versus entity-pool diagnostics; helper calculation versus resolving choice;
conditional confirmation versus numeric zero; own-entry/caller semantics versus
generic bounds; parentless lifetime versus outcome joins; and design completion
versus runtime readiness. The review kept the missing hand-limit, semantic
witness, resolving/applicability proof and eligibility work open with owners.

No current-scope runtime defect was established by this design audit. The
follow-up table contains design/capability gaps, not claims that the completed
V29 recorder violated its narrower contracts. Required design details remain
blocking; no model-facing completeness or strategic-sufficiency claim is made.
