# COV-008C: optional V29 hash-four admission

Prefix remains the default. Simulations can explicitly select deterministic hash-four admission with an observation seed independent of the game RNG. This controls construction of input views; native callbacks, selections, action execution and publication eligibility are unchanged. The work allowance remains **256,000 units per game**, integer-divided among original registered players, with the existing structural caps and disclosure charging.

The [controlled candidate costs](Simulation-Hash-Four-Candidate-Cost-Assessment.md) and [unchanged-source prefix follow-up](Simulation-Hash-Prefix-Control-Assessment.md) precede this separate implementation increment. Their host/JVM, copied-controller construction and transient-memory limits remain explicit. Optional thinning is an availability tradeoff, not a workload-independent improvement or a learning-readiness claim.

## CLI and non-CLI configuration

```sh
forge.exe sim -d deck-a.dck deck-b.dck -s 12073 \
  -input-policy hash4 -observation-seed 7 -log-decisions decisions.jsonl
```

`-log-game full.jsonl` may be used instead or alongside decision-only output. `-input-policy prefix` selects the default explicitly and takes no observation seed. Hash-four requires exactly one seed in 0..Long.MAX_VALUE. Unknown policies, invalid/missing/multiple seeds, duplicate capture options and explicit capture options without structured output fail before starting a run. Invalid capture options are validated even without trace output; they never silently select prefix. Existing CLI usage errors retain the command's established diagnostic/return behavior.

Non-CLI code uses the immutable value and original-controller setup API:

```java
AiInputCaptureConfig config = AiInputCaptureConfig.hashFour(7L);
controller.configureInputCapture(config);
```

Configure original controllers before recording or disclosure intake and pass the same configuration through the trace adapter. The internal SimulationTraceRun overload carries it to each game's collector. Conflicting or late setup fails; budgets and ordinals are never reset. Ordinary callers without explicit configuration retain prefix. Configuration lives in forge-ai and the adapter; Game gains no policy dependency, registry or policy settings. Copied/replacement/foreign-game controllers cannot allocate another configured share. No per-capture property lookup or mutable global policy map is used.

## Receipts and counter boundaries

The input profile/schema remains V29 with admission schema 1. The exact six-field receipt remains outside the policy feature projection:

```json
{"schemaVersion":1,"policy":"HASH_THINNED_V1","denominator":4,"observationSeed":7,"ordinal":1,"status":"SAMPLED_OUT"}
```

That example applies to player key 1. The fixed 64-bit mix includes the owning **long** engine player ID from perspective.chooserPlayerId (not the run participant ID), seed and positive scoped ordinal, using Java overflow semantics. One atomic counter is shared by all eligible families for an original player/Game. Disclosure intake spends work without consuming a capture ordinal. Reproducibility depends on the same scoped player key, seed and eligible-call sequence, not just a game seed or deck name. Engine RNG is neither read nor advanced to make the admission decision.

SAMPLED_OUT has null policy, unavailable coverage, empty unavailable diagnostics and exactly CONTEXT/ADMISSION_SAMPLED. It skips view traversal and input suppliers without a capture-work debit. Diagnostic callback recording and the native callback still occur. ADMITTED means a selected attempt; later exhaustion or interruption can still yield unavailable input. Sampling runs before the work-budget check. The final signed-long ordinal is valid; subsequent requests retain the configured policy/seed with COUNTER_OVERFLOW, null ordinal and no traversal or work charge.

Existing disabled/copy/closed/interrupted/perspective guards run before gate allocation/increment. Known bypasses retain BYPASSED with null configuration/ordinal. A recorder that cannot establish the gate after a capture exception emits UNESTABLISHED, preserving the distinction from known bypass. Original exceptions and failure visibility remain unchanged. Tickets do not authorize publication after closure, and charged work is not refunded.

## Reader, exports and coverage

The reader validates every V29 receipt before unavailable-context early returns. It checks policy/denominator/seed types and ranges, ordinal bounds, exact sampled reasons and the deterministic selection result for the declared seed/player/ordinal. It rejects booleans as integers, contradictory selected/omitted status, extra fields, unavailable views carrying features or bindings, and hash metadata in older profiles. V1–V28 keep their exact supported shapes; experimental admission reasons remain unsupported.

