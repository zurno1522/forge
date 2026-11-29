# OPT-004: bulk string emission without a wire-format change

The [real collector/UTF-8 checkpoint](Simulation-V29-Pipeline-Cost-Assessment.md) identifies synchronous encoding/writing as the leading CPU investigation. The optional V29 policy is now [implemented and natively validated](Simulation-Optional-Hash-Admission.md); this optimization retains default prefix, policy permissions, structural/work limits, all fields and event order. Sampling is not an optimization control.

## Selected implementation boundary

Change only SimulationTraceWriter's string escaping: scan the same UTF-16 code units, append contiguous unchanged spans in bulk, and emit the existing escapes at quotes, backslashes and C0 controls. Replace the generic-control String.format call with the same lowercase, zero-padded hexadecimal spelling. Preserve raw valid Unicode, enum names, map-key stringification, insertion/iteration order, numeric/fallback handling and one JSON object/newline per write. Do not introduce Gson into production, a different JSON format, compression, asynchronous queues, caching or record retention.

Keep writer synchronization, buffering, UTF-8 charset and lifecycle boundaries. Valid emitted character sequences and physical UTF-8 bytes must match the source-pinned encoder. Failed output must remain visible with the original IOException as primary and secondary close failures retained. Malformed surrogate input must retain the established UTF-8 failure behavior; partial bytes from a failed write are not successful output and have no byte-equality guarantee.

## Verification before acceptance

Use independent golden expectations for control escaping, quote/backslash adjacency, empty/plain strings, BMP/supplementary Unicode and raw line-separator characters. Cover malformed-surrogate and injected I/O failures as failures, not shorter healthy output. Preserve nested/null/enum/number/fallback behavior and file overwrite/idempotent close semantics. Reproduce and separately fix any existing lifecycle defect uncovered during this prerequisite review before measuring the encoder change.

Measure source-pinned before/after encoder classes with the same current producer and real collector/UTF-8 fixtures. Use opposite control/profile JVM orders, repeated rounds, original callback results and unchanged policy/work/source receipts. Keep exhausted/capture-failed/writer-failed windows out of healthy cost medians. Preserve physical line/byte/hash validation and exact normalized records; elapsedNanos diagnostics can differ between separate executions. Pure encoder replay of the same records must have exact bytes. Report per-round CPU/allocation ranges and distinguish overlapping phase spans and process startup from synchronous operation cost.

Include actual recorded message replay plus native full/filtered/order/timeout checks appropriate to a writer-only change. No claims of deterministic Monte Carlo outcome equivalence, universally fixed overhead or exact capture peak memory follow. Run only the checks justified by changed code, failures or unresolved evidence; avoid unrelated policy suites.

## Gap ownership and next review

OPT-004 owns string emission and its writer-error regressions. Full producer freezing, copied-controller construction and exact transient retention remain OPT-005/OPT-002. Trusted immutable reuse needs its own representation/ownership contract; ordinary unmodifiable wrappers and arbitrary Number values do not establish deep immutability. Canonical ordering remains OPT-003 and needs new evidence before a runtime change. After this increment, review the refreshed phase/allocation evidence and select or defer those conditional items explicitly, in separate commits.

Design and runtime implementation retain separate commits. This contract changes no production behavior or measurements.

## Delivered writer-error prerequisite

The actual writer close regression fails against ff770754252: when flush and close
throw the same IOException instance, Throwable.addSuppressed rejects self-suppression
and masks it with IllegalArgumentException. The separate fix skips only that
self-suppression. Four writer cases pass afterward, preserving the primary error,
retaining a distinct secondary error, attempting both operations once and retiring
the writer even after failure. Healthy JSON/UTF-8 behavior is unchanged. See the
[fail-before/pass-after receipt](assessments/OPT-004-writer-close/checks.json).
This is a branch trace-writer defect, not an upstream rules/card bug or an encoder
speedup; the bulk-emission work remains a separate increment.

## Delivered string-emission increment

The [implementation assessment](Simulation-String-Encoder-Assessment.md) records
exact-byte replay, source-pinned pipeline costs, six native compatibility runs,
72 focused integration cases and 17 Python checks. Bulk spans write directly
from the original String, avoiding range-append substrings. Whole-pipeline/JVM
variability and replay allocation limits remain explicit. OPT-002's representation
design is selected next; OPT-003 runtime work is deferred by the measured ranking.
