# F3-E4-T5-ST1: initial mulligan diagnostic completion manifest

**T5 and initial F3-E4 Complete (scoped).** The [receipt](../assessments/F3-E4-T5/manifest-review.json)
pins source, tests and actual evidence. Production matches `8b3eb81cc61`; the
additional pre-start validation producer is `20bc12e539c`. This closes initial
MULLIGAN_DIAGNOSTICS_V1, not broader lineage, learning or playing-strength work.

## Delivered scope and source boundaries

[MulliganService](../../../forge-game/src/main/java/forge/game/mulligan/MulliganService.java),
[London](../../../forge-game/src/main/java/forge/game/mulligan/LondonMulligan.java)
and [Houston](../../../forge-game/src/main/java/forge/game/mulligan/HoustonMulligan.java)
provide original native questions and actual continuations. Effective built-in
rule/free flag/counter/first-player fields come from service provenance. Native
receiver, eligibility/count query, callback, view mutation, iterator, action,
exception and rules-event order remain authoritative. No question is inferred
from a mulligan total or final hand; a false keep closes before a new bottom ask.

[PlayerControllerAi](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java),
[capture](../../../forge-ai/src/main/java/forge/ai/AiMulliganCapture.java) and
[observation](../../../forge-ai/src/main/java/forge/ai/AiMulliganObservation.java)
support exact original own AI callbacks in ordinary Constructed/Commander,
at most sixteen players, actual Mulligan stage, built-in rule/native request and
declared perspective/variant/control/thread guards. Entry contains diagnostic
own-hand references and received scalars; it is not a model observation or legal
action domain. Hypothetical scoring selectors are suppressed as planning children.

[Collector](../../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceCollector.java)
and [run](../../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceRun.java)
write detached facts at actual emission positions. Forced selection is a public
procedure fact, not an AI callback. Final-hand mirrors include known non-AI
participants and use actual event scalars; decisions-only does not traverse the
live hand. Full output keeps its privileged original event before the mirror.
These procedure facts receive neither choice identity nor callback/evidence
receipts. Counts describe observed facts, not source-wide opportunities.

## Branch and witness matrix

The named classes are actual native/module tests in forge-gui-desktop. Controlled
collaborators and faults are deliberate inputs; they do not manufacture choice
packets. Strict-consumer shape tests remain a separate kind of evidence.

| Boundary | Meaningful evidence | Qualification |
| --- | --- | --- |
| Built-in rules, roles, first/free/signed counts and exact dispatch | MulliganContextIngressTest; AiMulliganCaptureTest/ObservationTest | Actual five-rule/native/base/custom dispatch and refusal units; whole-game corpus is two-player London. No sixteen-player throughput claim. |
| Pre-mutation hand, null/empty/alias/raw duplicates/outside references and native failure | Capture/Observation tests; strict mulligan consumer | No late repair, normalization or legality certification. Native returned view/Throwable identity stays exact. |
| SMART, STANDARD and actual SMART_FALLBACK | AiMulliganNativePolicyTest and original pinned policy artifacts | Natural games show SMART KEEP only. Standard, native expiry/error/fallback and bottom paths have controlled native witnesses; metadata errors cannot select fallback. |
| Planning suppression and finally restoration | AiPlanningSuppressionTest, Observation/NativePolicy tests | Primitive marker; no planning-child lineage or new engine root in a ThreadLocal. |
| Actual keep/selection/bottom iteration/move returns | MulliganContinuationIngressTest; AiMulliganContinuationTest; SimulationMulliganEngineEvidenceTest | London paid/free-zero/repeated paths and independent Houston bottom, partial/error iteration, actual null/alternative routine return. Return/exhaustion does not certify destination or a whole redraw. |
| Exact identity, reserved close, wrong/reentrant/foreign contexts and no snapshot reopening | Continuation/Capture/Observation tests | Intrinsic empty token, same original allowance/thread/one-way authority. An equal-valued different request cannot borrow a frame. |
| Forced/no-ask and final scalar transport | MulliganProcedureIngressTest; SimulationMulliganProcedureTest/EngineEvidenceTest | All native forced rules; London eligibility follows tuck total, not guessed empty-hand behavior. Known non-AI/scalar-versus-live-hand and poisoned-view tests cover the actual collector. |
| Cancellation and post-outcome finalization | Actual service/collector cancellation fixture and ingress units; strict consumer | Native finalization can occur after outcome. Administrative TIMEOUT is not a natural wall-clock witness, Play proof or reward. |
| Pre-start absence | SimulationMulliganManifestTest, three modes; four clean actual streams | No start mapping, input State, choice or procedure record. TIMEOUT remains TIMEOUT; unobserved opportunities stay unknown rather than zero. |
| Source, subscriber and writer failures | Observation/NativePolicy/Trace/EngineEvidence/Procedure tests; SimulationTraceRunTest | Attempts, returned publication and actual writer receipts differ. Missing start/terminal/close never becomes synthetic success; failures remain visible. |
| Sampling, caps, cutoff, restoration, blocked returned/throwing metadata | Capture/Observation/Continuation/Procedure tests | No late work, health or publication after observed cutoff; no permission revival. Startup permission is captured before a paused write. |
| Strict version/shape/transactional compatibility | 553 consumer cases, current actual exports and historical receipt | Old readers refuse declared mulligan headers before artifacts. Invalid private fields/transitions fail; historical V1/combat/reactive artifacts are not relabeled. |

