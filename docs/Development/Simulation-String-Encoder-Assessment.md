# OPT-004: compatible bulk string emission

The [selected contract](Simulation-String-Encoder-Optimization-Contract.md) is
implemented in SimulationTraceWriter. Unescaped UTF-16 spans go directly to the
existing BufferedWriter; quotes, backslashes and controls retain their previous
escapes. Generic C0 escapes use lowercase hexadecimal digits directly. Map/list
traversal, numeric/enum/fallback handling, synchronization, UTF-8, buffering,
flush/close boundaries and source event order retain their existing behavior.
There is no wire/schema, permission, admission, budget or compression change.

## Compatibility and measurement boundary

The reference is commit 3339808b793, including the separately committed
[close-error prerequisite](assessments/OPT-004-writer-close/checks.json).
Both writers are compiled into isolated class directories with Java 17 targets;
the remaining producer classes, probes and JDK are identical across variants.
Neither runner switches the active checkout or installs a phase agent in native
games. Exact source/class hashes and commands identify the effective writer.

Forty-three focused writer cases pass against both reference and optimized
writers: all 32 C0 controls with independent wire expectations, empty/plain and
adjacent escaped strings, BMP/supplementary characters, raw U+2028/U+2029, spans
longer than the buffer, supplementary pairs before/across/after the 8192-unit
boundary, nested values, null, booleans, long/decimal numbers, enum/fallback/map
keys, overwrite behavior and close failures. Both malformed surrogate cases
retain visible IOException failures. The self-suppression defect has its separate
fail-before/pass-after receipt; it is not credited as an encoder speedup.

Exact replay uses 177 damage, 259 Commander-prefix and 258 Commander-hash actual
records plus one synthetic string-edge record. These bounded excerpts preserve
source order but are not complete/exportable games. Gson is development-only:
parsing and setup precede timing, insertion order and original numeric lexemes
are retained, and replay numbers are Gson lexical Number values rather than all
of the producer's runtime Number classes. Three measured passes plus flush use
the actual UTF-8 writer. Close/checksums are outside timing. Each of four replay
JVMs has one discarded and six retained rounds, with eight warmup passes before
each round. Every round has the exact corpus bytes repeated three times.

The pipeline repeats actual collector/UTF-8 fixtures in eight sequential JVMs,
with opposite control/profile and before/after orders. Each JVM has one discarded
and four retained rounds, four warmup/eight measured operations per fixture.
All 576 retained operation-window receipts pass the ordinary physical-file and
input validators. Before/after/control/profile comparisons retain callback
results, policy, traversal work, source/failure counts and the entire measured
record sequence, ignoring only elapsedNanos values and JSON object key order
between independent executions. Exact replay separately proves the encoder
preserves a supplied object's byte order. Exhausted, capture-failed and
writer-failed windows remain separate from healthy costs.

## Measured costs and practical limits

Replay medians pool twelve retained round means per variant. CPU is microseconds
per emitted record, including UTF-8/file-cache output and final flush. Actual
record replay CPU fell approximately 45–53% in these samples; this is not a
measured improvement in AI quality, game throughput or whole-process CPU.

| Replay corpus | Reference CPU, µs/record | Optimized CPU, µs/record |
| --- | ---: | ---: |
| Damage | 24.35 | 13.34 |
| Commander prefix | 40.62 | 19.20 |
| Commander hash | 37.96 | 18.44 |
| Synthetic long/control string | 1,054.33 | 231.94 |

Replay allocation varies with JVM compilation: damage is about 105 B/record in
the reference repeats, while optimized repeat medians range from 105 to 325 B.
Commander/hash show the same compilation-sensitive effect. The synthetic control
case falls from about 20.8 KB to 3.1 KB/record. These results do not establish a
general allocation improvement for ordinary messages.

The following uninstrumented pipeline medians pool eight retained round means.
CPU includes capture, freezing, collector conversion, encoding and physical
UTF-8 writes/flushes. KB is decimal. Per-pair/per-round ranges remain in evidence.

| Fixture / callback | Reference ms/op | Optimized ms/op | Reference KB/op | Optimized KB/op |
| --- | ---: | ---: | ---: | ---: |
| SMALL / NUMBER | 0.558 | 0.502 | 149.2 | 149.0 |
| SMALL / MAX_X | 0.643 | 0.619 | 151.9 | 151.7 |
| SMALL / DAMAGE | 0.614 | 0.582 | 152.4 | 152.1 |
| MULTIPLAYER / NUMBER | 1.940 | 1.482 | 741.2 | 740.9 |
| MULTIPLAYER / MAX_X | 2.050 | 1.401 | 743.9 | 743.6 |
| MULTIPLAYER / DAMAGE | 1.883 | 1.414 | 744.3 | 744.1 |
| CAPPED / NUMBER | 2.331 | 1.531 | 1,015.8 | 1,012.7 |
| CAPPED / MAX_X | 2.268 | 1.759 | 1,018.5 | 1,015.4 |
| CAPPED / DAMAGE | 2.417 | 1.604 | 1,018.4 | 1,015.7 |

