# F2-E2-T2: Resolve draw-count scope at the native request boundary

**Status: Complete (scoped), revised design.** Parent:
[F2-E2](Feature-2-Training-Contract.md#f2-e2-received-constraints-and-effect-semantics).
Source baseline: `5d8aff5d9a0`. The latest continuation resumes the semantic
design task; this record selects the request-only route as the working design
and reconciles its dependent contracts. Runtime implementation, capability
certification, F5's pilot/objective and a benchmark campaign remain unselected.
The subsequent [interface/version contract](Draw-Count-Interface-Version-Contract.md)
completes ST1 with planned V30/V31 allocations and exact dispatch/wire/reader
decisions. Its native V30 implementation batch is the current next candidate;
the implementation requirements below remain acceptance evidence, not code.

## Decision and changed guarantee

Define one example as **the actual chooser's conditional native request to
choose a draw count, its permitted partial view at that entry, and its actual
returned integer**. The request means “request n card draws”, not “obtain n
cards” or “choose the strategically best n”. The engine continues to apply
replacements, restrictions, triggers, and subsequent choices normally.

Remove the proposed requirement to prove absence of custom replacements or
linked effects. That requirement was an additional restriction in our first
design, not a requirement of Forge legality or of observing a partially known
decision. It made a valid request contract depend on knowledge of possible
future effects. This revision changes the stated guarantee explicitly; it does
not claim that the old restricted contract has now been proved.

For a native request r with supplied maximum M:

```text
request domain:  D(r) = {n in integers : 0 <= n <= M}, 1 <= M <= 2^31 - 1
observation:     permitted projection of the chooser's state at r's own entry
observed action: actual integer return from r, eligible only if in D(r)
later effects:   separate engine facts, not request-domain or feature inputs
```

This is the whole supplied numeric request domain for the audited caller, not
all legal Magic actions or all possible actual draw outcomes. Do not cap it by
library/hand size, a native preference, observed results or a new action limit.

## Route comparison

| Design route | What it establishes | Cost / consequence | Decision |
| --- | --- | --- | --- |
| Bounded public semantic proof with no custom replacements/linked payoffs | A separately justified restricted effect population, if its public applicability predicate and positive cases can be proved. | Needs new public rule/effect knowledge beyond the current view. The private engine replacement list cannot supply policy availability. It still would not guarantee an optimal action. | Not required for this request-level contract. Revisit in F2-E2 when a selected stronger task needs such semantics; no new implementation task is created merely to retain the idea. |
| Request-only semantics with declared partial observation | Actual caller, affected chooser, unit, exact current numeric domain and observed return, with truthful timing/visibility. | Does not explain every consequence or ensure state is Markov, sufficient for a particular objective, or competitively useful. F4/F5 must assess the chosen task. | Selected working design. Keep native caller evidence and input/eligibility checks; omit the unsupported absence-of-effects claim. |

Neither route grants hidden information. Partial observation is an explicit
limit, not a request to expose more private state or infer it from later events.
Two equal permitted requests can have different later results; that is compatible
with this contract and cannot be “fixed” by importing future outcomes as inputs.

## Exact scope

The admitted **family specification**, once implemented and validated, concerns
one real `DrawEffect.resolve` up-to numeric call at a time, after its native
confirmation and native draw-limit adjustment, before its original selector.
Actual recording still requires normal post-start rules-state resolution, an
original uncontrolled AI chooser, a visible supported source/entry and complete
required permitted input under the existing conservative admission rules.

“Self” means the affected drawer is the controller's actual chooser. The source
can be controlled by another player. Other decision families, numeric callers,
planning/copy/control/delegated perspectives and pregame calls are excluded.

Multiple recipients, repeated calls, remembered recipients and draw subabilities
are not blanket exclusions merely because the overall effect is complex. Each
actual callback is a new current request with its own bounds and view. This
does **not** certify the outer allocation, omitted confirmation, earlier history,
complete ability graph or a multi-step policy. No outer totals, undisclosed
roles or prior-pick lists are inferred. Other choices remain separate families.
Hidden/unavailable entry or request proof still refuses a row.

Source control, prior reveals or historical object identities cannot repair an
unavailable view. A remembered recipient can qualify only as the exact current
player actually receiving this request, not through a new historical identity
grant. The native request is evidence of the current role and unit, not its
entire derivation.

## Required native witness and binding

[DrawEffect.resolve](../../../forge-game/src/main/java/forge/game/ability/effects/DrawEffect.java)
already calls the drawer's controller with 0 and the positive limit computed by
[StaticAbilityCantDraw.canDrawAmount](../../../forge-game/src/main/java/forge/game/staticability/StaticAbilityCantDraw.java).
Its existing control flow establishes the requested unit and conditional stage.
The future typed witness must originate there and be passed explicitly with
that invocation; generic `CONTROLLER_NUMBER_RANGE` plus a card/API/title match
does not establish provenance.

The [human numeric controller](../../../forge-gui/src/main/java/forge/player/PlayerControllerHuman.java)
presents the supplied inclusive range. The
[base controller](../../../forge-game/src/main/java/forge/game/player/PlayerController.java)
and [AI controller](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java)
also show why preserving overload dispatch matters: the base map overload
forwards to the plain method, while the AI map overload uses a different
selector path. Adding typed metadata must not silently switch these paths.

The witness must bind the same active game, exact executing ability, actual
drawer/controller and original received bounds before selection. It must not
bind a chosen result or retain raw game objects past the callback. Published
data are detached primitives/local associations. No new global identity service,
ambient “current effect” lookup or engine dependency on forge-ai is justified.

The exact executing operation can differ from a public resolving stack root:
[WrappedAbility](../../../forge-game/src/main/java/forge/game/trigger/WrappedAbility.java)
and [AbilityUtils](../../../forge-game/src/main/java/forge/game/ability/AbilityUtils.java)
provide native wrapper/subability dispatch. **Do not require executing ability
identity to equal root identity.** Direct caller-to-controller witness binding
proves this request. The existing permitted root stack remains a bounded view
of the surrounding state, not a representation of the executing effect graph.
Unresolved required root-view fields still fail initial input admission, but
there is no invented subability feature or graph-completeness certificate.

F2-E3-T2 must settle the engine-owned typed request carrier/controller seam and
wire/profile placement before implementation. Its tests must cover direct,
wrapped and subability native dispatch, real actor identity, malformed/foreign
witnesses, original overload dispatch, callback-once behavior and failure paths.
There is no instruction to bypass non-AI/custom controllers or call a different
native numeric overload: the existing plain and parameter-map overloads can
choose through different AI logic. Preserve original routing and behavior.

## Evidence and positive/negative specifications

The original [source inventory](../assessments/F2-E2-T2/source-inventory.json)
remains a pinned record of nine literal Draw/Upto lines in eight card files.
Those counts are source occurrences, not observed/eligible decisions. All route
through the same native boundary when reached; restrictions imposed by the
old absence-of-effects profile are superseded for this request-only design.

| Scenario | Request-level decision |
| --- | --- |
| Indentured Djinn/Shah trigger reaches a chooser's 0..3 callback | In scope if native witness/view/lifecycle checks pass. Source controller can be another player. A native wrapper is not itself an exclusion. |
| Truce/Temporary Truce reaches 0..2 and later grants life | The request still means draw count. Do not encode life gained as prior input or certify the whole linked effect. |
| Trade Secrets repeats or an effect visits several recipients | Each reached callback has its own entry/return. Do not merge them into one action or claim complete history/operation coverage. |
| Arcane Denial reaches its actual current remembered drawer | Current request role can be proved directly; no historical player/card association is inferred as a model feature. |
| Public draw limit reduces supplied maximum to 1 | Domain is 0..1. Preserve the actual received bound; do not rerun the calculation. |
| Positive native maximum is 2^31 - 1 | Keep symbolic integer bounds; do not enumerate the domain, allocate one item per value or impose a new observation action cap. |
| Valid current request returns zero | Zero requested draws, not confirmation decline or missing result. |
| Replacements change requested three draws into a different result | The current request's domain and label meaning are unchanged. Actual results stay separate. No “no replacement” query or certificate. |
| Same allowed inputs/request with different private effects | Same family availability and permitted features. Later effects/native choices may differ. |
| Same 0..3 bounds from counters, voting or a heuristic X calculation | Refuse the draw family without a native draw witness. Numeric permission alone is not typed effect meaning. |
| Wrong player/game/ability witness, stale/copy/planning request or out-of-range return | Refuse the scoped example. Preserve the original diagnostic data where structurally valid. |
| Confirmation declines or adjusted limit is nonpositive | No numeric callback/example is invented. Confirmation coverage remains F3 work. |

These demonstrate a nonempty, concrete native source scope for the design, not
empirical frequency, production certification or useful learning performance.
Future implementation must test real dispatch and export units, rather than
constructing an asserted semantic certificate solely to pass a positive case.

## Dependent contracts and remaining work

Use design scope name **DRAW_COUNT_REQUEST_V1** to distinguish this guarantee
from the superseded restricted SELF_UPTO_DRAW_COUNT_V1 proposal. Neither name
is currently emitted, and no numeric profile/schema version is allocated here.
Old records are not upgraded by renaming the design.

- **F2-E1-T2:** current allowlist, missingness and tagged hand-limit design still
  apply. No new public/private feature is granted. Root context does not certify
  all ability semantics or absence of replacements.
- **F2-E2-T2:** Complete (scoped) for the revised caller/unit/role/domain meaning
  and source-backed design cases. The old stronger-profile acceptance is retired
  explicitly, not moved to another task to claim its proof.
- **F2-E3-T2:** Planned; remaining prerequisites are concrete typed carrier/API,
  profile/wire placement, current-request binding and reviewed implementation
  scope. Exact native witness implementation/tests are still required.
- **F2-E1-T3:** Planned hand-limit capture, after its version placement is settled.
- **F2-E4-T2 / F2-E4-T3:** reconcile the design to request evidence, retain strict
  refusal for missing capability/witness/inputs and implement scoped validation
  only under a separately selected task. All current exports remain false.
- **F4/F5:** decide population, objective and sufficiency/improvement criteria
  separately. Request-valid data alone is not a training or strength claim.

The next bounded work is F2-E3-T2's interface/version design before its runtime
implementation, coordinated with hand-limit and reader placement. This decision
does not automatically activate those tasks or earlier deferred optimization.

## Validation and gap review

Reviewed native caller order, existing numeric overload routing, partial-view
and typed-request contracts, root/wrapper dispatch and original source cases at
the pinned revision. No source changes, games, new runtime tests, benchmark or
readiness promotion are part of this design revision. Documentation checks
cover links, hierarchy parents/status, whitespace and reconciliation of the
old blocked rules across current plan/input/eligibility files.

Review retains conditional confirmation bias, missing input/capability capture,
parentless/actual-chooser lifecycle, current-versus-root identity and unknown
collection coverage. Engine event/RNG ordering—including shuffles before
GAME_STARTED—remains an implementation acceptance condition. The key design
correction is to prove the request's meaning without claiming to predict or
exclude all possible engine consequences.
