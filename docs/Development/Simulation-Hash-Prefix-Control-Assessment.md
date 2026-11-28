# OPT-005: follow-up on candidate-prefix CPU variation

The [first production-shaped hash-four cost review](Simulation-Hash-Four-Candidate-Cost-Assessment.md#cpu-review-enablement-gate-remains-open) found higher/wider candidate-prefix CPU samples. Two additional diagnostic repeats compare installed V29, an unchanged source recompilation and the frozen candidate prefix path. They do **not** isolate a reproducible candidate-specific slowdown: the wider distribution also appears in the installed and unchanged controls. This resolves the current item's classification question without claiming zero overhead or identifying a precise host/JIT cause. Optional COV-008C integration may proceed with its separate native validation; prefix remains the runtime default.

## Matched controls

The diagnostic recompiles the original AiInputAdmission, AiInputContext and PlayerControllerAi with the same JDK/Java-17 target used for the isolated candidate. Post-execution javap checks show unchanged executable disassembly for those original classes and State. The inner Capture builder has identical executable disassembly in all three versions, including the candidate. Debug/line attributes are outside this comparison. The candidate's outer admission branch remains an actual code change.

Six sequential timing JVMs run installed/recompiled/candidate and then candidate/recompiled/installed. They use the frozen cost probe, fixtures, fixed callback returns, budgets, heap settings and declared JDK. This adds **480 measured and 120 discarded rounds**. The diagnostic has its own scope and artifacts; it does not replace or pool into the original hash-four cost comparison. Semantic status/omission/admission counts, callback/event counts, selected feature hashes and charged work match. Character differences retain the documented elapsedNanos-width allowance.

| Capped fixture | Installed median ms | Unchanged-recompiled median ms | Candidate-prefix median ms |
| --- | ---: | ---: | ---: |
| Direct capture, repeat A | 0.518 | 0.566 | 0.536 |
| Direct capture, repeat B | 0.457 | 0.284 | 0.249 |
| Numeric callback, repeat A | 2.139 | 2.089 | 1.673 |
| Numeric callback, repeat B | 1.912 | 1.673 | 1.655 |

For example, installed capped direct captures span 0.255–0.534 ms in repeat A and candidate captures 0.258–0.571 ms. Unchanged-recompiled direct captures include a 1.665 ms outlier; it is retained. Candidate repeat B transitions from 0.566 ms to approximately 0.24–0.25 ms across measured rounds. The original cost comparison remains valid evidence of its observed distributions, but its median difference cannot be treated as an attributable feature overhead. Recompilation alone does not establish the cause either.

## Decision and gaps

The controlled cost gate supports proceeding to optional integration: the counter remains bounded, gate receipt allocation is unchanged, fixed callback semantics/features/work agree, and the candidate-specific CPU concern did not reproduce consistently against matched controls. This is not a statistical equivalence result, a deadline-neutrality guarantee or a workload-independent performance promise. Broader host calibration and JVM/tier attribution remain OPT-005 limitations. Do not subtract the diagnostic medians from the original study or call lower mixed hash costs a healthy-capture optimization.

COV-008C still owns production configuration, strict wire/export/API/CLI behavior and real native full/filtered, RNG, shuffle-order and timeout checks before optional enablement. Controller/copy construction, exact transient capture retention and broader performance distributions retain their existing OPT-005 ownership. OPT-004/002/003 remain separate conditional optimization items. All reports remain trainingReady=false.

Both complete diagnostic cohorts pass the validator. The Python suite passes **395 tests**, including five tests using real diagnostic rows that reject missing controls, duplicate rounds, internally valid but changed features/work, and hash data substituted for a prefix control. No engine defect or ordinary-reader relaxation was introduced.

Reproduce after building the private candidate, using its frozen study directory:

```sh
python3 tools/decision-records/input-context-benchmark/run-hash-prefix-control.py \
  --candidate-study /path/to/candidate-study --classpath-file /path/to/classpath.txt \
  --java-home /path/to/jdk-21 --user-home /path/to/writable-profile \
  --output-dir /path/to/new-prefix-control
python3 tools/decision-records/input-context-benchmark/summarize-prefix-control.py \
  /path/to/new-prefix-control --output /path/to/prefix-summary.json
```

Repeat with `--order candidate-first` into another new directory. Run CPU-heavy validation after timing. Evidence: [comparison](assessments/OPT-005-hash4-prefix-control/comparison.json), [raw rounds](assessments/OPT-005-hash4-prefix-control/measurements.json.gz), [per-repeat summaries](assessments/OPT-005-hash4-prefix-control/summaries.json.gz), [commands and class/source receipts](assessments/OPT-005-hash4-prefix-control/metadata.json), [file receipts](assessments/OPT-005-hash4-prefix-control/files.json), [checks and disassembly hashes](assessments/OPT-005-hash4-prefix-control/checks.json) and [common inner-builder disassembly](assessments/OPT-005-hash4-prefix-control/capture-bytecode.txt.gz).