The first pipeline repeat is mixed/slower in several optimized strata; the
second has much higher reference costs and lower optimized costs. For example,
MULTIPLAYER NUMBER is 1.484→1.582 ms/op in repeat A and 2.235→1.236 in B.
Pooling does not remove this host/JVM variability or establish statistical
equivalence, zero overhead or a universal speedup. Profiled NUMBER serialization
medians are approximately 0.400→0.273 ms SMALL, 1.272→0.700 MULTIPLAYER and
1.622→0.810 CAPPED. Inclusive phases overlap; they cannot be summed/subtracted
as exclusive stage costs. Current producer serialization allocation in that
profiled path is essentially unchanged.

The preliminary bulk-append implementation used BufferedWriter.append with a
range, which creates substrings. It was rejected in review; the accepted version
writes directly from the original String. The preliminary four replay/eight
pipeline JVMs are retained separately and excluded from these tables. Original
physical files were validated before lossless archival; gzip is evidence
housekeeping, not a runtime feature. Restore archived JSONL before revalidation.

## Gap review and ownership

OPT-004's selected string-emission increment preserves its byte/lifecycle
contract. Larger buffering, asynchronous output, compression and a different JSON
representation were not selected or measured. They are not implied follow-ups.

OPT-005 retains CPU calibration across hosts/JVMs, exact transient heap and
copied-controller construction. The pipeline allocation evidence still places
context/event freezing first: NUMBER allocates about 165/208 KB in MULTIPLAYER
and 226/281 KB in CAPPED in those inclusive phases. **Select OPT-002's trusted
immutable representation design next**, in its own commit, before permitting
reuse. Ordinary unmodifiable wrappers and arbitrary Number values do not prove
detachment/deep immutability; public input must continue to be copied/validated.
Do not treat all freeze allocation as removable or change capture budgets.

**Defer OPT-003 runtime changes.** NUMBER canonical-ordering medians are about
0.014–0.015 ms in the optimized cohort, far below serialization/capture/freezing.
Existing hidden-world ordering and permission contracts remain in force; new
evidence is required before changing their representation or tie-breakers.

Six native runs pass: damage-prefix and four-player Commander-hash before/after
pairs finish normally with identical complete AI/engine interleaving, represented
inputs, event indexes and RNG state/call counts. Both one-second timeout runs
remain censored with zero outcome-eligible decisions. Ordinary full/filtered
coverage reports agree in all six runs; initial shuffles precede GAME_STARTED.
These are compatibility checks, not timed game-performance comparisons.

The focused Maven integration selection passes all 72 cases without failures or
skips, covering writer, collector translation/failure visibility, run lifecycle,
input configuration and CLI validation. Seventeen Python cases pass: six new
tests use actual replay data to reject corrupt bytes, replaced rounds and false
corpus dimensions/declarations and invalid measurement count types, plus the existing nine physical-pipeline and two
native-interleaving checks. No unrelated whole-engine test-suite claim is made.

Evidence: [checks](assessments/OPT-004-string-encoder/checks.json),
[pooled costs](assessments/OPT-004-string-encoder/cost-summary.json),
[per-pair costs/ranges](assessments/OPT-004-string-encoder/comparison.json.gz),
[pipeline rounds](assessments/OPT-004-string-encoder/pipeline-rounds.json.gz),
[pipeline commands/classes](assessments/OPT-004-string-encoder/pipeline-metadata.json),
[replay rounds](assessments/OPT-004-string-encoder/replay-rounds.json.gz),
[replay commands/classes](assessments/OPT-004-string-encoder/replay-metadata.json),
[replay corpus](assessments/OPT-004-string-encoder/replay-corpus.tar.gz),
[native results](assessments/OPT-004-string-encoder/native-results.json.gz),
[native commands/classes](assessments/OPT-004-string-encoder/native-metadata.json),
[excluded prototype](assessments/OPT-004-string-encoder/excluded-preliminary.json.gz)
and [source freeze](assessments/OPT-004-string-encoder/source-freeze.json).
Archival receipts preserve original raw hashes and lossless restore paths.
All datasets remain trainingReady=false; no learning/training loop or completeness
guarantee is introduced.