## Actual artifacts and reproducibility

The [final T4 receipt](../assessments/F3-E4-T4/procedure-actual-validation.json)
pins seventeen accepted/old-header-refused streams, eight equal full/filtered
sets (dataset, choices, examples, validation and procedure facts), nineteen real
module cases and two NORMAL seeded games. Four natural SMART keep questions
have actual closes. All **1,267 original engine events** equal ST3 controls,
including shuffles before GAME_STARTED. Comparison excludes diagnostic/execution
envelopes and recursively removes only eventIndex/choiceId/*ChoiceId correlation
keys. It does not compare timing or certify every seed/deck/deadline.

The [pre-start receipt](../assessments/F3-E4-T5/no-start-validation.json) adds four
clean streams / three real cases. All export with absent startup mapping and
empty choices/examples/procedure facts, all refuse the old reader, and the
paired case's five shared artifacts agree. The preserved
[actual example](../assessments/F3-E4-T5/no-start-example.json) retains administrative
outcome/finish/execution positions, without a fabricated earlier question.

Earlier T3 activation, native policy and continuation receipts keep their own
producer pins and limitations. In particular, older missing-close rows remain
censored. The Python tree is unchanged since `c83503a84f7`; its historical
43-stream / 300-byte-comparison compatibility receipt is reused explicitly,
not rerun or repinned. Current acceptance is the **924-case Java regression
gate plus three new focused pre-start cases**, and **553 consumer cases**.
Repeated clean module cases are confirmations, not additional unique coverage.

## Work, ownership and retirement

| Scope | Bound / meaning |
| --- | --- |
| Original State | One admission per supported native question; shared floor(256,000 / max(1, registered players)) allowance. No reset/refund/new ticket on return, fallback or continuation. |
| Optional capture | 512 logical work units, at most 64 hand/result items, at most sixteen shared policy/move facts plus one reserved actual close. Exact item cap is conservative prefix, without an extra exhaustion probe. |
| Pending question | One frame per original controller; callback close releases request/card-instance bindings. Continuation reads only actual routine arguments/returns, not a hand/game scan. |
| Scalar procedure transport | No hand snapshot/admission/history. One detached ID per already recorded startup participant and a root-free original permission token; this mapping is not an additional fixed capture budget or throughput qualification. |
| Final cutoff | Matching actual close releases native roots even without publishable terminal/permission. Source/collector/execution/control cutoff also retires; old authority cannot revive on restoration. |

Factories/getters/native callbacks/publication remain outside source lifetime
guards. Returned and throwing paused projections cannot block retirement or do
late work/health/publication. No new provider registry, public procedure ID,
database or owner-bearing ThreadLocal was added. The two repaired review defects
were fatal batch publication caught as a native loop failure (T4-ST3) and fresh
startup permission acquisition after a paused write (T4-ST4); both have actual
red/green regressions. No demonstrated current-scope defect remains unassigned.

## Exit and owned limits

Choice container 2, mulligan choice/procedure family 1 and accounting 2 retain
strict dispatch. Long-backed choice IDs and native signed int counts keep their
declared widths. General trainingReady stays false; operation censoring and
input completeness are separate. A normal successful close cannot turn a
partial diagnostic hand/domain into a training example.

All initial epic acceptance has scoped evidence. Wider unsupported decisions,
private model observations and natural rare-path frequency are not gaps silently
filled by these diagnostics. Remaining work has explicit owners/resume conditions:

- **F3-E4-T6:** design true cross-question redraw/planning lineage or movement
  success before extending correlations; independent questions keep null parent.
- **F2-E1-T6:** authorize mulligan observations/action domains/eligibility before
  using diagnostic hand, library/deck policy information or outcomes as inputs.
- **F4-E1-T4/T6:** reproduce/recheck upstream London keep-count and standard-bottom
  policy concerns before an affected baseline. No policy correction is bundled.
- **F4-E1-T5:** qualify native worker continued mutation/cancellation separately;
  observation retirement does not stop engine work.
- **F4/F5:** settle benchmark population/arms/budgets and pilot objective/data
  contracts before campaigns or learning. Regression seeds are not held-out data.
- **F2-E6:** larger/independent-host/CPU/peak claims retain their existing resume
  conditions; this manifest adds no optimization or measurement claim.