Only policy remains the feature projection. Seed, ordinal and admission status stay observation metadata in exported contexts. Coverage adds observed known-gate configuration groups when hash receipts occur. Configuration aggregation and output sequences use the existing disk spool, including when many seeds are observed. Prefix-only coverage retains its existing admission-audit shape. Repeated frozen references count repeatedly; absent/legacy input is unknown, and observed ordinals are not exact attempt or delivery counts. A deterministic denominator is not an unbiased captured-example probability. All artifacts remain trainingReady=false.

## Implementation review and assigned limits

Review reproduced a setup bug in the new integration: the 16-player source-accounting cap also stopped policy configuration, leaving a later original AI on prefix. The regression fails before the fix with expected HASH_THINNED_V1 / actual FIXED_SHARE_PREFIX_V1 and passes afterward. The collector now configures every original AI while retaining its accounting cap and explicit incomplete-source receipt. No unsupported extra share or false complete-accounting claim is introduced.

Broader checks also found two older fixtures that contradicted the original-controller/setup contract: action-linkage recording started before collector setup, and a zone-history fixture expected a replacement controller to receive a policy view. Their separate commits correct the fixtures and strengthen unavailable/bypassed assertions. Production ownership/setup guards were retained.

The targeted Java suite passes **786 cases**; the Python suite passes **406 tests**. New checks exercise real supplier skipping, natural exhaustion without funding mutation, disclosure-before-first-ordinal setup, callback return/exception identity, overflow and long-key arithmetic. The same 120 independent vectors are checked against the actual Java counter and production Python reader. CLI tests cover bad options with and without output and valid seeds 0, 7 and Long.MAX_VALUE. Collector tests cover full/filtered and decision-only output, timeout status, null setup before file creation and the accounting-cap regression.

Native validation covers **12 processes: 10 normal finishes and two censored timeouts**. Three normal comparisons preserve default-prefix inputs and the entire AI/engine event sequence against source-pinned prefix commit 4b36448d61d; three hash comparisons preserve native results, full event interleaving and engine RNG while allowing declared input-availability differences. All 24 full/filtered reports agree apart from source-record counts, with complete unsaturated accounting and zero observation failures. Every run observed initial shuffles before GAME_STARTED. Both one-second timeouts emitted GAME_STARTED, contained no input contexts and have zero outcome-eligible decisions.

The hash Monte Carlo run finished normally with 99 rollouts across 21 search records, all reported as decided by rollouts (16 kept-heuristic, three wins and two overrides). Its actions/outcome are not a deterministic same-seed compatibility or overhead control. Native process time includes startup, gameplay and host effects.

The four-player Commander seed illustrates redistribution: prefix has 661 observed available context references and 1,992 budget-exhausted references; hash-four has 656 available, 1,972 sampled-out and 25 budget-exhausted references. The last declared turn with an available reference moves from 28 to 49. These counts can repeat frozen views and pool existing clock bases; they are not unique captures or exact exhaustion instants. One seed does not establish a general improvement.

Six legacy fixtures retain **41 byte-identical artifacts**. A real decision-only hash stream exports all seven artifacts through the public export command. Actual selected/sampled messages and file/source receipts are retained below. No sustained-game completeness claim follows from optional thinning. COV-004 retains history/domain/control completeness; OPT-005 retains broader host/JVM and resource attribution; OPT-004/002/003 retain separate evidence-based optimization work. Heuristic and Monte Carlo policy quality and neural learning remain outside this admission feature.

Evidence: [checks and source freeze](assessments/COV-008-optional-hash/checks.json), [native comparison](assessments/COV-008-optional-hash/comparison.json), [original native reports](assessments/COV-008-optional-hash/native-results.json.gz), [full-order revalidation](assessments/COV-008-optional-hash/native-revalidation.json.gz), [commands/reference and runtime hashes](assessments/COV-008-optional-hash/native-metadata.json), [raw file receipts](assessments/COV-008-optional-hash/native-files.json), [actual messages](assessments/COV-008-optional-hash/messages.json.gz), [legacy artifacts](assessments/COV-008-optional-hash/legacy-artifacts.json), and [real export receipt](assessments/COV-008-optional-hash/export-example.json). The pre-fix collector source is retained for the accounting-cap regression. Previous process-resource cohort JSONL files were losslessly gzip-compressed in the workspace; their recorded original byte hashes remain recoverable with `gzip -dk *.jsonl.gz`.
