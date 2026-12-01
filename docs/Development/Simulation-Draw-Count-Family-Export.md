# Scoped draw-count input/action export

Owner: **F2-E4-T3**. The optional family exporter evaluates validated standalone
number-range lifecycles under DRAW_COUNT_REQUEST_V1. General datasets, validation
and trainingReady keep their existing meaning; this does not train or enable a pilot.

```sh
python3 tools/decision-records/export.py decisions.jsonl \
  --family draw-count-request-v1 --output-dir analysis
python3 tools/decision-records/export.py decisions.jsonl \
  --family draw-count-request-v1 --validate-only
```

Choose either a full game trace or its decision-only stream for a run. Both are
supported; importing both duplicates the run identity and is rejected. Validation
only computes counts and writes no artifacts. Unknown family names are refused.

Opting in adds exactly `draw-count-requests.jsonl` and `draw-count-manifest.json`.
Every retained NUMBER_SELECTION / CONTROLLER_NUMBER_RANGE lifecycle has one
ledger row, including generic, legacy, unavailable, censored and invalid-return
refusals. A refusal has ordered reasons and null input/action. An accepted row
has no reasons, an allowlisted input and `{value:int32}` action. Invalid original
returns survive in choices.jsonl without clamping. No reward/outcome label or
strategic quality is inferred from the action, success, later draw facts or winner.

The manifest records the exact registered V31/native-request/input/eligibility
tuple, validator version, producer foundation, original source hashes/revisions,
retained/accepted/refused counts and reason denominators. Accepted+refused equals
retained; several reasons can apply per refusal. Unobserved opportunities stay
unknown. These are retained rows, not a complete decision population.

The initial provenance policy CLEAN_FULL_REVISION_V1 requires a declared full
40-hex revision and the native `engineDirty:"false"` string. Dirty/unknown builds
remain valid diagnostics but receive UNPROVED_PROVENANCE. Set the existing JVM
properties for the actual build when running simulations; these declarations
provide traceability, not binary/source attestation. No Git/network query,
external manifest proof flag or per-row semantic certificate is used.

Eligibility requires a captured original/current rules-state resolution selector,
complete required V31 inputs with no omissions, native receipt/chooser/range
agreement, proved public stack/root binding, and a normally completed own game
and nonaborted run. Root and executing subability IDs may differ. Partial views
remain refused. A source-wide unknown invocation count does not become zero, and
an unrelated earlier failed action is not attributed to this row.

Input contains exactly turn, phase, turnPlayer, chooser, players, cards, stack,
prompt, receivedParameters and chooserHandLimit. Disclosed history, diagnostic
joins, IDs, original pools, manifests, labels and later facts are excluded.
Local references and card/mana collection semantics retain the
[input contract](learning/Draw-Count-Input-Contract.md); an encoder must not turn
reference suffixes or hidden-order offsets into numeric features.

The exporter traverses validated disposable spool state. Modifying an input file
after validation cannot change the emitted row or its original source hash.
Existing general artifacts stay byte-identical with or without the family flag.
Both optional names participate in preflight, input-overwrite checks and staged
exclusive publication; a write or publication failure cannot leave a mixed set.
Racing files are preserved while our own published links are rolled back.

## Validation and review

498 Python tests pass. Ten validator-unit methods and eight real export/CLI/
publication methods exercise actual modules, including authentic native metadata,
invalid returns, partial/refused inputs, provenance, lifecycle, spool ownership,
file collisions and rollback. The authentic native game yields eight eligible and four incomplete-input rows.
Final-source full/filtered ledgers match exactly, opting in preserves every general
artifact, and 223 historical files retain their bytes. ST4 is complete;
[the feature review](learning/Draw-Count-Family-Completion-Review.md) records the
narrow certification and remaining owners. No playing-strength claim follows.

[Validator evidence](assessments/F2-E4-T3/validator-validation.json),
[integration evidence](assessments/F2-E4-T3/export-validation.json),
[final completion validation](assessments/F2-E4-T3/completion-validation.json),
[implementation plan](learning/Draw-Count-Export-Implementation.md) and
[eligibility contract](learning/Draw-Count-Eligibility.md) define the current scope.
