# Potential upstream pull requests

Review log for changes to consider submitting to [Card-Forge/forge](https://github.com/Card-Forge/forge). Entries are proposals, not published PRs. Recheck upstream master and open PRs before writing them up; shared-file overlap does not necessarily supersede a fix.

PR-001/002/006 historical review and upstream validation: **2026-11-14**, upstream master `eace840dc308de4e385132f9c07fc5bfad3fbfd2` (2.0.17-SNAPSHOT).

| ID | Proposed change | Status | Suggested submission |
| --- | --- | --- | --- |
| PR-001 | Preserve temporary flashback grants and supported pump expiry callbacks in AI game copies | Confirmed upstream bug; fix and regressions validated | Combine with PR-002 in one focused AI simulation bug-fix PR |
| PR-002 | Match the selected flashback ability by its complete cost as well as description | Confirmed upstream bug; fix and regression validated | Combine with PR-001; independent cause in the same simulation path |
| PR-003 | Structured AI decision observations and optional simulation output | Enhancement to discuss; overlaps an existing upstream proposal | Review upstream interest and PR #12180 before proposing a separate feature PR |
| PR-004 | Widen engine identifiers and dependent lookups to 64 bits | Implemented locally; classification and upstream review pending | Capacity/hardening enhancement candidate; review public API and multiplayer compatibility costs before proposing |
| PR-005 | Preserve full IDs in multiplayer delta keys | Implemented with PR-004; classification and upstream review pending | Review the packed-key range limitation independently; determine whether it warrants a separate bug-fix PR |
| PR-006 | Prevent startup stage writes from reviving a completed game | Reproduced locally; same unguarded source on fetched master; no superseding fix identified in scoped open-PR review | Separate engine lifecycle fix; adapt portable regression and rerun current upstream/CI before submission |
| PR-007 | Respect unlimited hand size and avoid overflow in OptionalDraw number heuristic | Fixed locally; native regressions fail before/pass after; same defective branch on pinned master; no superseding fix identified in scoped PR review | Focused AI policy bug-fix candidate; rerun portable upstream tests/current PR check before submission |
| PR-008 | Preserve selected attacker mapping on an immediate Monte Carlo winning return | Fixed locally; 3 native regressions fail before/pass after, 32 selected Java cases pass; same omitted field on pinned upstream blob | Focused native result-transport fix; refresh upstream review/portable tests before submission; no PR published |
| PR-009 | Bound RepeatDraw repetition counts and respect active hand/library limits | Fixed locally; 18 native cases and 108-case gate pass; same branch on pinned upstream | Native AI numeric-policy candidate; refresh source/PR review and portability before submission |
| PR-010 | Respect unlimited hands and retain nonnegative affordable X in DrawAi | Fixed locally; 40 new native cases and 148-case gate pass; relevant upstream overlaps reviewed | Native DrawAi guard/arithmetic candidate; retain baseline identity and review portable regressions |
| PR-011 | Contain native evaluation workers that survive timeout cancellation | Native late mutation reproduced with recording disabled; current upstream retains boundary; repair/design choice pending | Known engine lifecycle concern; review existing upstream work, choose containment and qualify portable implementation before any submission |
| PR-012 | Estimate Double for each prospective creature target | Native AI missed lethal in two controlled positions. Resolution already doubled correctly. | Keep the AI fix separate from benchmark changes and recheck upstream before proposing. |
| PR-013 | Clarify the turn printed at the end of multiplayer games | Reproduced locally in four-player Commander. Upstream review pending. | Decide on a display convention and preserve the native global turn in trace records. |
| PR-014 | Reserve convoking creatures during AI mana planning | Reproduced with Jaspera Sentinel and fixed locally. | Recheck mana planner and convoke changes upstream before proposing. |
| PR-015 | Avoid expanding native AI play permissions twice | Reproduced without tracing and fixed locally. | Recheck upstream and distinct cast costs before proposing. |
| PR-016 | Forecast attack triggers that double a creature's stats | Reproduced without tracing and corrected locally. | Include the solo attack regression and refresh upstream review before proposing. |
| PR-017 | Count Surge of Brilliance itself when casting outside the player's hand | Reproduced in native evaluation and corrected locally. | Recheck upstream DrawAi and retain the library safety case. |
| PR-018 | Recover a stolen spell by host during player elimination | Fixed locally and verified on a copied stack. | Recheck Game and MagicStack before proposing. |
| PR-019 | Evaluate available mana for the intended activator | Reproduced stale and overwritten activators. | Adapt to upstream mana replacement changes before proposing. |
| PR-020 | Reserve the intended unblockable attacker during AI mana payment | Reproduced a self-defeating Rogue's Passage activation. | Port native payment tests to current master and recheck the mana planner. |
| PR-022 | Preserve face-down exile visibility when copying games | Reproduced and fixed locally during ST37. | Check current upstream copier and foretell changes before proposing. |
| PR-024 | Refresh stale defender ratings across simulated resolution | Native AI target selection and stale attack reproduced locally. | Review upstream status and cache scope before proposing. |
| PR-025 | Reuse a land entry answer within one AI land choice | Disposable prototype reduced repeat computations on fixed hands. | Performance candidate pending broader fidelity, timing and upstream review. |
| PR-026 | Preserve different flashback payments during Monte Carlo candidate selection | Reproduced and corrected locally on Think Twice. | Recheck upstream picker changes and PR-002 separately. |
| PR-027 | Prevent equivalent activations from consuming multiple shortlist slots | Reproduced and corrected locally before the picker width limit. | Review diversification and filtering order upstream. |
| PR-028 | Compare legal alternate targets of a lone approved play | Native controller skipped a two-target search. Corrected locally. | Review the MAIN shortcut separately from PR-027. |

## PR-001: temporary grants and expiry in copied games

Snapcaster Mage can grant a graveyard spell flashback, but the normal `GameCopier` path rebuilds non-battlefield cards from their printed definitions. The temporary grant disappears in the simulation. Temporary battlefield pumps can also outlive their intended duration when their expiry callback is absent from the copy.

The branch maps supported `PumpEffect` cleanup commands into the copied game's phase queues, including player-specific queues. It restores the associated graveyard keyword grant with its expiry, leaves the original game independent, and avoids regranting permission to an object that changed zones.

Scope: `GameCommand`, `Phase`, `PumpEffect`, `GameCopier`, and `GameSimulationFlashbackTest`. This is an engine/AI simulation bug, not a Snapcaster card-script or learning-data bug. Other unsupported duration callbacks remain outside this fix; it does not claim complete copying of every temporary effect.

## PR-002: printed and granted flashback costs

A printed flashback ability and a temporary granted version can share a description but have different costs. `GameSimulator` previously matched by description alone and could choose the unaffordable printed cost instead of the selected granted cost.

The fix restricts flashback matching to flashback candidates, copies cast choices, and compares complete costs using `Cost.toSimpleString()`. It declines the simulation rather than substituting another cost when no matching version exists. Scope: `GameSimulator` and the shared regression class.

## Reproduction and validation for PR-001/002

An isolated checkout of the upstream revision above contained only five production fix files and `forge-gui-desktop/src/test/java/forge/ai/simulation/GameSimulationFlashbackTest.java`. No decision-recording, CLI, exporter, or telemetry changes were included. The fix applied without conflicts.

| Validation | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| Unpatched upstream plus regressions | 6 | 5 | 0 | 0 |
| Patched upstream, focused regressions | 6 | 0 | 0 | 0 |
| Patched upstream, full desktop suite | 2,524 | 0 | 0 | 7 |

The full `forge-gui-desktop -am` reactor completed successfully, including dependency modules. Baseline failures were assertion failures, not build/setup failures.

| Regression method in `GameSimulationFlashbackTest` | Unpatched | Patched |
| --- | --- | --- |
| `snapcasterGrantedFlashbackCanBePlayedInCopyWithoutMutatingOriginal` | Fail | Pass |
| `copiedGrantExpiresWithoutExpiringSourceOrPrintedFlashback` | Fail | Pass |
| `grantedFlashbackKeepsItsOwnCostBesidePrintedFlashback` | Fail | Pass |
| `mappedPumpExpirationPreservesOriginalCreatureStats` | Fail | Pass |
| `playerSpecificExpirationUsesTheCopiedPlayer` | Fail | Pass |
| `zoneChangeDoesNotRegrantExpiredPermissionInCopy` | Pass (control) | Pass |

From the repository root, using the project's supported Java/Maven setup and a display or Xvfb where needed:

```sh
mvn -pl forge-gui-desktop -am -Dtest=GameSimulationFlashbackTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl forge-gui-desktop -am test
```

The upstream review examined 247 open PR metadata entries and relevant diffs. No superseding fix was found at the reviewed revision. Related PRs to recheck:

- [#11746](https://github.com/Card-Forge/forge/pull/11746): ReplaySpell response approval in PumpAi; different behavior.
- [#11019](https://github.com/Card-Forge/forge/pull/11019): empty explicit flashback-cost syntax; different path.
- [#12834](https://github.com/Card-Forge/forge/pull/12834): stack-description wording, including PumpEffect; shared-file overlap.
- [#3556](https://github.com/Card-Forge/forge/pull/3556): switched power/toughness cleanup; overlaps PumpEffect/GameCopier and may need reconciliation.
- [#11493](https://github.com/Card-Forge/forge/pull/11493): hybrid safety evaluation of costs and delayed triggers; does not replace these fixes.
- [#12246](https://github.com/Card-Forge/forge/pull/12246) and [#12147](https://github.com/Card-Forge/forge/pull/12147): undo/memento work, rather than the normal GameCopier path.
- [#12264](https://github.com/Card-Forge/forge/pull/12264): shared-zone ownership copying.
- [#11154](https://github.com/Card-Forge/forge/pull/11154) and [#10585](https://github.com/Card-Forge/forge/pull/10585): cast/land history copying.

Before submission, rerun the focused regressions on then-current upstream and review any changes to the overlapping files. Keep the bug-fix PR limited to the five production files and shared regression test.

## PR-003: structured AI decisions

The branch records immutable, partial player-view observations, observed candidate assessments, selected actions, interruption status, land shortlists, rejection details, and Monte Carlo summaries. See [the schema](Simulation-Decision-Records.md) and [collection/export guide](../../tools/decision-records/README.md).

Execution-linkage follow-up: selected actions now receive stable correlation IDs, and separate observational records describe execution attempts and results, including copied activated-ability IDs. Existing stack lifecycle and land-play observations carry nullable decision/action references; filtered output and exports retain limited linked-event projections. This belongs with the structured-data enhancement rather than PR-001/002. Downstream effect attribution remains future work; execution success and observed resolution are not strategic-quality labels.

Hardening assessment: [HARD-001](Simulation-Trace-Coupling-Assessment.md) completed 2026-11-18. Retain the architecture and V1 wire references; separately track HARD-002–007 for reproduced copy-lineage attribution loss, authoritative cleanup, exception/export agreement, exporter scaling, dispatch assumptions and identity validation. Measurements do not justify a broad wire/schema rewrite. The real Necrotic Ooze activation successfully reaches the engine stack in the reproduction; the demonstrated defect is its missing trace linkage. These findings concern this branch's recording/export functionality and do not establish another upstream engine/card defect.

Implementation follow-up (2026-11-18): copy attribution now uses the immediate execution-copy predecessor while preserving the rules meaning of `getOriginalAbility()`. Terminal cleanup, sink-close failure handling, exceptional-run export, order-independent identity validation, and the first exporter scaling improvements are implemented with regressions. These remain part of PR-003. The added immediate-predecessor accessor supports observational correlation; it is not evidence of an upstream rules bug. Reentrant/async capture and within-game retention bounds remain design work; the exporter still retains loaded input graphs and rows. See [current status and evidence](Simulation-Trace-Coupling-Assessment.md#implementation-follow-up-2026-11-18).

Remaining-design implementation (2026-11-19): synchronous emission-time capture now covers same-thread reentrancy, classified stack removals release history during play, and the exporter uses a private disk-backed spool. The game owns observation retirement, including trackers from replaced controllers. These changes remain within PR-003's recording/export enhancement and do not establish an upstream rules/card defect. The generic observer API and internal removal-event fields need upstream API/network review if submitted; the V1 JSON contract is unchanged. See [implementation and validation](Simulation-Trace-Coupling-Assessment.md#remaining-design-implementation-2026-11-19). Asynchronous output and concurrent rules mutation are separate scope.

Finalized-target follow-up: stack additions now expose an identity-only snapshot of ordered root/sub-ability targets and divided allocations in both diagnostic and filtered output. Capture uses existing engine APIs at the collector's existing cast-event boundary, without another AI callback or correlation map. The bounded dependency/lifetime review is recorded in [the target schema](Simulation-Decision-Records.md#finalized-targets); HARD-001's broader assessment is now complete, with follow-up work recorded separately. Committed root modes now record the executed mode chain (including repeats and entwine) separately from the AI evaluation cache. Announced mana-cost X is also retained without inferring it from mana spent. Recorded payment facts now include mana/card provenance and optional/alternative/repeated costs with explicit accounting limits. Target alternatives, later retargeting, complete non-card cost decisions, and life-payment aggregation remain separate scope within this enhancement.

Upstream [#12180](https://github.com/Card-Forge/forge/pull/12180) proposes opt-in text decision logging and handler ratings. It overlaps the logging goal, but does not replace structured observations, standalone decision streams, datasets, or coverage reports. Coordinate scope before proposing this enhancement. The local Python exporter and report workflow can remain branch-specific unless upstream wants them.

Subordinate-choice follow-up (2026-11-19): the first increment observes existing removal/damage target-planning pools inside parent decisions, with exact candidate links, bounded identity snapshots and explicit capture/coverage limits. The post-commit review fixed cancellation blocking and unbounded pool capture; regressions and eight real games validate the branch's instrumentation. Opponent preferences are distinguished from target recommendations. Execution/delegated targeting, other handlers, modes, X and payment choices remain work; this does not complete the milestone or establish an upstream rules/card defect. Keep it within PR-003's enhancement classification. See [review, measurements and remaining gaps](Simulation-Decision-Records.md#target-choice-commit-review-2026-11-19).

Committed-target follow-up (2026-11-20): explicit addition tokens and an opaque engine target-plan state marker now support recommendation-to-commit attribution at instrumented removal/damage sites. Reset/reselect and shared plans from a different selected candidate do not invent links; unknown slots remain explicit. The marker carries no wire IDs or AI references, and the recorder/tracker own bounded choice registries. This remains PR-003 instrumentation, not a new upstream rules defect. Review the optional `TargetChoices` marker API and iterator wrapping if upstream submission is proposed; delegated/retargeted choices and broader handler coverage remain separate work. See [the contract and remaining scope](Simulation-Decision-Records.md#committed-target-choice-provenance).

This is a feature proposal, not a prerequisite for PR-001/002. Observations and candidate coverage remain partial; records are not yet training-ready. Do not present handler rejections or deck performance as proof of engine/card bugs.

## PR-004/005: classification and compatibility review

Classification note (2026-11-15): this branch primarily serves personal simulation work. Treat the 64-bit migration as proactive capacity and robustness work, not an established ordinary-game defect. Decide the upstream classification (enhancement, hardening, refactor, or a narrower bug fix) when reviewing requirements, evidence, and scope. Boundary tests establish behavior at large IDs; they do not establish that ordinary upstream games currently encounter these limits.

The shared identifier API and multiplayer serialization changed, including login serialization versioning. Multiplayer peers require matching updated builds. This is acceptable for the current personal branch, but the compatibility impact, migration approach, and upstream acceptance need explicit review before submission.

Keep PR-005's signed 28-bit packed-key limitation distinct from the broader PR-004 migration. It may justify a defect classification independently, subject to checking upstream's supported ID range and reproducing the issue on then-current upstream. Do not label the entire migration a bug fix merely because it includes that change. Both candidates remain deferred; no upstream classification or submission has been decided.

## Branch validation and follow-up

Identifier follow-up (2026-11-15): [the identifier-width design](Simulation-Identifier-Widths.md) describes atomic process-wide allocation, full-ID equality, typed composite lookup keys, long trace indices, and the required multiplayer serialization version change. These candidates have not been checked against current upstream PRs and are not automatically ready for submission. Boundary regressions cover IDs above the old int limit, hash collisions, parallel allocation, network round trips, and trace ordering.

Earlier decision-coverage validation passed the desktop reactor: 2,339 tests, zero failures/errors, six skipped. Four Commander coverage games completed normally, yielding 200 validated decisions and 50 selected land plays; no selected action lacked an assessment. Both Monte Carlo games reported zero rollout failures or unsimulatable-card entries. These are coverage checks, not comparative deck-strength evidence. That validation also passed all 14 Python exporter tests.

Attachment-detach trace translation, bulk stack-clear handling, subscriber failure reporting, timeout status, and filtered-stream ordering are fixes to this branch's tracing functionality. Keep them out of the engine flashback PR unless an independent upstream reproduction is established.

Unsupported effect-duration copying is a known coverage limit to investigate with a concrete reproduction before proposing another engine fix. No upstream PR has been opened from this log.


### Subordinate payment observation boundary (2026-11-20)

The learning branch adds `CostDecisionMakerBase.decide(CostPart)` with a default visitor call, used by both `CostPayment` paths. `AiCostDecision` overrides it for observational events; human decision makers retain the default. This is an extension point for telemetry, **not an engine defect**. Any upstream proposal should be classified as infrastructure/observability and review the added engine API independently of learning event schemas. No PR is opened by this entry. Payment proposals, actual routine results and finalized payment facts remain distinct, and no selection/payment policy is changed.


### Monte Carlo target-operation provenance (2026-11-20)

Final main-phase search revalidation/restoration/replacement now records its own operation and exact committed target origins. The Reality Chip example exposed missing provenance after a plan rebuild, not an established Forge engine or card-script defect. Keep this work with PR-003's observational feature discussion. The increment changes only AI recording/controllers, exporter validation/reporting and tests; it adds no rules-level API or learning IDs. Target-provenance wire version 2 is explicit for the new operation references, while old records retain version 1. No upstream PR is opened by this entry.

### Inline choice-context follow-up

Representative inline player-view contexts, scoped delivered facts, and exporter validation belong with PR-003 as an observability enhancement. They do not establish a Forge rules or card defect. This increment adds no engine API or learning identifiers to forge-game. Review the optional wire capability and its privacy/coverage limits if proposing it upstream; no PR is opened by this entry. See [the implemented profile and remaining gaps](Simulation-Input-Context.md).

### Prefix admission metadata (2026-11-27)

The [V29 prefix increment](Simulation-Prefix-Admission-Assessment.md) adds observation-only gate receipts, bounded player/Game counters and original/receiving-controller ownership checks. It keeps native callbacks, the policy projection and the fixed allowance. Replacement/prompt and foreign-player allocation gaps are branch-specific observation hardening under PR-003, not new Forge card/rules defects. Optional sampling remains behind production cost measurement. Review wire compatibility and privacy/coverage limits before any upstream proposal; no PR was opened.

### Spell-ability observation increment (2026-11-25)

V13 adds controller spell-ability operation/selector records, own entry clocks and received outer counts, validated by the full reactor, legacy exports and normal constructed/Commander games. It preserves the original AI do-while, including one pick for a nonpositive direct request. No shipped zero-count caller or upstream rules defect is established; do not classify that test edge as an engine bug without a separate caller/requirements audit and upstream review. Typed single parameters and spell-choice history remain local recording work under PR-003's enhancement scope. See the [contract and review](Simulation-Spell-Ability-Choice-Contract.md).

### Monte Carlo scavenge scenario reliability (2026-11-25)

The V15 coverage reactor runs 2,887 desktop tests with one failure: `FlatMonteCarloActivatedScenarioTest.scavengeOntoACreature` chooses null instead of Slitherhead. A controlled twelve-seed harness reproduces this with both initial V15 and a four-class pre-V15 AI overlay (`3c8dac5aa44`), with tracing disabled in every sample. Each fresh JVM fails its first sample (seed 1), then passes seeds 2–12. This establishes pre-existing scenario instability and suggests cold/deadline sensitivity; the exact cause, broader frequency and current upstream status are unverified.

Keep this as validation triage, not a confirmed engine/card defect or a ready PR. Investigate search/test reliability and check current upstream before proposing a fix. Do not weaken the assertion or increase production budgets to hide the failure. Final trace regressions pass independently. [Evidence and limits](assessments/COV-006-spell-progress/scavenge-triage/summary.json).

### Disabled nested entity-operation masking (2026-11-25)

A nested entity operation entered while tracing is disabled could borrow an older pending history claim if its callback reenabled tracing. The regression fails before the fix and passes after routing the disabled path through the existing null-owner masking scope. This is a defect in this branch's PR-003 observation feature, not an established upstream engine/card issue. No new engine API, schema or feature permission is added. [Reproduction and review](Simulation-Entity-Off-Masking-Hardening.md).

### Neutral floating-mana request bridge (2026-11-26)

COV-007A adds a callback-local engine request carrying the paid ability, current shard, test flag and converge mask through the existing floating-mana tie-break. Default and AI bridges preserve old virtual controller dispatch, weighting/deduplication, selected-object identity, spending and refunds. Old direct APIs remain supported with unknown request context. The engine record contains no tracing types, IDs or AI dependency.

Track this with PR-003 as an enhancement candidate; consider whether the neutral API should be proposed independently if upstream has a use for richer custom controllers. Losing a test flag from our trace attribution is a branch observation gap, not evidence of an upstream rules/card defect. A standalone proposal would need then-current upstream/PR review and portable controller-dispatch/refund tests separated from branch-specific trace fixtures. No upstream PR is opened here. [Contract, actual engine validation and limits](Simulation-Mana-Pool-Request-Contract.md).

## PR-006: startup can overwrite a terminal game stage

COV-008B native timeout testing exposed two outcomes from one game: initialization overwrote GameOver with Mulligan/Play after a forced draw. No admission State had been created, so the experimental policy had not run. GameAction now checks terminal state and writes each startup stage under Game's existing monitor. Public setAge and snapshot/restart semantics remain unchanged. Both native regression paths fail before the fix and pass after it; the focused suite passes 37 cases.

On 2026-11-27, fetched master GameAction/Game sources still contain the unguarded assignments and setter. Review covered all 242 open PR titles/bodies and changed filenames for the seven nearest candidates (#12253, #13098, #12246, #12790, #11627, #11314, #12180); no superseding fix was identified in that scoped review. This is not an exhaustive unrelated-patch audit or upstream runtime validation. Adapt the regression's branch draw helper and rerun then-current upstream CI before a PR. No upstream PR opened. [Reproduction, retained invalid trace and review](Simulation-Startup-Termination-Hardening.md).

Trace follow-up: optional V29 hash-four admission remains part of PR-003's
observation enhancement, with prefix retained as default. Its setup/accounting-cap
fixes and the writer-close fix for a repeated IOException belong to this branch's
tracing implementation. They are not established upstream engine/card defects.
See [optional admission](Simulation-Optional-Hash-Admission.md) and the
[writer-error prerequisite](Simulation-String-Encoder-Optimization-Contract.md#delivered-writer-error-prerequisite).

Performance follow-up: the byte-compatible bulk string encoder and private
validated-container reuse are PR-003 enhancement candidates. They preserve
trace fields and engine ordering and do not establish an upstream rules/card
defect. The reuse contract explicitly excludes legacy arbitrary Number paths
from trust; tightening that older numeric acceptance needs a separate
compatibility decision. Review upstream interest and then-current API/consumer
contracts before proposing these branch features. No upstream PR is opened.
See [encoder evidence](Simulation-String-Encoder-Assessment.md) and
[trusted reuse evidence](Simulation-Trusted-Freeze-Assessment.md).

Input-text follow-up: valid supplementary Unicode could be split at the V29 text
prefix, causing malformed UTF-8 and trace finalization failure. This is a
PR-003 branch-observation defect, not an upstream card/rules defect. The separate
fix preserves the text bound/omission and has actual capture and full/filtered
stream regressions. [Reproduction and checks](Simulation-Input-Text-Unicode-Hardening.md).

Numeric follow-up: the separate [compatibility contract](Simulation-Numeric-Compatibility-Contract.md)
and [implementation review](Simulation-Numeric-Compatibility-Assessment.md) now
resolve the earlier arbitrary-Number detachment limit. Custom/mutable numeric
sources are snapshotted as valid JSON spellings before publication, with an
explicit Java concrete-type/identity change; nonfinite/invalid numeric values
fail visibly. This is PR-003 branch observation hardening and API compatibility
work, not an upstream engine/card defect. Native output/order/RNG checks retain
the ordinary producer wire contract. No upstream PR is opened.

## PR-007: OptionalDraw hand-limit heuristic

Reviewed 2026-12-01 under F4-E1-T2. AiController.chooseNumber's OptionalDraw
branch used a stale finite maximum when hand size was unlimited and computed
finite headroom in int arithmetic. The branch now ignores inactive maxima for
unlimited players and uses long arithmetic through the final minimum/library/
request clamps before narrowing. Ordinary finite behavior and Laboratory Maniac
handling remain unchanged.

Eleven actual native-selector regressions fail four cases before the fix; 471
selected Java cases pass afterward. This is a general native AI policy fix,
separate from the learning/recording additions. The original source is still on
upstream master `517475bb4b374a3c3419cf644ddb03d28078ded3`, AiController blob
`19b43862ce29447e0be7c0ea166ba61b5632de36`. Scoped text searches and patches
#12677, #12713, #11493 and #11448 did not supersede this branch. This is not an
exhaustive open-branch search or upstream runtime validation.

[Validation/source/PR receipts](assessments/F4-E1-T2/validation.json) and
[F4-E1-T2](learning/Feature-4-Learning-Benchmarks.md#f4-e1-t2-audit-the-optionaldraw-heuristics-hand-limit-behavior)
record the scoped repair. Adjacent RepeatDraw/DrawAi policy concerns remain
[F4-E1-T3](learning/Feature-4-Learning-Benchmarks.md#f4-e1-t3-audit-adjacent-repeat-count-and-draw-policy-hand-limit-handling),
with their actual callers/units and upstream overlap to audit separately. No PR
has been created; recheck upstream and adapt/run a portable regression before
submission. Corrected/original baseline revisions must remain distinct in future
experiments; this patch is not evidence of learned-policy improvement.

## PR-008: winning Monte Carlo attack mapping

The early `wins` return in FlatMonteCarloPicker.chooseImpl constructs a Result
without `candidate.attackers`; the ordinary result return assigns it. A real
recording-disabled lethal-bear fixture returns `wins`, decided=true, attack=null
and applies zero attackers. AiController requires a nonnull map to refine the
attack. This belongs to [F4-E1-T7](learning/Feature-4-Learning-Benchmarks.md#f4-e1-t7-preserve-a-winning-monte-carlo-attack-result).

2026-12-02 scoped supersession review: current master blob
`4e6dd9b9dbb48f037eb069c946c4ed45ce8b7257` still omits the mapping in its newer
confirmed-win branch. Recent FlatMC PR metadata, including merged #13087,
#12932, #12850 and #12809, and open FlatMC search were checked. The only
matching open PR was #12906 (web MVP), with no matching native correction
identified. This is a scoped source/metadata check; upstream runtime and every
open branch were not tested. Recheck before any submission. No external PR or
issue is created by this log. Local reproduction and exact source/PR receipt
are retained in `/workspace/work/attack-search-wins-gap`.

PR-008 local correction is complete: three native regressions fail before/pass
after, with 32 selected Java cases passing. See
[validation](assessments/F4-E1-T7/validation.json). Winning spells retain their
existing choice/target and null attack map; winning attacks now retain the exact
native mapping. No change to win-confirmation policy, RNG or sampling.

## PR-009: RepeatDraw count bounds, hand limits and arithmetic

Local native AI-policy correction under F4-E1-T3-ST1:
[review](learning/Repeat-Draw-Policy-Review.md),
[validation](assessments/F4-E1-T3/repeat-validation.json). Trade Secrets asks its
target for additional two-card repetitions. The original count can escape the
received min/max, overflow, use an inactive unlimited-hand maximum and request
more mandatory cards than remain. The correction widens arithmetic, respects
repeat units/request/library bounds and ignores inactive hand limits, retaining
exactly the existing RNG draw and normal safe finite choices.

Eighteen actual native cases show thirteen failures before repair and all pass
after; the 108-case adjacent regression gate passes. Pinned upstream master
`7940c81b91f53c965dad5bc7a26bdf43a6ffa72e` retains the same branch. Scoped search
and PR #12677 patch review identify no superseding correction; this is not an
exhaustive open-branch or upstream-runtime claim. Strategic quality, card-format
applicability and broader draw/replacement behavior remain qualified. Recheck
before submission. No external PR or issue was created.

## PR-010: DrawAi hand limits and nonincreasing X safety

Native AI guard/arithmetic correction under F4-E1-T3-ST2:
[review](learning/Draw-Ai-Hand-Limit-Review.md),
[validation](assessments/F4-E1-T3/draw-validation.json). Ignore inactive hand
maxima for unlimited hands; widen/clamp finite X allowances; never let later
library safety increase selected X or write a negative amount. Real fixed/curse/
targeted/X/cached/mandatory/library/life and recording units pass.

Primary isolated regressions show 17 failures in 32 cases; the additional library
review gap shows eight failures in 40 intermediate cases. All forty new cases
and the 148-case draw/numeric gate pass after repair. Pinned upstream master
`7940c81b91f53c965dad5bc7a26bdf43a6ffa72e` retains affected branches. Open #11486
changes Converge and nearby X code, without superseding these guards; #12677 is
wheel/planeswalker logic. Scoped searches/patch review are not exhaustive branch
or upstream-runtime proof. Recheck and adapt portable tests before submission.
No external PR/issue or learning-strength result is created by this log.

## PR-011: evaluation workers surviving timeout cancellation

F4-E1-T5's [native audit](learning/Evaluation-Worker-Lifecycle-Review.md) proves
that on executed JDK 21 a noncooperative worker can remain alive after helper
return and later run native cleanup on the same game-owned ability. Recording
is disabled in the reproduction. The cooperative and partial-approval controls
and existing native worker regressions pass in a 77-case gate. This is an engine
lifecycle concern, not a learned-policy or trace-only defect.

Pinned current master `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e` retains the
bounded join/stop fallback. Merged #11161/#11861 improve cancellation but do not
contain arbitrary noncooperation; closed unmerged #11718/#11895 and open #11314
were also reviewed. Their patch/source disposition is in the audit; do not file
a competing fix based only on their titles or descriptions.

No repair is claimed ready. The [containment proposal](learning/Evaluation-Worker-Containment-Design.md)
recommends a benchmark-scoped abandon/process boundary; F4-E4-T3 needs explicit
scope direction and a qualified contract before runtime work. A benchmark-only
implementation may remain branch-specific rather than be appropriate upstream.
Recheck upstream and agree classification/scope after implementation evidence.
No external PR or issue was created.

Already-merged mulligan corrections are not new PR candidates: F4-E1-T6's
remaining-land tally is present in pinned upstream, and F4-E1-T8's classic
free-artifact predicate comes from merged #13098. Canonical count migration and
other policy adoption keep their own source/contract review, with no duplicate
upstream proposal inferred from these local compatibility backports.

## PR-012 — Unleash Fury in Commander development play

Seed `26668192293484`, rotation 2 of the varied-neighbor review, produced seven
pairs of missing `Double` lookup warnings. The trace includes the spell in
Atarka's hand and no cast. That observation alone cannot establish a missed
play or explain the winner. The script uses `NumAtt$ Double`. PumpEffect
handles that token per target on resolution. The original PumpAi instead
asked for a variable before selecting a creature. The same warnings occurred
without tracing in both arms of the first pinned development pair.

A controlled test on the original build put an unblocked Grizzly Bears or
Craw Wurm against an opponent with four or twelve life respectively. Both
casts and targets were legal. PumpAi declined both doubles and accepted the
equivalent numeric bonuses. Forced resolution produced exactly lethal power.
The [regression](../../forge-gui-desktop/src/test/java/forge/ai/PumpAiDoubleTest.java)
also checks fixed bonuses, a zero bonus and surviving a trade with doubled
toughness. The AI now uses each candidate creature's current net stats in the
existing beneficial pump filter. Resolution and the card script are unchanged.

Upstream master PumpAi blob `d151c3672127f47805df2d0f5cdff9b73083f177`
retained the generic amount lookup and TODO. Open PR searches for Unleash
Fury, PumpAi and NumAtt with Double returned no matching fix. Diffs of
#11746, #11499, #8323 and #11373 showed no superseding Double calculation.
This was a scoped search. No PR was opened.

The [corrected development replay](learning/Commander-Corpus-and-Rotation.md#corrected-heuristic-rotations)
used identical printings for seed 26668192293484. In rotation 2, the five
missing-variable warnings in the pinned pre-fix replay fell to zero. Emmara
won both times. None of the eight corrected logs contained the warning.

## PR-013 — Multiplayer outcome text assumes two players

In the [independent pod review](learning/Commander-Corpus-and-Rotation.md#independent-heuristic-rotations),
seed `253290263460188`, rotation 2 ended on global turn 33. The participants
began 9, 9, 8 and 7 turns in seat order. The text log printed `Game Outcome:
Turn 17`. The [formatter](../../forge-game/src/main/java/forge/game/GameLogFormatter.java)
always divides the global count by two and rounds up. The native trace
records the correct global count and individual turn owners.

Keep this presentation issue separate from simulation outcomes. Check the
upstream convention for two-player games and agree how to label multiplayer
counts before changing it. Dividing by the initial player count also loses
eliminations, skipped turns and extra turns. A regression should exercise the
actual outcome formatter with changing numbers of active players. No upstream
review or implementation yet.

## PR-014 — Shared tap costs during convoke

In [two Emmara games](learning/Commander-Corpus-and-Rotation.md#independent-heuristic-rotations)
the AI tried to pay one more mana than was available. Jaspera Sentinel
requires tapping a second creature. Cost adjustment recorded the planned
convoke taps without physically tapping the creatures during prediction.
The mana planner then cleared its reservations and counted a convoker
again for Sentinel. A [native test](../../forge-gui-desktop/src/test/java/forge/ai/AiConvokeTest.java)
predicted X=2 instead of 1 with four convokers, Sentinel and no lands.
The corrected planner preserves the chosen taps for this forecast.
Independent effect payments and actual taps keep their original behavior.

Upstream master ComputerUtilMana blob `fc4d91156525552448929e7ea5eb25a65384a887`
has forecast reservations but its ordinary adjusted cost path does not
pass the convoke selection. Open PR searches covered convoke, Jaspera
Sentinel, March of the Multitudes and ComputerUtilMana. Reviewed the
overlapping patches in #6646, #11198, #13353, #12462 and #11486. In
particular #6646 changes how convoke is paid and #11198 changes mana
planning. Reproduce on the latest upstream before submission. No PR opened.

## PR-015 — Repeated play permissions in AI candidates

In the first Clash average control, decision `0:1063` (event 3458) evaluated
The Twelfth Doctor from exile twice. The second description named Yasmin
Khan twice. The [native tests](../../forge-gui-desktop/src/test/java/forge/ai/AiPlayPermissionTest.java)
resolve the actual Yasmin ability without tracing. The AI produced two
candidates from one permission, and six with As Foretold for two real costs.
Card.getAllPossibleAbilities creates the granted variants. When the base
spell is unavailable, ComputerUtilAbility retains those variants and then
used to expand them again.

Keep each granted option once through the second pass. Compare mana-only
costs within adjacent grants for the same card face and API, preserving
separate sources even at the same cost. Ordinary hand casts still expand.
This changes native enumeration, including callers in simulation search.
It does not establish that the AI ought to choose the exiled card.

The upstream default branch retained that expansion in ComputerUtilAbility
blob `4ad55084dee90ab2d51539df79bdb648c5d9b300` and GameActionUtil blob
`ecefa8f18584632726fa75e930452bbac830f6bc`. PR searches for
getOriginalAndAltCostAbilities, getAlternativeCosts and MayPlay with AI
found related land and zone permission work (#12770 and #11398). No
superseding AI enumeration fix was identified. Recheck before submission.

Commander Effect grants use the same path. On the earlier helper, the native
partner test produced four spell options instead of two. The corrected helper
offers The Thirteenth Doctor and Yasmin Khan once each. A third card in
the command zone receives no grant. The same-cost test retains separate
As Foretold sources. See the [command-zone observations](assessments/F4-E2-T1/clash-command-groups.json).

## PR-016 — Doubling from attack triggers

Thrakkus the Butcher produced missing Double variable warnings in three
Clash controls. The native [forecast tests](../../forge-gui-desktop/src/test/java/forge/ai/AttackTriggerForecastTest.java)
show a real discrepancy. Before correction the AI expected zero bonus for
Thrakkus, a Shivan Dragon with Crucible of Fire, and Grunn attacking alone.
Resolving PumpEffect gave +3/+0, +8/+0 and +5/+5 respectively. Grizzly Bears
received no bonus. The forecast now reads the eligible recipient's current
net stat for the Pump literal. PR-012 covers a different targeted spell path.

The upstream default ComputerUtilCombat blob
`29aad4345447e88a411e82702eeb9c7cbbc3a221` still treated Double as a
variable. Searches for Thrakkus, ComputerUtilCombat with Double and
predictPowerBonusOfAttacker found no superseding fix. Related hits included
#12072, #8404 and #11981. Refresh before submission.

Review also caught an eligibility bug. When considering Grunn after
another attacker, the AI still predicted +5 power. TriggerAttacks rejects
this group. Check both current attackers and the supplied plan, including
when the caller supplies only a combat. The old Exalted power guard
missed toughness. Compare both stats with Noble Hierarch present.

**Trigger preparation follow-up.** An isolated diagnostic run with a
temporary stack dump at the missing variable warning identified a second
path on both attacks. PumpAi.doTriggerNoCost called initialPumpAmount
before checking whether the trigger had any targets. This lookup produced
the warning even when the mandatory trigger was accepted and resolved.
Only compute ordinary numeric bonuses for target selection. Preserve paid
X preparation. The native [trigger test](../../forge-gui-desktop/src/test/java/forge/ai/PumpAiDoubleTest.java)
caught the lookup on a real Thrakkus ability. It checks acceptance and
resolution on two allied Dragons of different sizes and an opposing Dragon.

The upstream PumpAi blob `d151c3672127f47805df2d0f5cdff9b73083f177`
calculates both amounts directly before the targeting check. Searches for
PumpAi with Double and doTriggerNoCost with Pump found no replacement.
The related Harvestguard Alseids work concerns targeting a prevention effect.
Keep this distinct from the forecast correction when proposing changes.

## PR-017 — Surge of Brilliance before casting

In the [Clash review](learning/Commander-Corpus-and-Rotation.md#pilot-and-matchup-review-across-the-clash-blocks)
DrawAi rejected a Yasmin-granted cast as TargetingFailed. Its draw policy
also reports this for zero expected draws. MagicStack records a cast after
the decision, so the current turn count misses the prospective spell.
An exiled Surge counts itself on resolution. From the player's hand it
does not.

The [native tests](../../forge-gui-desktop/src/test/java/forge/ai/DrawAiCastCountTest.java)
exercise actual casts and resolution with and without an earlier Sol Ring
from exile. The original evaluator rejected a one-card draw and accepted
a two-card draw with only five cards left, violating its library reserve.
Correct the forecast for the exact expression, excluding copies and spells
already on the stack. Keep engine counting and phase preferences unchanged.

Upstream DrawAi blob `4e83ca114cef39b27306d5c0f2fec0075fc17756` evaluates
the current count and retains the zero-draw rejection. PR searches for
Surge of Brilliance, DrawAi with exile and ThisTurnCast with DrawAi found
no superseding correction. Related results included #11486 (converge)
and #13045 (Rogue Commander). Recheck before submission.

## PR-018 — Stack cleanup after a player leaves

F4-E1-T17 reproduced a null cast record for Propaganda during two
simulated eliminations. GameCopier reconstructs a stack entry without
casting the spell again. The card need not have a cast record. Look up
the spell instance by host, retaining the instance setter so controller
changes reach the view and subinstances. Do not manufacture a cast event.

The three-player regression failed on getInstanceMatchingSpellAbilityID
before repair. It checks that the copied spell returns to its controller,
the unrelated response stays on top and the source game remains unchanged.
Upstream Game blob `240bc2a5e1e5cce2d62581121713bdbffddf335c` still used
the cast record. Searches for onPlayerLost, castSA and GameCopier with
stack found no matching fix. Recheck against current master before filing.

## PR-019 — Activators in available mana queries

F4-E1-T15 traced missing activators to the mana check when deciding
whether to pay life for Steam Vents. A stale opponent on River of Tears
also returned blue when the payer had played a land and should receive
black. Exotic Orchard changed stored activators while inspecting sources.
The repair uses an ability copy with the same ID when the player differs.
The conditional, reflected and additional land regressions check returned
colors and the original ability state, including subabilities.

Upstream ComputerUtilCost blob `45e3480b555246c4f252f89a734c892a5f0e2a5b`
and CardUtil blob `63216b0ff2b4abd6867e9791b7dd9ce61f0300dd` still use
the implicit query and assign activators while reflecting. Searches for
getAvailableManaColors, getProducibleColors and mana ability activators
found related #11504, #11809 and #12863. Upstream now handles replacement
effects differently. Port the regressions first and recheck before filing.

## PR-020 — Unblockable target tapped during mana payment

F4-E1-T18. The AI can choose a creature to make unblockable in the first
main phase and tap that creature to pay for the effect. In the [observed
game](learning/Commander-Corpus-and-Rotation.md#precombat-decisions-before-an-uncast-doctor),
Kami of Whispered Hopes was the only potential attacker. Its mana activated
Rogue's Passage, leaving the AI with no attack. The rules allow the payment.

Reserve the selected target for the AI's precombat MakeUnblockable
payment. Protect it when choosing mana abilities, paying for filters
and selecting a second creature for a tap cost. Other potential attackers
can supply mana. Keep human autopay and the engine's legal targets intact.

Reviewed ComputerUtilMana `fc4d91156525552448929e7ea5eb25a65384a887`,
AiCostDecision `34d90ca1f9941d1f0d9df4a4526b806028abf976` and EffectAi
`09eaa96dfa50d1f295e9311e7132c56c6954c236` upstream. The existing
Rogue's Passage PRs #10137, #10139 and #10140 concern targeting and
attack incentives. Searches for MakeUnblockable, Jaspera Sentinel and
open attacker payment fixes found no superseding repair. Check current
filter payment and tap reservations again before proposing.

**Filter review.** Include T18-ST1. Without removing unavailable sources
before filter ordering, three Forests and Azorius Signet were incorrectly
declined. The native test verifies actual payment and an untapped target.

## PR-021 — Nested AI evaluation can extend the caller's deadline

F4-E1-T19. When a simulation uses another game's player timer, a fresh
Game AI Eval thread can receive a full timeout even as its caller runs
out of time. Future.get uses that same later deadline. Capture the
earlier absolute limit on the submitting thread. Keep the session timer
independent so the change also works with upstream's long keys.

Reviewed upstream AiController `c0517a7f849111a173a07f4ba032daa5f58c4a2f`,
AiAttackController `74ae4cef3f066c6fe3116ea5718648502a7b3822` and
AITimeoutTracker `8771d473085b66354f6fc26947bd6e68ccba81b8`. Searches for
AITimeoutTracker, AI deadline and open AI timeouts found no equivalent
change in #11314, #11981, #12527, #12528 or #11273. Recheck before filing.
The native test observes the remaining time inside an actual ability
evaluation for both orderings. There is no measured game speedup.

**Combat handoff.** Include T19-ST1 in the same proposal. A Juggernaut
attack worker had 59.89 seconds remaining despite a 10-second caller
limit. invokeAll already considered the caller. Now both the pool and
the wait use one captured deadline, including when predicting a human
player's attack without opening a session.

## PR-022 — Face-down exile visibility in AI game copies

**Local reproduction and fix.** [F4-E4-T1-ST38](learning/Feature-4-Learning-Benchmarks.md#f4-e4-t1-st38--restore-face-down-exile-visibility-in-copied-games)
found that the copied card was face down while its view remained face
up. A player could be shown an exiled card visible only to another
player. The existing model-state regression passed in that situation.
Include the four-player visibility regression and preserve the order
of zone insertion and view refresh. Upstream applicability is unverified.

## PR-023 — Vengeance replacement rules after subtype changes

**Local reproduction and fix.** [F4-E4-T1-ST52](learning/Feature-4-Learning-Benchmarks.md#f4-e4-t1-st52--check-vengeance-replacement-cache-coherence)
found that a warmed rules cache missed the exile replacement after a
sorcery gained Vengeance and retained it after Dark Tutor lost the subtype.
Include the two native CardState regressions with the missing cache flag.
These tests change the type directly. Whether a particular game reaches
either transition and whether upstream still needs the fix are unverified.

## PR-024 — Stale defender ratings across simulated resolution

[ST72d.2](learning/Commander-Runner-Qualification.md#st72d2--rating-lifetime-at-controller-boundaries)
reproduced a stale attack target after Opportunity resolved in a
four-player GameSimulator copy. With a warmed rating the attack
went to the old leader. With a cache clear after resolution the
same attacker chose the new leader. The fixture explicitly primes
the ratings. Confirm a naturally populated stale entry before
classifying the fix. Check current upstream code and open PRs.
Any repair should preserve legitimate reuse, random draw order
and the isolation of unrelated games and evaluation workers.

[ST72d.3](learning/Commander-Runner-Qualification.md#st72d3--native-forecast-producer-before-simulated-combat)
confirmed native cache population without a direct rating query.
The AI selected and paid for Liliana of the Veil's ultimate in a
rollout copy. Resolution removed Sol Ring and one land. The next
attack used the earlier leader. A cleared control changed defender.
Keep the regression focused on the final follow-up path. Live
incidence and current upstream applicability remain unverified.

[ST72d.4](learning/Commander-Runner-Qualification.md#st72d4--scoped-rating-refresh-experiment)
corrected the two copied attack targets in a disposable build by
discarding only the attacker's board ratings before declaration.
Three negative controls failed before refresh and passed afterward.
Performance, randomness and concurrent publication remain open.
This candidate has no production patch yet.

[ST72d.5 review](learning/Commander-Runner-Qualification.md#st72d5c--downstream-rating-reuse-and-scheduling)
rules out both unconditional prototypes. The declaration bypass
left stale scores in DetainAi. Eviction missed a forced late
publication. Both consumed extra random draws on unchanged boards.
A future copy-local lifetime needs to cover subsequent readers,
reject old publications and preserve valid reuse. Establish
mutation coverage before selecting a mechanism. Check current
upstream applicability separately. No production patch selected.

## PR-025 — Repeated land entry checks during AI land planning

[ST73e](learning/Commander-Runner-Qualification.md#st73e--repeated-land-entry-questions)
identified duplicate calls to AiController.landEntersTapped from
LandPlanner and the fallback. [ST73f](learning/Commander-Runner-Qualification.md#st73f--single-choice-land-reuse-experiment)
tested lazy reuse per card object within one choice. Six hands
needed 18 computations instead of 190. The selected cards and
next random values matched, including three actual plays in separate
fixtures. No production change has been made.

Classify as a potential performance improvement. Before proposing,
review current upstream and open PRs, test real costs on varied
boards and verify replacement and static-effect side effects.
Cover multiple faces, play from other zones, different objects
sharing a name and conditions that change between choices.
Do not cache across calls or change projected future land rules.

## PR-026 — Flashback payments during Monte Carlo candidate selection

The printed and Snapcaster-granted flashbacks on Think Twice both say
"Draw a card." With three Islands available, both options can be cast
and leave different amounts of mana behind. The picker dropped the
second payment when merging approved options and when comparing a
discovered option against an approved one. The shared play key now
uses the same cost representation as the copied flashback lookup.
PR-002 covers a later step, applying the chosen cost in the copy.

The two FlatMonteCarloCandidateTest regressions failed on the prior
picker and passed locally with the change. Verify against current
upstream before proposing a fix. No card script change required.

## PR-027 — Duplicate activations displace distinct spells

With the same target, two Prodigal Sorcerer activations occupied
both slots before deduplication. Lightning Bolt and Shock were
both playable. Applying the existing duplicate check before the
width limit preserves the heuristic favorite and fills the other
slot with Lightning Bolt. A distinct target keeps the second
activation eligible. See FlatMonteCarloCandidateTest for the
two widths and independent copied resolutions. Check upstream
and controller guard ordering before submission.

## PR-028 — Alternate targets of a single approved ability

With one untapped Prodigal Sorcerer and opposing Llanowar Elves,
the main phase shortcut returned the approved activation immediately.
The picker could compare the opponent and the Elves. Two equivalent
approvals triggered that comparison even after the picker merged
them. PR-027 exposed the same omission with an overfull list.

The controller now consults the existing alternate-target rules
before taking the shortcut. FlatMonteCarloCandidateTest exercises
one, two and nine activations through the original AI controller
and confirms a lone Royal Assassin with only one legal victim
still skips search. Check current upstream and target enumeration
overhead before proposing the change.
