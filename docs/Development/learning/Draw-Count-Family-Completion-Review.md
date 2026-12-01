# F2 completion review: initial native draw-request contract

**Complete (scoped): DRAW_COUNT_REQUEST_V1 only.** This is the initial supported
input/action contract, with declared partial observation. It does not complete
combat/reactive/mulligan coverage, every action family, benchmark design or a
learned pilot. F2's completion gate is per declared family, not all Magic.

| Epic / acceptance | Delivered evidence |
| --- | --- |
| F2-E1 permitted inputs and timing | V31 current chooser, frozen own-entry rules/resolution view, exact hand-limit tags, visibility and missingness tests; explicit input allowlist. |
| F2-E2 request meaning | Engine-owned native DrawEffect receipt, exact executing ability/current drawer/range, request units and zero meaning; no absence-of-replacements, actual-draw or strategic guarantee. |
| F2-E3 domain and binding | Exact requested integer interval, original invalid-return retention, same-entry and resolving-root association; root and executing subability may differ. No heuristic candidate pool is promoted to a legal-action mask. |
| F2-E4 per-family validity | Exact tuple/provenance/permission/input/lifetime gates, ordered reasons, opt-in ledger and source manifest, transactional publication and historical/default compatibility. |
| F2-E5 honest coverage | Retained/accepted/refused rows counted separately; unknown opportunities stay unknown; existing callback accounting keeps its original scope. |
| F2-E6 bounded capture | Unchanged budgets and supported prior resource checkpoints; two/three additional hand-limit units, bypass/failure tests and unchanged seeded engine facts/order. No new resource/strength claim. |

The final implementation passes 498 Python tests; the V31 producer passes 460
selected Java cases. The genuine clean V31 game has 12 native number-range
lifecycles: eight eligible, four refused because stack inputs/bindings are partial.
Full/filtered family ledgers are byte-identical. All general artifacts are
unchanged by opt-in, and 223 historical artifacts from 32 streams retain their
bytes. One accepted example is choice:170 with action value 3; choice:134 remains
refused with INPUT_UNAVAILABLE / INPUT_BINDING_UNPROVED. No later reveal repairs it.

[Completion receipts](../assessments/F2-E4-T3/completion-validation.json),
[actual accepted/refused rows](../assessments/F2-E4-T3/actual-family-examples.json),
[artifact hashes/manifest comparison](../assessments/F2-E4-T3/family-artifact-validation.json),
[final-source recheck](../assessments/F2-E4-T3/final-source-validation.json),
[engine ordering/control](../assessments/F2-E4-T3/engine-order-validation.json)
and [V31 producer validation](../assessments/F2-E1-T3/validation.json) define
actual scope/provenance. These are correctness examples, not independent held-out
games, a precision estimate or proof that an observed action was best.

Review prioritized and fixed two current-item defects: exact native provenance
wire type (ST5) and explicit non-AI chooser refusal (ST6, separate fix commit).
Publication/racing-file and source-mutation tests exercise the actual exporter,
not a parallel test implementation. No remaining initial-family contract defect
was established. Native profile/source declarations remain trusted traceability;
they are not cryptographic binary attestation. Dirty builds are not admitted.

General exports remain trainingReady=false. The new inputActionEligible gate
means this one observed input/request/value meets the named contract; it is not
outcome/reward/teacher-quality eligibility or a global permission to train.
F5 must select objective, encoding and adapter behavior before a learned pilot.
Broader family domains/history/control knowledge require their own selected F2/F3
work; they are outside this completed initial scope.

Newly prioritized existing-policy work is **F4-E1-T2**, OptionalDraw unlimited-hand
and arithmetic audit, before freezing that baseline. The next coverage design is
**F3-E1-T2**, the branch/boundary inventory. F4-E1-T1's charter may proceed in
parallel after its comparator questions are explicit. Benchmark campaigns and F5
implementation retain their dependency gates; no earlier optimization is resumed.
