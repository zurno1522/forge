# Simulation decision records

For project-level status, use the [five-priority learning roadmap](Simulation-Learning-Roadmap.md).
The historical recording increments below are subsystem tasks, not completion
of the project's training-contract, broader-coverage, benchmark or learner stages.

Optional inline choice contexts are documented in [the implemented partial-view profile](Simulation-Input-Context.md).

When decision collection (`sim ... -log-decisions decisions.jsonl`) or structured game tracing (`sim ... -log-game path.jsonl`) is enabled, the real game's AI emits an `AiDecisionEvent`. The desktop trace collector writes it as `AI_DECISION` in the same JSONL stream as game events. The AI has no file-writing dependency. These observational events do not use the rules-event visitor or change engine event ordering.

The version 1 parent decision covers play selection with an empty stack during the acting player's own first or second main phase, including lands, spells, abilities and passing. Optional capabilities add evaluation target pools and standalone target, trigger, mode, numeric/X and payment observations, including callbacks outside the parent decision's phase. Coverage remains partial: there is no complete target/mode/payment, mulligan, combat or reactive-priority decision space. Recording is off by default outside traced simulations and suppressed for simulation copies. The AI's existing policy and candidate limits remain in place; the initial observation is captured before its thinking deadline starts. Per-pool capture adds bounded work during evaluation.

Each record retains the usual `game`, `eventIndex`, `turn`, and `phase` envelope, with a nested `decision` object:

