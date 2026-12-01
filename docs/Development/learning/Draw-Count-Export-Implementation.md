# F2-E4-T3: scoped draw-request export implementation plan

Parent: F2-E4, family eligibility and versioning. Complete (scoped), reviewed after F2-E1-T3 in the
current execution plan. This implements the existing [wire/output contract](Draw-Count-Interface-Version-Contract.md#reader-migration-and-optional-derived-output)
and [eligibility rules](Draw-Count-Eligibility.md); it does not authorize training.

## Bounded increments and review gates

| Subtask | Deliverable | Status / acceptance |
| --- | --- | --- |
| F2-E4-T3-ST1 | Settle the remaining implementation decisions and test/evidence inventory. | Complete (scoped), design: exact tuple, provenance and gate mapping below. No runtime export yet. |
| F2-E4-T3-ST2 | Implement the scoped row validator with meaningful unit tests against validated native inputs and refusal boundaries. | Complete (scoped): nine actual module tests pass; authentic native stream yields 8 accepted / 4 refused. Tests call the actual module using valid diagnostic lifecycles, retain invalid returns and distinguish metadata from features. |
| F2-E4-T3-ST3 | Integrate opt-in CLI/library artifacts, manifest/counts, spool traversal and transactional/default compatibility. | Complete (scoped): 497 Python tests pass, including eight export/CLI/publication unit methods. Test real publication failures, input/output collision, duplicate sources and validate-only counts. |
| F2-E4-T3-ST5 | Match native provenance wire type; regression against an actual RUN_STARTED receipt. | Complete (scoped), immediate ST2 gap repair: string "false" is the native format, not boolean false. |
| F2-E4-T3-ST6 | Explicitly refuse non-AI choosers even with an otherwise valid V31 profile. | Complete (scoped), immediate ST4 review repair of ST2: regression fails before fix, 498 Python tests pass afterward. |
| F2-E4-T3-ST4 | Validate actual producer output, source provenance, full/filtered parity and positive/refused population; review remaining gaps. | Complete (scoped): genuine 8 accepted / 4 refused; full/filtered exact ledger bytes, unchanged general/default artifacts and 223 historical files. A zero-accepted smoke remains valid diagnostic evidence. |

Keep independently completed increments in separate commits. Reprioritize a
current/earlier defect before the next increment; record newly found gaps with
owners. No tests created solely for coverage.

## Resolved implementation choices

The registered tuple is exactly DRAW_COUNT_REQUEST_V1 / PERMITTED_CHOICE_VIEW_V31 /
DRAW_COUNT_REQUEST / DRAW_COUNT_INPUT_V1 / DRAW_COUNT_ELIGIBILITY_V1. Its producer
foundation is `f8bb84f606546ae85952ed1c27e017302fd34840`, with the
[V31 producer/reader evidence](../assessments/F2-E1-T3/validation.json) and V30
native-seam regressions. Registration means the tested schema semantics; it does
not certify arbitrary future profile numbers or any individual row by name.

Initial provenance policy: **CLEAN_FULL_REVISION_V1**. Require a declared full
40-hex source revision and the producer's exact `engineDirty:"false"` string. Legacy/unknown/malformed revisions
or dirty/unknown builds give UNPROVED_PROVENANCE. Dirty builds are not admitted
in this version: no unreviewed external manifest flag or per-row certificate is
introduced. Revision metadata provides traceability under the producer's declared
profile, not cryptographic proof of binary/source equivalence. Do not add an
inference-time Git/network dependency or whitelist every unrelated future commit.
The manifest retains the original declared revision, dirty status and input hash.
A future dirty-source admission policy requires its own specified evidence path.

Validate the diagnostic stream first. Evaluate only retained NUMBER_SELECTION /
CONTROLLER_NUMBER_RANGE lifecycles, collecting all applicable reasons in the
published gate order. Require the exact registered observation profile, native
schema-1 receipt and own captured rules/resolution selector entry. The executing
ability may differ from the public resolving root; require the captured resolving
binding, not equality of root and subability IDs.

Required inputs: CAPTURED context, no omissions, complete permitted players/cards,
stack/request/prompt/hand-limit components and valid chooser/turn/stack/source/
target associations. Truncation, null required associations and incomplete root
target coverage refuse eligibility. Do not inspect hidden engine effects, later
trace events, labels, deck contents, diagnostic pools or private IDs to decide
support or build input. A native callback success alone cannot certify inputs.

Retain exact integer returns only when the matching terminal is COMPLETED and
within the exact received interval. Incomplete/error/censored examples remain
ledger rows with null input/action. A complete nonaborted run and a normally
completed own game are required. Other games' timeouts or unrelated ordinary
failed actions do not automatically invalidate this row. Source-wide accounting
absence or unknown invocation counts remain unknown; reject demonstrated failures
in the required row evidence rather than declaring all records failed from an
unrelated aggregate counter.

General artifacts and trainingReady stay unchanged. The new optional artifacts
use the exact schema-1 row/manifest contract, fixed refusal ordering, null input/
action on refusal, source hashes and accepted+refused=retained accounting. Reuse
validated spool state; no full dataset materialization, replay or persistent DB.

## Evidence to gather and current limits

The original clean V31 draw mirror includes native typed/hand-limit requests but
its first examined request is PARTIAL with an unresolved public root source.
Do not weaken the CAPTURED/no-omission gate to make this sample pass. Inventory
all its requests and test a direct public resolving spell in ST4. The actual
producer capture unit exercises a direct public native draw source; its positive
wire shape must be checked by the scoped validator too. Synthetic positive cases
must use the real supported tuple, with no fake semantic-certificate flag.

F4-E1-T2 owns the existing OptionalDraw heuristic audit; it remains ahead of
baseline finalization. F4/F5 retain objective usefulness, evaluation and learning.

The [feature completion review](Draw-Count-Family-Completion-Review.md) links final-source evidence and remaining owners. No initial-family defect remains established.