- `decisionSchemaVersion`: currently 1.
- `decisionId`: player ID plus a sequence allocated by the game. Join with the run/game identifiers, rather than treating this as globally unique.
- `playerId` and `decisionType` (`MAIN_PHASE_PLAY_SELECTION`).
- `observation`: captured before evaluation, with phase/turn/player, player life totals, hand/library counts, visible cards in public zones and the acting player's hand, and floating mana colors. Visible card details include types, mana cost, creature stats and counters.
- `candidates`: ordered assessment records from the evaluation paths actually visited, with ability/source identifiers and the existing `AiPlayDecision` reason where available. Strategic skips and pre-evaluation filtering have separate labels. The same ability may be assessed more than once. Legacy land fast paths and some combo paths may select an action without candidate assessment rows. New land records contain per-card `LAND_OPTION` rows at the `LAND_SHORTLIST` stage, with `heuristicDefault` and `searchOffered` flags. Uninstantiated land options intentionally have no `abilityId`; match land choices by `sourceId` and kind. These rows are options, not rejections, and do not enumerate every alternative face or payment choice.
- `selection`: `PLAY`, `PASS_PRIORITY`, or `NO_ACTION` on a selection error; `selectedActions` records what the AI returned. New records declare `actionExecutionSchemaVersion: 1` and assign each selected action an `actionId` for joining its execution records.
- `status`: `COMPLETED`, `AI_TIMEOUT`, `EVALUATION_TIMEOUT`, `EVALUATION_ERROR`, or `ERROR`. The legacy main-phase recorder also uses `EVALUATION_TIMEOUT` when a game cancellation interrupts the wait. Check [game and worker evidence](learning/Commander-Runner-Qualification.md#player-deadlines-in-the-matched-screen) before attributing it to a player deadline. An interrupted evaluation can still return a partial choice. Do not treat a timeout pass as an ordinary training example.
- `elapsedNanos`: selection-record construction and thinking time, excluding writing the final event.
- Optional `search`: summary of the current flat Monte Carlo result (reason, whether rollouts decided it, evaluated-candidate count, rollout count and duration). This is not a per-candidate score distribution; search scores are not exported in v1.

`candidateCoverage` explicitly reads `OBSERVED_EVALUATIONS_NOT_ALL_LEGAL_ACTIONS`. Existing strategy filters, early exits, and limits mean this is neither an exhaustive legal-action set nor a legal-action mask. Rejections can reflect strategic preference or inability to pay, not rules illegality. Passing does not mean no legal play existed.

`observationCoverage` is `PARTIAL_PLAYER_VIEW_V1`. Opponent hands and all library identities/orders are omitted; face-down identities are conservatively masked, even if the acting player could inspect them. Other-player revealed hands, remembered reveals, detailed mana restrictions, player counters, commander-damage history, and delayed effects are not fully represented. This observation is not yet a complete training state.

Payloads contain frozen JSON values rather than mutable engine/card objects. Worker evaluation captures its own recorder, and a closed recorder ignores late assessments. Collector write/translation failures remain visible through the existing trace failure reporting.

The surrounding diagnostic stream can contain privileged information: training consumers must explicitly use `decision.observation`, rather than feeding every trace field to a policy. Outcomes and engine/deck/build metadata live in the existing run/game records. Administrative game timeouts and errors must be excluded or censored when constructing training outcome labels. Execution linkage is described below; it does not assign per-action rewards.

Standalone collection and export are described in [the exporter guide](../../tools/decision-records/README.md). The decision-only stream includes run/deck/pilot metadata and game outcomes so an exporter can produce a report without any full trace. Full and filtered outputs can be enabled together with different paths. The filtered header declares shared event indices when applicable; no recorded events are reordered.

Candidate assessments can optionally include `assessmentDetail`: a reason code and, for card-handler rejections, the handler name, its original assessment and integer `handlerRating`. Codes distinguish `PREVIOUS_CAST_FAILED_THIS_TURN`, `AI_SPECIFIC_RESTRICTION`, `NO_PLAYABLE_CARD_FACE`, `CANNOT_PAY_COST`, `RESERVED_TAP_RESOURCES`, `CARD_AI_DECLINED` and `CARD_AI_RATING_TOO_LOW`. The outer assessment and AI approval thresholds are unchanged. Handler details are suppressed for masked source identities, and details remain attached to their originating evaluation even after cancellation. Old records without these fields remain valid.

`MissingPhaseRestrictions` is an existing card-handler assessment label for a failed phase check; it does not by itself establish that a card script is missing configuration. Handler assessments explain the handler's return value, while the outer assessment preserves the controller's original result.

Engine IDs and event indices use 64-bit integers; composed decision/action IDs remain strings. See [identifier widths and compatibility](Simulation-Identifier-Widths.md), including multiplayer versioning and consumer integer requirements.

## Observed subordinate target-planning choices

Priority 1 remains in progress. New `AI_DECISION.decision` objects declare `subordinateChoiceSchemaVersion: 1`, `subordinateChoiceCoverage: OBSERVED_HEURISTIC_TARGET_POOLS_V1`, and a `subordinateChoices` array. The records remain inside the parent decision because the observed operations occur during candidate evaluation, before action IDs exist. No extra engine events are emitted or reordered. Full and filtered output retain identical choice data, and exports preserve it within the existing decision object.

The adapters wrap existing chooser calls in `DestroyAi` and `DamageDealAi`. They observe the list already passed to that chooser and invoke the same chooser once on the same original list. They do not enumerate legal actions, rerun the chooser, add randomness, change scoring or apply new legality checks. Pool references are captured before that wrapped call; later mutations of the list or cards cannot change the emitted snapshot.

| Field | Meaning |
| --- | --- |
| `choiceId`, `choiceSchemaVersion` | Opaque choice ID scoped to the parent decision, schema version 1. Current IDs compose the parent ID with a target-choice ordinal; do not parse them for joins. |
| `choiceType`, `stage` | `TARGET_POOL_SELECTION` at `CANDIDATE_EVALUATION`. This is a planning/heuristic observation, not an execution claim. |
| `chooserPlayerId` | The AI player making the observed evaluation, matching the parent decision. |
| `candidateAbilityId`, `candidateIndex` | Candidate identity and nullable index into the parent's assessment array. Repeated evaluations have distinct indices. Cancellation can leave no completed assessment. |
| `abilityId`, `sourceId` | Actual evaluated ability (which can be a sub-ability) and its source card. |
| `candidateActionId` | Nullable link only when that exact candidate object is returned in the parent's selected actions. It does not prove the pool recommendation was committed or executed. No root-lineage/card-name matching is attempted. |
| `boundary`, `purpose` | Identifies the wrapped operation. Current purposes distinguish `TARGET_RECOMMENDATION`, `OPPONENT_PREFERENCE`, and `MASKED_TARGET_PLANNING`. Source-specific boundary/purpose information is masked for hidden source identities. Older choice records may omit `purpose`. |
| `optionCoverage` | `OBSERVED_HEURISTIC_POOL_NOT_ALL_LEGAL_TARGET_SETS`. This is not a complete legal-action mask or an assertion that every entry is a legal spell target. |
| `options`, `priorTargets` | Ordered identity-only references for the observed pool and targets already present on this particular ability when the helper was called. Prior targets are not the entire ability-chain history. |
| `selected`, `selectedOptionIndex` | Actual returned identity and its unique matching index within the captured pool, or null when no unique observed index is available. |
| `status` | `SELECTED` for one observed match; `DECLINED` when the helper returned null; `OUTSIDE_OBSERVED_POOL` or `AMBIGUOUS_MATCH` when the identity has zero or multiple observed matches; `ERROR` when the helper threw; `INCOMPLETE` if the parent published before return. |

Card references contain `{type: CARD, id, gameTimestamp}`; player references contain `{type: PLAYER, id}`; ability references contain `{type: SPELL_ABILITY, id, stackId}`, with nullable stack ID. They carry no names, descriptions, rendered prompts or raw script text. Choice IDs remain strings, and engine identifiers/timestamps remain 64-bit values.

`DAMAGE_OPPONENT_POOL` observes the existing preference for an opponent whose board/life total the damage heuristic will consider. The preferred player need not become a spell target: the AI may subsequently choose a creature. Removal pools and damage killable/fallback/planeswalker pools similarly record recommendations that later logic may decline or replace. Compare them with `finalizedTargets` to inspect differences; matching identities alone does not establish which of several evaluations caused a committed target.

Capture retains at most 128 pool records per parent and a 256-entry prefix of each options/prior-target list. New records declare boolean `optionsTruncated` and `priorTargetsTruncated`; false means the observed helper list was captured in full, not that all legal target sets were enumerated. A chosen object outside a retained prefix is still recorded, with no invented index. `subordinateChoiceOmissions` records nonnegative `budget` and `interrupted` counts. Missing truncation/omission declarations in earlier choice records remain unavailable rather than inferred complete/zero. These metadata fields are additive to subordinate schema 1.

Pool traversal occurs outside the recorder monitor and stops when the parent closes or the evaluation thread is interrupted. Publication can close a timed-out parent without waiting for pool enumeration; snapshots still in flight at publication are counted as interrupted omissions. A recorded pool whose chooser has not yet returned instead retains `INCOMPLETE`. Late capture results/errors cannot mutate that decision or poison a later one. Active capture failures use the existing Game observation-failure channel without changing the chooser's return/exception. These safeguards bound additional pool-capture state; they do not bound the pre-existing observation/candidate graphs or guarantee an untrusted blocking iterator will terminate.

Exporter validation checks the nested schemas, identity/index consistency, exact selected-candidate links, status/index relationships, masked-source boundaries, truncation and omission metadata. Reports distinguish declared/legacy coverage, pool types/purposes, return statuses, captured sizes, budget/interruption omissions and unavailable metadata. Presence of a pool record on a selected targeted action is counted separately from complete choice coverage. Choices remain `trainingReady=false` through their parent dataset row; no choice reward or downstream-effect attribution is assigned.

Remaining scope: execution-time and delegated target choices; retargeting, triggers and copies; other AI handlers; per-option scores/reasons and complete legal sets; modes, announced-X decisions and payment decisions. Observation timestamps still need their own contract before assuming a complete option-to-observation incarnation join. The [collection/export guide](../../tools/decision-records/README.md) describes standalone analysis.

### Target-choice commit review, 2026-11-19

The first implementation is `1b15a89e0c3`; post-commit review produced `2291f2278a1`. Review found that traversing pools under the parent recorder's monitor could block timeout publication, and that capturing arbitrary pool/record counts could add unbounded state. Three regression cases failed on the first commit and passed after the fix: blocked enumeration with a late snapshot failure, a pool exceeding the reference limit, and more chooser calls than the record budget. All original chooser calls still execute. Review also separated opponent preferences from target recommendations and made example sampling include sparse choice records. No rules fix is claimed.

Final validation passed 2,426 desktop cases (six skipped), 23 GUI cases, 23 game cases and 65 Python exporter tests, with no failures/errors. Ten legacy inputs produced all six export files byte-for-byte identically to the pre-feature exporter. See [the evidence manifest](assessments/Subordinate-Targets/manifest.json) and [legacy comparison](assessments/Subordinate-Targets/legacy-equivalence.json).

Eight fresh recorded games completed normally, producing 471 decisions and 38 pool records. Full and filtered inputs produced byte-identical datasets, examples and validation files; their coverage JSON differed only in source-record count. Every full game retained pregame shuffles before `GAME_STARTED`. Coverage and provenance reports retain the actual input count/kind/hash. See [runtime validation](assessments/Subordinate-Targets/validation.json).

| Workload | Games | Decisions | Pool records | Exact pool presence / selected targeted actions | Target-recommendation presence |
| --- | ---: | ---: | ---: | ---: | ---: |
| Black removal / green, heuristic, seed 12031 | 3 | 194 | 8 | 2 / 4 | 2 / 4 |
| Red / green, heuristic, seed 7451 | 3 | 173 | 30 | 1 / 1 | 0 / 1 |
| Doctor Who / Ur-Dragon, heuristic, seed 31002 | 1 | 49 | 0 | 0 / 0 | 0 / 0 |
| Doctor Who / Ur-Dragon, Monte Carlo, seed 31003 | 1 | 55 | 0 | 0 / 1 | 0 / 1 |

These denominators cover selected actions with an observed targeted stack snapshot, not every decision or subordinate operation. The red records are opponent preferences. Uncovered selections include two Sign in Blood player targets and The Reality Chip's reconfigure target. Zero pools in the Commander samples do not establish absence of choices. All recorded pools were captured in full, with no budget/interruption omissions. The three black games also matched an unrecorded control's winners and turns; this does not establish identical action sequences. The Monte Carlo run reported zero rollout failures and one slow-card exclusion for Yasmin Khan. It produced 17 main-phase search summaries; console totals also include reactive search.

An [actual message example](assessments/Subordinate-Targets/actual-example.json) contains the complete parent decision and its linked stack-addition projection. Befoul's helper selected index 6 from nine observed card identities. Its exact candidate later stacked with the same target. This example illustrates the data, not a general inference rule connecting a recommendation to execution.

The [producer-cost control](assessments/Subordinate-Targets/producer-cost.json) measures one pool plus the existing ranking and parent capture/freeze, excluding serialization and file output. Across three rotated samples, a 30-object pool increased median calling-thread CPU from 764.9 to 791.8 microseconds and allocated bytes from 611,356 to 638,663 per iteration. A four-object pool added about 6.1 KB of allocation; its CPU difference was smaller than timing noise. Capture runs inside the AI's evaluation deadline. These shared-host measurements do not guarantee identical search work, bounded whole-game memory, or timing-neutral gameplay.

At the first target-pool review, the remaining priority-1 work was (see the combined batch review below for current status):

| Order | Gap | Completion evidence |
| --- | --- | --- |
| 1 | Execution and delegation provenance | Distinguish evaluation recommendations from committed/execution-time choices, record who chooses when control is delegated, and link retarget/copy/trigger choices without inferring causation from matching target IDs. Preserve explicit unknown cases. |
| 2 | More target handlers and branches | Add observed choice boundaries for uncovered draw/player targeting, attachment/reconfigure, change-zone, pump/fight and special-case paths. Exercise real multi-option choices; report presence separately from complete coverage. |
| 3 | Modes | Record observed mode options and selections, including repeats/nesting; join the choice to committed modes while retaining changed or abandoned evaluations. Existing finalized snapshots alone are insufficient. |
| 4 | X and payment decisions | Record the available observed number/range and actual selections, then actual payment choices with provenance. Do not turn spent mana or partial accounting fields into invented alternatives. |

The separate observation/visibility contract must establish how option identities and card incarnations join to the player's state. Per-option values/reasons, complete legal sets and per-choice rewards are also absent. Priority 1 remains **in progress**, and dataset rows remain `trainingReady=false`.

### Committed target-choice provenance

The 2026-11-20 follow-up links explicit target additions from the observed removal/damage helper results to the committed stored plan. New parent decisions declare `targetChoiceProvenanceSchemaVersion: 1`. A linked `STACK_ADDED` can include a `targetChoiceProvenance` snapshot alongside the unchanged `finalizedTargets`. The snapshot is captured synchronously at event emission and retained in both streams and exported engine-event projections. No additional event is emitted, and no legality check or chooser is rerun.

| Field | Meaning |
| --- | --- |
| `schemaVersion`, `coverage` | Version 1, `EXPLICIT_TARGET_ADDITIONS_V1`. Coverage is limited to instrumented additions, not all target choices. |
| `abilities` | Ordered root/sub-ability prefix aligned with `finalizedTargets.abilities`. Each `abilityId` is the executed ability ID, which can differ from the evaluated ID after copying. |
| `abilities[].targetChoices` | Ordered prefix aligned with that ability's finalized target slots. An entry is null when no explicit origin is established, or `{choiceId, chooserPlayerId, stage}` when one is established. |
| `choiceId` | References an existing subordinate choice on this action's parent decision, scoped by run and game. The exact candidate must have been selected. Repeated assessments retain distinct choice IDs. |
| `chooserPlayerId`, `stage` | The origin's recorded chooser and `CANDIDATE_EVALUATION` stage. This identifies the evaluation that supplied the stored target; it does not claim a new execution-time choice occurred. |
| `abilitiesTruncated`, `abilities[].targetsTruncated` | Explicit prefix flags: at most 128 ability groups and 256 target slots per group. Omitted slots remain unobserved. |

The AI passes a token for the particular helper invocation to the existing target-addition site. The token can establish provenance once; it cannot attribute repeated additions by matching an object ID. Substituted targets, uninstrumented additions, known delegation and changed incarnations remain unknown. Direct player preferences do not become target origins. Without an observed stack addition, no committed-stack snapshot is inferred.

`TargetChoices` supplies an opaque, lazily allocated identity for its ordered list state. Its engine clone preserves that identity until a mutation attempt, including iterator writes, invalidates it. Resetting targets or removing and readding the same object cannot restore an origin by value equality. Divided allocations do not change this marker: it describes ordered target identities, not allocation choices. The marker contains no IDs, metadata, or references to an AI, recorder, game or previous plan. All choice data lives in a bounded AI-owned registry. On selection, only origins belonging to that exact candidate and its current plan are retained; a different candidate sharing the same target list does not inherit an origin. The action tracker releases its registry when the attempt terminates or the observation session retires.

A null origin means unknown, not that no decision occurred. A missing/null provenance snapshot means unavailable/legacy data. The exporter checks declarations, prefix flags, ability/slot alignment, chooser/stage, exact selected-candidate ownership, and the committed identity including card incarnation. Identity comparison validates an explicit link; it never creates one. Reports count `EXPLICIT_EVALUATION_ADDITION`, `UNKNOWN` and `TRUNCATED` target slots separately from earlier pool-presence metrics. Dataset rows remain `trainingReady=false`.

Remaining scope includes new execution-time selections, delegated choice records, retargeting, effect copies/triggers, other handlers and removal special branches, mode/X/payment choices, and the observation-state identity contract. This closes recommendation-to-commit attribution for unchanged plans at the instrumented additions; it does not complete target-choice coverage or priority 1.

#### Target-provenance commit review, 2026-11-20

Implementation commit: `425c5feaa15`. Review exercised repeated equal recommendations, reset/reselect, substitutions, target incarnation changes, engine execution copies, list/iterator mutations, cancellation, delegated targeting and shared plans from a different selected candidate. The shared-plan case required restricting origins to the exact selected candidate. The opaque engine cache is transient. Export validation retains only the required origin fields in action state instead of copying entire option pools again. No further correctness defect was reproduced in the final validation; the coverage gaps below remain explicit.

The full desktop reactor passed 2,456 cases (six skipped), plus 23 GUI and 23 game cases, with zero failures/errors. After the final transient-cache modifier, the focused suite passed all 96 cases. All 70 exporter tests pass. Against `0ed35f0c4ee`, all six export files remained byte-identical on 13 pre-provenance input cases, including the earlier target-pool capability. See [the evidence manifest](assessments/Target-Provenance/manifest.json) and [compatibility results](assessments/Target-Provenance/compatibility.json).

Eight final games completed normally, with 477 decisions, 87 pool records and 20 committed target slots. Fifteen slots have an explicit evaluation-addition origin; five are unknown. These are sample counts, not a complete-coverage rate. No provenance prefix was truncated. Full/filtered inputs produced byte-identical datasets, examples and validation files, and coverage JSON differed only in source-record counts. All eight full streams retained shuffles before `GAME_STARTED`. See [runtime validation and exact seeds](assessments/Target-Provenance/validation.json).

| Workload | Games | Decisions | Pool records | Explicit target origins | Unknown target slots |
| --- | ---: | ---: | ---: | ---: | ---: |
| Black removal / green, heuristic | 3 | 194 | 8 | 2 | 2 |
| Sorcery damage / green, heuristic | 3 | 178 | 79 | 13 | 2 |
| Doctor Who / Ur-Dragon, heuristic | 1 | 49 | 0 | 0 | 0 |
| Doctor Who / Ur-Dragon, Monte Carlo | 1 | 56 | 0 | 0 | 1 |

The unknown slots are two Sign in Blood player targets, two Firebolt player targets and The Reality Chip's reconfigure target. They identify concrete next coverage work: draw/player targeting, actual player-burn selections and attachment/reconfigure targeting. Opponent preferences alone still do not establish an origin. The Monte Carlo run reported zero rollout failures and zero unsimulatable-card entries; that single result does not establish complete simulator support. The black games matched unrecorded controls' winners and turns. An [actual Befoul message and linked stack addition](assessments/Target-Provenance/actual-example.json) show the explicit choice ID on the committed target slot.

The [producer-cost control](assessments/Target-Provenance/producer-cost.json) compares the same ranking, parent capture, actual addition and final origin snapshot with and without recorded pool/origin capture. Median calling-thread CPU was 466.1 versus 667.6 microseconds for four options, and 1,825.2 versus 2,153.4 microseconds for 30 options. Additional allocation was about 7.7 KB and 28.7 KB per iteration. This small shared-host probe excludes serialization/file output and engine execution copies. It measures the whole pool/origin capture feature, not provenance alone, and does not guarantee timing-neutral gameplay or worst-case latency. The exact new declaration/snapshot fields accounted for 0.67–1.15% of sampled full-stream bytes, excluding the preceding increment's pool records.

Next is broader target coverage at the concrete uncovered sites above. Recording a new execution-time or delegated selection, retargeting, effect copies/triggers, modes, X, payments and complete observation-state joins remain separate gaps. The marker adds an engine API and iterator wrappers, so an upstream proposal still needs API/performance review even though the engine holds no learning IDs. Priority 1 remains in progress.

### Five-task implementation follow-up, 2026-11-20

The authorized order is broader targeting, additional choice stages, modes, X, then payments. Those five increments are implemented in separate commits. The combined validation and gap review below distinguishes completed contracts from remaining coverage.

Draw/player targeting now records `DRAW_PLAYER_POOL` at the existing addition branches, including self, opponent/ally, lethal draw/life/poison and mandatory fallbacks. It observes the existing `players` list without enumerating targets again. `poolSnapshotTiming: AT_TARGET_ADDITION` distinguishes a snapshot taken after the heuristic chose its result from the older before-chooser pool snapshots. This records available identities, not evidence that every option was scored. Real Sign in Blood regressions cover self-draw and lethal opponent targeting, with explicit target origins. The focused 50-case Java suite and 71 exporter tests pass.

Player burn now records `DAMAGE_PLAYER_POOL` at the existing main damage-selection additions, including the PowerDmg and OppAtTenLife branches. The original opponent-preference record remains distinct. A real three-player Firebolt regression verifies that the committed target origin points to the addition record, not the earlier preference. The 21 target-recorder cases and 72 exporter tests pass. Mandatory-trigger fallbacks remain part of the additional-stage work, not a claim of exhaustive damage-handler coverage.

Attachment preference now carries a particular `ATTACH_CARD_POOL` or `ATTACH_PLAYER_POOL` selection token to its original target addition. Existing filtering, AI memory, equipment-movement gates and random fallbacks are preserved. A mandatory fallback records its existing shuffled list at addition time instead of attributing an earlier declined recommendation. Real Swiftfoot Boots and The Reality Chip regressions verify legal friendly choices and explicit origins. The focused 53-case Java suite passes. Other attachment paths remain explicitly outside these helper boundaries; the additional-stage result records will cover controller-level targeting outcomes.

### Payment choices

`PAYMENT_DECISION` wraps the existing AI cost visitor at the engine's `CostDecisionMakerBase.decide` boundary. The default implementation calls the same visitor once; only the AI override observes it. Both `payCost` and `payComputerCosts` retain their original cost ordering, collection, payment and refund behavior. A `COMPLETED` visitor is a **proposal**, not a claim that payment succeeded. A later cost can decline or fail. Cost codes come from a fixed whitelist; raw cost scripts, prompts and arbitrary class names are excluded.

The proposal contains the raw `decisionCount`, capped identity-only card/player/ability lists, nullable mana and color selections, and explicit `unrecordedDetails` flags for type text, counter tables and conversion matrices. `decisionCount` is not the number of selected cards or a total amount paid. `PaymentDecision.mana` is the visitor's mana field, not a fabricated spent-mana history. Each list retains at most 256 entries and declares truncation; null differs from an observed empty list.

`PAYMENT_CARD_SELECTION` records existing discard and sacrifice helper pools before their original selection mutates them, and the filtered/sorted exile pool before its selected prefix is returned. These helpers can also supply recommendations outside a payment; their actual stage and parent choice distinguish those calls. The pool is an observed heuristic input, not every legal payment plan. Insufficient pools that return before selection remain visible through the outer declined visitor without an invented pool record.

`PAYMENT_MANA` observes actual auto-payment attempts, excluding affordability previews. Its result reports whether the routine returned and whether its mutable requirement is satisfied, plus the returned mana-ability prefix. A null routine result is `DECLINED`; it does not prove no resources were touched. This routine outcome is distinct from finalized engine payment facts. `PAYMENT_MANA_SELECTION` retains an existing mana-pool option list and its actual selected mana only when a live callback supplies the same player's ability context. Calls without that context preserve the original choice and remain unrecorded. Records never infer auto-tap alternatives from spent mana.

The exporter validates these typed inputs/results and reports cost kinds, observed coverage, unavailable details and mana routine outcomes. Parent IDs come from active callback scope or exact action/assessment identity. A card/resource identity match alone does not establish that a later engine payment used that particular proposal. Hidden-source callbacks retain the existing masked envelope. Full observations and legal alternatives for all costs, counter allocation, conversion-matrix semantics and per-option scores remain outside this increment.

### Standalone subordinate-choice lifecycles

The V1 container, and unchanged V1 rows inside container 2, emit immutable `AI_SUBORDINATE_CHOICE` events. A `STARTED` contains `choiceSchemaVersion: 1`, an opaque process-wide 64-bit-sequence-based `choiceId`, nullable `parentChoiceId`, `choiceType`, whitelisted `boundary`, explicit `stage`, actual `chooserPlayerId`/`chooserKind`, ability/source IDs, nullable decision/action/candidate/assessment IDs, nullable `resolvingAbilityId`, and structured `options`. A terminal repeats only the schema/choice ID with `COMPLETED`, `DECLINED` or `ERROR`, a structured/null `selection` and elapsed wall nanoseconds including capture overhead. No prompt, exception message, card name or raw script is included. A hidden source masks the choice type, boundary, options and selection.

Execution/delegated/controller targeting records preserve the actual returned acceptance flag and ordered final target plan. Effect-copy retargeting preserves its actual final plan, including the engine's fallback to the old plan. The existing unsupported generic retarget operation is a `DECLINED` result; no AI behavior is added. The plan's prior targets are explicitly `PRIOR_TARGET_PLAN_ONLY`, not legal alternatives. The existing heuristic pool wrappers also record standalone pool/return observations when no evaluation recorder owns them. They inherit their active callback's stage and `parentChoiceId`. Options are capped at 256 identities and plans at 128 ability groups/256 targets each, with explicit prefix flags.

Parent links come only from an active exact action alias or the matching evaluation context. Only assessments referenced by a standalone choice acquire an opaque `assessmentId`, allowing repeated evaluations to remain distinct without adding IDs to every assessment. Nested callbacks have explicit parent-choice links, with thread scope restored on return/error. Cancelled evaluation workers cannot emit later results or new unlinked choices into subsequent decisions. Missing parents and missing per-slot provenance remain unknown; the recorder does not match by card names, values or transitive ability roots. Callback completion is not proof of execution or resolution. No choice reward is assigned.

The exporter validates lifecycles and parent/assessment references, including a choice emitted before its parent decision. Its private spool indexes candidate/assessment identities separately from choice payloads. The optional seventh output, `choices.jsonl` (`choiceDatasetSchemaVersion: 1`), retains complete or interrupted lifecycles even without a main-phase decision. Setup choices, post-outcome records, errors, aborted/administrative games and interrupted evaluations are censored; interrupted choices remain `INCOMPLETE`. The six legacy outputs remain unchanged for inputs without this capability. Both stream modes preserve these events at the original emission positions.

Task 2 validation: 78 focused Java cases passed before the final stage-inheritance guard, followed by 48 focused cases on the release version; all 83 exporter tests pass. Regressions cover delegated actor/action separation at a public casting boundary, source masking, original callback errors/results, immutable before/after plans, disabled/copied games, cancellation and late calls, nested scopes, distinct repeated assessments, full/filtered event ordering, standalone exports, pre-parent references, prefix matching, censoring, and a race on the seventh output file. Modes, X and payment decision adapters are the next three increments; standalone records remain observational and do not imply full action/option coverage.

Normal simultaneous/static trigger preparation additionally emits `TRIGGER_PREPARATION_RESULT` at stage/boundary `TRIGGER_PREPARATION`. It retains the callback's accepted result and before/after target plan, including a non-targeted trigger's empty plan. Nested mode, target and numeric helpers inherit that actual preparation stage. Human target delegation inside this path gets its own chooser record; AI delegation uses the receiving controller's existing wrapper. This records preparation, not whether the trigger eventually resolves or whether its plan was strategically correct.

### Mode choices

`MODE_SELECTION` observes both `CHARM_MODE_HEURISTIC` evaluation and the `CONTROLLER_MODES` callback, using the standalone lifecycle above. Options have `coverage: OBSERVED_MODE_OPTIONS`, ordered identity-only `items`, `min`, `max`, `allowRepeat` and a `truncated` flag. Each offered mode has its engine `abilityId`, offered-list `optionIndex`, and nullable `definitionIndex` into the root's original `Choices` list. Offered indices can differ from definition indices after the engine filters options. The committed `finalizedModes.optionIndex` uses the definition namespace; never join it directly to an offered-list ordinal.

The result records `available`, ordered `modes`, `selectedCount`, `truncated`, and nullable `accepted`. Acceptance is the heuristic's returned willingness when available, not execution success; controller callbacks leave it unknown. Null callback returns remain `DECLINED`, an empty available plan differs from unavailable selection, and changed/rejected evaluations remain in their original context. The evaluator's existing sorting/chaining is preserved; this records its stored plan, not an invented ranking order. Repeated selections remain repeated. Option/definition indices are assigned only for unique exact object identities; copies and ambiguities remain null. Mutable `CharmOrder` tags and rendered descriptions are not join keys. Offered and selected prefixes retain at most 256 modes, with the actual selected count preserved.

Task 3 validation: 54 focused Java cases and all 86 exporter tests pass. Tests cover actual Azorius Charm evaluation, repeated selections, mutated input lists, offered/definition index differences, copied/unmapped modes, null versus empty returns, large-prefix counts and strict identity/privacy validation. Coverage reports count exact versus unmapped offered links, definition availability, observed/unavailable plans, prefix capture and repeated captured references. No AI mode policy, random ordering or mode legality checks were added. X and payments are the next two increments.

### Numeric and X choices

`NUMBER_SELECTION` records the three numeric controller callbacks and nullable numeric announcements. Its options contain either `OBSERVED_RANGE` with the supplied integer minimum/maximum, or `OBSERVED_DISCRETE_OPTIONS` with a 256-entry prefix and truncation flag. Results preserve the actual integer, a unique captured discrete `optionIndex` where available, and `domainMatch`. Duplicate values are ambiguous; a return outside a captured prefix remains outside that prefix, not an assertion of rules illegality. A return outside the supplied range is also retained rather than clamped. Null announcement results are `DECLINED`, distinct from zero. Prompts and raw announce strings are excluded.

`X_SELECTION` observes the common maximum-X heuristic at its final setter, after the original algorithm has computed its cost/target upper bound and strategic preference. `MAX_X_HEURISTIC` options use `HEURISTIC_BOUND_NOT_LEGAL_SET` when a bound was actually computed. The original temporary AIXMax workspace setter is preserved. Existing draw/damage refinements use `X_ANNOUNCEMENT_REFINEMENT`, recording `OBSERVED_SELECTION_ONLY` and the previous value, with unavailable alternatives left null. No mana-payment inference or additional affordability/legality enumeration is performed. These evaluation-time values are proposals and refinements, not proof of what eventually executes.

Visible mana-X candidate/selected-action snapshots also retain nullable `evaluatedX`, the observed root X field at that boundary. This records outcomes of selectors outside the instrumented common helpers without inventing their options. Hidden source identities do not gain an X-presence/value leak. The committed `finalizedX` snapshot remains authoritative for the eventual stack value; no event is linked to it by numeric equality. Reports count observed numeric domains, return matches, zero/nonzero values and evaluated-X availability.

Task 4 validation: 61 focused Java cases and 89 exporter tests pass. Real Fireball and Hangarback Walker tests distinguish available mana from selected X, including two mana-cost X symbols and an explicit zero. Other cases cover actual refinement setters, final evaluation snapshots, nullable announcements, unexpected range returns, truncated discrete offers and duplicate values. Full legal numeric sets and exact provenance for every card-specific setter remain outside these observed-boundary contracts. Payment decisions are the final increment in this batch.

### Combined batch validation and gap review, 2026-11-20

The five agreed increments are complete for their stated observation boundaries. Priority 1 still has broader coverage and observation-contract work; it is **not** a complete legal decision space or a learning pilot. Each task has its own commits, and fixes found in the combined review are separate commits.

| Task | Implementation commits | Completed contract | Remaining coverage |
| --- | --- | --- | --- |
| Broader targeting | `7d000609459`, `3a783d997ff`, `6c97734c35c` | Existing draw/player, burn-player and attachment/reconfigure pools; actual additions carry their specific evaluation origins. Real card regressions exercise each path. | Other target handlers and special branches; direct search target replacement/restoration. |
| Additional stages | `209ab4812ed`, review fix `77bbd39dd7b` | Independent start/terminal lifecycles, exact assessment/action context, actual delegated chooser, nested callbacks, trigger preparation and copy/retarget results. Interrupted parents and missing context remain explicit. | Not every controller/heuristic boundary is instrumented. `CONTROLLER_CALLBACK` is the fallback context, not evidence of execution. Unsupported generic AI retargeting still declines. |
| Modes | `aaf44f061d4`, report fix `27da639153c` | Existing offered options and actual stored/returned plans, distinct offered/definition indices, repeats, null/empty/unmapped plans and capped prefixes. | No guessed commit origin for copied or replaced plans, exhaustive mode combinations or per-option values. |
| Numeric/X | `46ebe3ffcec` | Supplied numeric ranges/options, common actual X bounds/setters and selected draw/damage refinements, including zero and unknown alternatives. | Other card-specific setters and full legal numeric domains; equal X values are not causal links. |
| Payments | `1afa3cc90dc` | Cost-visitor proposals, existing card pools, actual auto-mana routine outcomes and context-backed mana-pool callbacks. Proposal, routine outcome and finalized payment facts remain distinct. | Full alternative plans, all card-selection helpers, typed counter allocations/type text/conversion matrices and mana-pool calls without an ability context. |

Combined review also found and fixed a protocol-validation gap (`0589ecb30d5`): a valid choice type could be paired with another callback's boundary. The mode-report regression failed before its fix: an unavailable plan was counted as `FULL_LIST`. It now reports `UNAVAILABLE`; a valid empty plan still reports a fully captured list. The normal-trigger regression likewise failed before `77bbd39dd7b` and passed afterward; it exercises Flametongue Kavu through the simultaneous-trigger controller path, rather than calling the recorder alone. These were defects in the branch's observational feature, not new upstream engine defects.

Final validation passed **2,495 desktop tests (six skipped), 23 GUI tests, 23 game tests and 95 exporter tests**, with no failures or errors. The [evidence manifest](assessments/Subordinate-Choices/manifest.json) records source versions and log/artifact hashes.

[Runtime evidence](assessments/Subordinate-Choices/validation.json) covers **11 recorded games, 609 decisions and 2,701 standalone choices** on clean production revision `77bbd39dd7b`. All games finished normally. All full/filtered pairs produced byte-identical `dataset.jsonl`, `choices.jsonl`, `examples.jsonl` and `validation.json`; coverage reports agree except for source-record count. Every full game retained two pregame shuffles before `GAME_STARTED`. There were no censored/incomplete/error choices, truncated standalone prefixes or target-pool budget/interruption omissions in this sample. There were 14 declined callbacks, retained separately from errors. These are sampled observations, not an exhaustive coverage rate.

| Scenario | Games / seed / pilot | Decisions | Standalone choices | Explicit / unknown committed target slots |
| --- | --- | ---: | ---: | ---: |
| Black / green | 3 / 12031 / heuristic | 194 | 491 | 4 / 0 |
| Damage / green | 3 / 12032 / heuristic | 178 | 587 | 15 / 0 |
| Doctor Who / Ur-Dragon | 1 / 31002 / heuristic | 49 | 236 | 0 / 0 |
| Doctor Who / Ur-Dragon | 1 / 31003 / Monte Carlo | 56 | 334 | 0 / 1 |
| Modal-X-payment / green | 3 / 13001 / heuristic | 132 | 1,053 | 4 / 0 |

The last deck is [the committed fixture](../../tools/trace-test-decks/choice-modal-x.dck). It produced 237 mode observations (92 available plans, 145 unavailable), 35 X selections including 12 explicit zeros, and five numeric choices. The complete sample contains 1,089 cost-visitor proposals, 680 auto-mana routine observations, ten existing card-pool selections and 57 trigger-preparation results. Zero standalone mana-pool selections appeared; those and delegation/copy/unsupported-retarget callbacks have focused test coverage, not demonstrated live coverage in these games. Multiple observations may describe the same planned action; counts do not represent unique executed choices.

The remaining unknown slot is [The Reality Chip's reconfigure target](assessments/Subordinate-Choices/unknown-target-example.json) in the Monte Carlo run. Its initial attachment recommendation is recorded. Search revalidation and fallback can rebuild a target list through direct `FlatMonteCarloPicker.applyTarget` calls, which invalidate the old plan marker. The trace establishes that the origin is unavailable; identifying the particular rebuilding boundary requires additional capture. The final matching identity does not establish its origin. That historical record remains unknown; the subsequent Monte Carlo target-operation follow-up below closes the reproduced gap with explicit capture. It was not evidence of dropped trace events. Existing mutation regressions require that equal target IDs never resurrect an earlier origin.

The black control's three winners and turn counts match the recorded run. The Monte Carlo console reports zero rollout failures and no unsimulatable-card entries; its main-phase dataset has 18 search summaries, 17 decided by rollouts. Matching outcomes do not prove identical action sequences or timing-neutral capture. Standalone events add roughly 2.53 MB across these full traces, about 0.23 MB per recorded game. This is serialized volume, not a CPU/allocation benchmark; expanded callbacks still need performance measurements before making stronger overhead claims.

[Actual messages](assessments/Subordinate-Choices/actual-examples.json) retain unmodified start/terminal events and their run metadata/source hashes, including a nonempty mode plan, zero/positive X and card/count payment proposals. [Exact workspace commands](assessments/Subordinate-Choices/commands.json) and deck metadata preserve seeds/pilots. [Legacy equivalence](assessments/Subordinate-Choices/legacy-equivalence.json) compares all six old outputs byte-for-byte on 17 pre-capability inputs, including four real trace corpora. Full logs/traces remain under `/workspace/work/five-tasks`; curated evidence is committed here.

The observation/visibility design is specified in [the contract and boundary inventory](Simulation-Observation-Contract.md). That document completes the documentation-only first stage: it defines capture timing, perspective, disclosure/identity rules and the current recording boundaries. Inline `inputContext` capture remains the next implementation stage; no new context fields are emitted yet. Per-option assessments/search values, complete legal sets, downstream-effect attribution and training/reward policy remain separate work. The engine extension for payment observation is logged as infrastructure, not an engine bug, in [the upstream PR candidates](Upstream-PR-Candidates.md#subordinate-payment-observation-boundary-2026-11-20). Engine code stores no learning IDs; callback context exists only during the synchronous call. Dataset rows remain `trainingReady=false`.

### Monte Carlo target-operation provenance

The main-phase search's final target applications and heuristic revalidation now use the owning decision recorder directly. This covers `HEURISTIC_REVALIDATION`, `RESTORE_APPROVED_TARGET`, `ROLLOUT_TARGET_OVERRIDE`, `DISCOVERED_TARGET` and `GUARD_REAIM`. The original callback executes once, including its original legality checks, existing retries, random calls and target mutations. Speculative target changes while preparing rollouts are not promoted to committed origins. Calls without an owning main-phase decision retain the original behavior without this new capture; reactive/other unowned search remains separate scope.

A parent declares `searchTargetApplicationSchemaVersion: 1` and retains a bounded `searchTargetApplications` list. Each entry contains an opaque `choiceId`, the operation/stage, actual chooser and candidate/source IDs, nullable exact `candidateActionId`, nullable requested target, before/after target plans, `changedAbilities`, and status. Its `optionCoverage` is `OBSERVED_OPERATION_NOT_ALTERNATIVES`: neither the requested target nor the before/after plans are a fabricated legal option pool. A restored target may have the same identity as its predecessor, but the actual reset/add operation establishes a new origin. Conversely, an unchanged revalidation retains the existing plan's origin.

Statuses are `ACCEPTED` or `DECLINED` for the original boolean result, `ERROR` for an original callback exception, `INCOMPLETE` when publication precedes completion, `CAPTURE_FAILED` for an unavailable result snapshot after observation failure, and `CAPTURE_INTERRUPTED` for interrupted result capture. Hidden sources use `MASKED`, with operation, requested target and both plans concealed. Original exceptions/results are preserved; observation failures use the existing Game health channel. A failed snapshot cannot publish a partially attributed plan. At most 128 operations, 128 ability groups per plan and 256 target references per group are retained; prefix flags and `searchTargetApplicationOmissions` distinguish missing capture from an empty plan. Snapshot enumeration runs outside the timeout-publication monitor, and late callbacks cannot rewrite published data.

Only parents that attempt this capture declare `targetChoiceProvenanceSchemaVersion: 2`. Their stack snapshots use `schemaVersion: 2` and `coverage: EXPLICIT_TARGET_OPERATIONS_V2`. Existing evaluation origins retain their three fields. A search origin additionally has `stage: SEARCH_TARGET_APPLICATION`, `abilityIndex` and `targetIndex`, locating the exact target in its accepted operation's observed result. Origins are attached to actual mutated plan markers, filtered by exact selected candidate object and checked again against the committed incarnation and position. Declined, hidden, unselected, delegated or subsequently mutated plans do not gain a search origin. Accepted target application does not establish successful execution or strategic value.

Parents with no new operations keep version 1. Export validation accepts both versions, verifies operation/result/selected-action links and exact result slots, rejects cross-version/private/contradictory fields, and reports search operations and `EXPLICIT_SEARCH_APPLICATION` origins separately from heuristic pool recommendations. Old consumers need an update for version 2; the change is explicit rather than assigning new meanings to version 1. This adds no engine fields, IDs or mutation hooks; all retained state belongs to the existing AI decision lifetime.

#### Monte Carlo target validation and remaining scope, 2026-11-20

Production commit `10ee653ef1b` passed 119 focused Java cases and all 102 exporter tests. The final reactor passed **2,512 desktop tests (six skipped), 23 GUI tests and 23 game tests**, with no failures or errors. The [manifest](assessments/Monte-Carlo-Targets/manifest.json) records source versions, results and artifact/log hashes. New regressions use real reconfigure execution copies, verify replacement/restoration and failed illegal applications, retain unchanged plans' original causes, exclude discarded candidates and later equal-identity mutations, and exercise disabled/copied games, hidden sources, callback errors, observer failures, capture caps and cancellation. A blocked snapshot cannot block timeout publication. A later ability's capture failure cannot publish a partial origin for an earlier ability.

[Eight fresh games](assessments/Monte-Carlo-Targets/validation.json) completed normally, yielding 550 parent decisions and 46 final search operations: 45 heuristic revalidations and one approved-target restoration. There were 45 accepted callbacks and one decline. All **22 linked committed target slots** in these games had explicit origins: 13 from search applications and nine from evaluation additions. No search capture budget/interruption omissions appeared. These are sample observations, not a complete coverage rate. All full/filtered pairs produced byte-identical datasets, standalone choices, examples and validation files, with coverage differing only in source-record count. Every game retained its pregame shuffles before `GAME_STARTED`.

| Workload | Games / seed / pilot | Decisions | Search operations | Search / evaluation / unknown target origins |
| --- | --- | ---: | ---: | ---: |
| Doctor Who / Ur-Dragon | 1 / 31003 / Monte Carlo | 57 | 6 | 1 / 0 / 0 |
| Doctor Who / Ur-Dragon | 1 / 31004 / Monte Carlo | 77 | 10 | 0 / 0 / 0 |
| Damage / green | 3 / 12032 / Monte Carlo | 222 | 30 | 12 / 5 / 0 |
| Black / green control | 3 / 12031 / heuristic | 194 | 0 | 0 / 4 / 0 |

The [actual messages](assessments/Monte-Carlo-Targets/actual-examples.json) resolve the earlier Reality Chip gap. In the seed-31003 game, turn 13, action `0:42:0`, `HEURISTIC_REVALIDATION` rebuilt the plan while retaining Laelia's identity (`id:49`, `gameTimestamp:28`). The committed slot now references `0:42:search-target:0` at result coordinates `(0,0)`. This identifies the actual observed rebuilding boundary; the earlier trace alone could not establish it. In damage game 2, turn 9, Volcanic Hammer action `0:32:0` first records a declined revalidation, then accepted `RESTORE_APPROVED_TARGET`; its committed slot references the second operation (`0:32:search-target:1`). IDs are scoped by run and game.

All three Monte Carlo workloads reported zero rollout failures. The damage workload reported six unsimulatable candidate/variant entries, each labeled `[revalidate]`, and two `heuristic-unsimulatable` fallback decisions. Those counters describe search-line revalidation refusals; this evidence does not establish a new engine exception or an observation defect. The heuristic control's winners and turns match the prior unrecorded control. Neither outcome agreement nor these samples establish identical search work, strategy equivalence or deadline-neutral capture.

[Compatibility checks](assessments/Monte-Carlo-Targets/legacy-equivalence.json) against `4739d7b469c` produced byte-identical exports on 22 previous-format inputs, including both six-file legacy exports and seven-file standalone-choice exports. [Exact commands](assessments/Monte-Carlo-Targets/commands.json), source hashes and run metadata preserve reproduction details. Raw logs and traces remain under `/workspace/work/mc-target-provenance`.

This closes the reproduced **owned main-phase Monte Carlo final-target provenance gap**. Rollout/discovered overrides and guard reaim have focused controller/engine tests; these fresh samples exercised revalidation and restoration, not every operation type. Reactive/unowned search, speculative probe histories, unrelated chooser coverage, per-option search values and the observation/visibility contract remain separate work. No AI selection policy, extra heuristic retries, engine event ordering or rules-level IDs were changed.

## Selected action execution

`AI_ACTION_EXECUTION` is a separate observational event in both full and decision-only streams. Its normal envelope contains the actual emission turn, phase, and event index. The nested `execution` object has `executionSchemaVersion: 1`, `decisionId`, `actionId`, `playerId`, the selected `abilityId`, `sourceId`, and `kind`, plus `status` and `reason`. Action IDs are the decision ID plus a zero-based selected-action ordinal; join them within their run and game. Candidate evaluations do not get action IDs.

The lifecycle is `STARTED` followed by one terminal record, or `ABANDONED` without a start:

| Status | Meaning |
| --- | --- |
| `STARTED` | The controller began executing this selected action. |
| `SUCCEEDED` | A land play completed (`LAND_PLAYED`), a spell/activation reached the stack (`STACKED`), or a mana ability's immediate activation was registered by the engine and its execution helper completed (`RESOLVED_WITHOUT_STACK`). |
| `FAILED` | The internal casting/activation attempt failed, including rollback, or the land was not played. This uses the internal result, not the controller's priority-loop return value. |
| `ABANDONED` | The selected action was never attempted before the next selection or the end of game execution. An engine game-finish announcement alone does not establish abandonment. |
| `ERROR` | Execution threw; the exception is rethrown after recording the result. Exception messages and card identities are not included in the execution payload. |
| `UNOBSERVED` | The helper returned success but no supported execution boundary was observed. No success is inferred. |

For `STACKED`, `executedAbilityId` and `stackId` identify the actual stack entry. Activated abilities can have a different engine ability ID from the selection. Explicit aliases across casting transformations and the engine's original-ability relationship connect those objects; card names/descriptions are never join keys. Derived triggers and spell copies do not become additional selected actions. Land success follows the engine's land-play counter, including plays whose zone change was replaced; it does not imply the land remained on the battlefield. Immediate mana activations use the engine's activation history and a successful helper return. Other immediate paths without an observed boundary remain `UNOBSERVED`.

Tracking is limited to the recorded selections, suppressed in simulation copies, and does not change AI policy, controller return values, rules events, or their ordering. `STARTED` precedes the attempt and the terminal record follows its internal return, so intervening engine events retain their original order.

Execution success is not proof of resolution: a successfully cast spell can be countered, and a resolved spell can have little effect. Finalized stack targets are described below; target alternatives, mode/payment decision records, and attribution of downstream effects remain separate work. Pass decisions have no selected actions and require no execution records.

The exporter validates identities, lifecycle order, duplicate terminal records, and completeness in normally completed games that declare execution linkage. Administrative timeouts/exceptions may leave an attempt without a terminal result; exports mark it `INCOMPLETE`, without inventing failure or abandonment. Legacy actions without declared linkage are `UNAVAILABLE`. Abandoned, erroneous, unobserved, incomplete, and post-outcome executions are censored for outcome labels. A definitive failed attempt can retain its eventual game outcome; that label still does not rate the action's quality. All rows remain `trainingReady=false`.

## References on engine events

New run headers declare `actionEventSchemaVersion: 1`. Existing `STACK_ADDED`, `STACK_RESOLVED`, `STACK_COUNTERED`, `STACK_REMOVED`, and `LAND_PLAYED` records carry nullable top-level `decisionId` and `actionId` fields. They identify the recorded selection directly responsible for that stack entry or land play. They are null for human actions, unrecorded AI selections, triggers, effect copies, or events without an observed identity match. Running an AI game alone does not guarantee a non-null reference. These fields add correlation to the existing observations; they do not add legality checks or change engine events.

The collector obtains a stack entry's reference while the selection is executing, then retains it by the unique stack ID for later observations. This accommodates copied activation objects and keeps later events linked after the casting attempt has finished. `STACK_COUNTERED` refers to the **countered action**; its diagnostic `cause` identifies the countering ability separately. Forge emits removal before the counter announcement, and the trace preserves that order. A `STACK_REMOVED` event alone does not say why the entry was removed.

`STACK_CLEARED` can represent several actions. Its scalar references are null, with a `clearedActions` list containing each observed linked entry's `stackId`, `decisionId`, and `actionId`. The active ability-to-stack mapping is then cleared. A resolution announcement after a bulk clear can therefore have null references; the collector does not guess from a card name or a past ability ID.

Decision-only output retains a projection of these existing events only when they link to a recorded selection (or list linked entries in a bulk clear). The projection contains the event envelope, reference IDs, available stack/ability IDs, the resolution's `fizzled` flag, and the optional `finalizedTargets`, `finalizedModes`, `finalizedX`, and `finalizedPayments` snapshots described below. It omits source/card descriptions, rendered diagnostic choice details, and other privileged diagnostics. Full traces retain their existing details. Neither output reorders observations; standalone decision-stream indices remain contiguous, while dual output uses shared full-trace indices.

Exports retain these projections in each selected action's `actionExecutions[].engineEvents`, with their original event indices and `postOutcome` flags. A bulk clear is projected once per listed action. `engineEventCoverage` is `LINKED_EVENTS_V1` for declared coverage and `UNAVAILABLE` for legacy/unlinked actions. Absence of a resolution event does not establish failure or resolution: games can end with actions on the stack, and collection can be interrupted. The exporter does not invent a result, downstream-effect attribution, or a per-action reward. Post-outcome engine observations are retained and censored for outcome labels.

## Finalized targets

New `STACK_ADDED` records include `finalizedTargets`, captured from the live committed stack entry at the existing cast event. Its `schemaVersion` is 1. `abilities` contains the root and its sub-ability chain in engine order. Each group has the engine `abilityId`, a boolean `usesTargeting`, and a `targets` list in the engine's selection order. Groups remain separate when several parts of a spell target the same object. No new decision/action IDs are allocated.

Target references contain only these fields:

| Type | Fields beyond `type` |
| --- | --- |
| `CARD` | `id`, `gameTimestamp` identifying the engine card object at capture time |
| `PLAYER` | `id` |
| `SPELL_ABILITY` | `id` for the targeted engine ability, `stackId` for its observed live stack entry or null when unavailable |

An optional integer `dividedAmount` retains the engine's allocation to a target, such as divided damage. The snapshot exports no card/player names, descriptions, hidden faces, or candidate lists. Card names may be joined from an already-visible observation; the snapshot does not supply missing identities. Card timestamps distinguish zone-change incarnations that reuse the same card ID. Existing observations do not yet contain these timestamps, so they are not a complete cross-record object-identity mapping.

An observed ability without targeting has `usesTargeting=false` and an empty target list. An ability that permits choosing zero targets retains `usesTargeting=true` with an empty list when none were chosen. A null snapshot means the live entry was unavailable; an absent field is valid legacy data. Neither means an observed empty choice. Snapshots are copied into JSON values immediately, so later retargeting, resolution, or removal cannot mutate them.

Full and decision-only output carry the same snapshot on linked additions. The exporter validates its shape, root ability identity, identifier types, allocations, and absence of extra diagnostic fields, and retains it in the existing `engineEvents` projection. Reports distinguish observed snapshots from unavailable/legacy ones and count target references by type, including sub-abilities; these counts are not counts of unique targets or decisions.

This closes finalized-target capture for observed stack additions, not the entire action-details gap. It does not enumerate alternatives, explain target selection, record later retargeting, or cover untargeted choices made during resolution. Targets can come from delegated choices or random effects as well as the acting AI. These committed action parameters are action/outcome data, not additional pre-decision observation features. Finalized modes, announced X, and available payment facts are described below.

Boundary review for HARD-001: `SimulationTargetSnapshot` depends only on existing engine target/stack APIs and returns copied JSON values. The collector calls it at its existing cast-event boundary; it adds no AI callback, module dependency, subscriber, retained engine reference, or correlation map. Snapshot retention ends with the existing write; the Python exporter owns the resulting dataset lifetime. Existing collector-to-`AiController` correlation lookups and their timing assumptions remain unchanged. Added work is proportional to the committed ability chain and its target references per observed addition; the completed [HARD-001 assessment](Simulation-Trace-Coupling-Assessment.md) covers broader performance, correlation and lifetimes. This boundary review does not establish that the overall architecture is free of detrimental coupling.

## Finalized modes

`STACK_ADDED.finalizedModes` is an optional version-1 snapshot with `schemaVersion`, boolean `modal`, and an ordered `modes` list. It describes root `Charm` abilities, the engine's standard modal-spell representation. Each mode contains its executed `abilityId` (also found in the target snapshot's ability chain) and a zero-based `optionIndex` in the root's complete `Choices` list. Repeated selections remain repeated entries. Nonmodal actions have `modal=false` and an empty list; a modal zero-choice action has `modal=true` and an empty list. Null or absent data is unavailable/legacy, not an observed absence of modes.

Capture reads the committed sub-ability chain, not the AI's cached `chosenList`: random choices, entwine, and delegated choices can bypass that cache. The read-only adapter matches each copied option's complete chain against original script-parameter maps, consuming nested effects as part of their mode. It does not join by rendered descriptions or assume every sub-effect is a separate mode. Identical option definitions yield a null `optionIndex`; ambiguous chain boundaries or unrecognized definitions yield a null snapshot rather than a guessed mapping. No script parameters or descriptions are exported.

Both outputs and the exporter retain the same mode snapshot on linked additions. Reports count observed/unavailable snapshots and chosen-mode counts for modal actions. These are committed parameters, not mode alternatives, decision reasons, or choices made later during resolution. This adds an adapter dependency on the engine's existing Charm chain construction, with no engine changes, callbacks, persistent maps, or new allocated IDs. The completed [HARD-001 assessment](Simulation-Trace-Coupling-Assessment.md) records targeted implementation follow-ups. Announced X and available payment facts are described below.

## Announced X

`STACK_ADDED.finalizedX` contains `schemaVersion: 1` and nullable `announcedValue`, copied from the committed root ability's announced mana-cost X. Zero is retained as zero. A null value means the engine has no announcement in that field; it is not inferred as zero, and does not describe X calculated by an effect or a later number choice. A null/absent snapshot is unavailable/legacy data. Announced X is separate from mana spent: Walking Ballista with X=2 costs four mana because its cost is XX. Both output streams and exported engine events retain the snapshot, and coverage reports show snapshot availability and announced values. No new callbacks or engine rules checks are introduced.

## Recorded payment facts

`STACK_ADDED.finalizedPayments` is a version-1 snapshot with `coverage: ENGINE_PAYMENT_FACTS_V1`. It is deliberately partial: it captures the committed root ability's available accounting fields, not every cost decision or payment alternative. Null/absent data is unavailable/legacy. Effect copies receive null so copied historical payment lists are not presented as newly paid costs.

The fields are:

- `mana`: one entry per recorded spent mana unit, in engine order, containing `color`, the mana record's nullable `playerId`, nullable source `{id, gameTimestamp}`, and nullable `snow` flag. This is not a complete record of restrictions, producer abilities, or alternative mana-payment plans.
- `lastLifePayment`: the engine's last recorded life payment. `Player.payLife` overwrites this field per payment. It is not a total. `phyrexianLifePaid` is the engine's separate accumulated phyrexian-life accounting field; do not add them together. A Dismember cast can spend four life while these fields read 2 and 4 respectively. Replacements and multiple non-phyrexian life payments are not reconstructed.
- `optionalCosts`: selected `OptionalCost` enum names; nullable `alternativeCost`: the selected alternative-cost enum name; `keywordAmounts`: selected keyword names with engine-aggregated counts, including multikicker/replicate amounts; `withoutManaCost`: the engine's explicit mana-cost waiver flag, not a claim that no mana or other costs were paid.
- `cardPayments`: the engine's known payment-list categories, their `intrinsic` flag, and card `{id, gameTimestamp}` references. LKI and current-card lists remain separate (`Sacrificed` versus `SacrificedCards`, for example); they can refer to the same payment and must not be summed as unique cards. Unknown category labels are omitted and counted in `unrecognizedCardPaymentGroups` rather than exported as arbitrary text.

No card names, script descriptions, or raw cost strings are emitted. Both stream modes and the exporter preserve the same snapshot, and reports count availability, optional/alternative selections, card-payment groups, and unrecognized groups. Empty recorded facts do not prove a zero cost. Counter-removal type/amount choices, complete life-payment totals, non-card payments such as energy, and per-keyword-instance choices require further instrumentation and remain gaps. Payment-choice reasons and available payment alternatives remain outside this dataset. The adapter introduces no AI callback, rules check, or retained engine reference; HARD-001 is assessed, with implementation follow-ups tracked separately.

## Hardening backlog

### HARD-001: assess decision-tracing coupling

Status: **Complete — assessed 2026-11-18; retain the architecture and V1 wire format with bounded follow-ups.** Added 2026-11-16. See [the completed assessment](Simulation-Trace-Coupling-Assessment.md), its dependency/lifetime map, reproducible probes, measured evidence and alternative analysis. The review demonstrated copy-lineage linkage loss, useful-lifetime cleanup gaps and exporter limitations. Repeated wire IDs account for a comparatively small share of sampled stream bytes and do not justify normalization by themselves. No production fixes were bundled with this assessment.

Implementation status is recorded under [HARD-002 through HARD-007](Simulation-Trace-Coupling-Assessment.md#implementation-follow-up-2026-11-18) and [the remaining hardening design](Simulation-Trace-Hardening-Design.md). Emission-time capture now supports same-thread reentrancy, current engine removals have explicit lifetime classification, and the CLI exporter uses a private disk spool. The V1 wire contract is retained. An asynchronous writer and concurrent rules mutation of a Game remain separate capabilities. Completing HARD-001 itself did not implement these follow-ups.

The assessment covered dependencies among `AiDecisionRecorder`, `AiActionTracker`, `AiController`, `SimulationTraceCollector`, and the exporter against the following requirements:

- Map dependency direction and correlation ownership, including the collector's live lookup through `AiController`. Identify reliance on execution timing, subscriber ordering, locking, and engine object aliases.
- Separate wire-format references from retained engine objects. Review mapping/reference lifetimes across completed actions, unclassified removals, bulk clears, cancellation, and simulation copies; identify any unnecessary retention or cleanup gaps.
- Inventory repeated identifiers and identity fields. Establish which are necessary for joins, independent diagnostics, and consistency validation, and which can be derived. Assess schema-version and consumer migration costs before proposing normalization.
- Measure representative trace volume, serialization/allocation overhead, retained memory, and simulation throughput with recording disabled, decision-only output, and full tracing. Assess the maintenance impact of changing an engine identity or AI execution path. Distinguish demonstrated costs from hypothetical risks.
- Compare the current design with focused alternatives, such as a single correlation owner or immutable observational metadata that avoids collector queries into AI internals. Include the complexity and diagnostic costs of each alternative.

Completion requires a written dependency/lifetime map, reproducible measurements, concrete maintenance risks, and a recommendation to retain the design or make a bounded change. Retaining the current architecture is a valid outcome when evidence supports it. Any proposed change must preserve nullable coverage, copied-ability linkage, counter/removal and pregame shuffle ordering, bulk-clear handling, timeout/failure visibility, and full/filtered export consistency, while keeping rules behavior independent of the learning schema. Track any implementation separately after this assessment.

### Combat diagnostic container 2

F3-E2-T3 adds source-free V2 attack/block declaration starts and native returns
under `combatChoiceSchemaVersion:1` and accounting 2. Unlike V1 spell-associated
choices, these carry a native subject/origin and bounded diagnostic projections,
without fabricated source/ability/action IDs, `options` or `inputContext`. A
COMPLETED void callback records its returned assignment; native ERROR preserves
the original exception and supplies no result. Native return alone is not engine
commitment, actual damage, teacher quality or a learning reward.

The strict reader also supports the designed evidence/order/damage sums; engine continuation and native stage/expiry/search hooks are now implemented.
Primitive worker evidence is implemented with prepaid bounded slots and
explicit cancellation/expiry/unknown states. Actual ordering/damage callers
remain the next F3-E2 implementation item. Missing close remains censored.
Both full and filtered output use detached choice values and original relative
engine event ordering, including shuffles before GAME_STARTED. See the
[wire/implementation contract](learning/Combat-Wire-Implementation-Contract.md).
