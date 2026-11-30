# OPT-005: populated stack identity lifetimes

The [separate contract](Simulation-Stack-Identity-Memory-Contract.md) now has a
development-only implementation and measured checkpoint. Real controller casts
populate stack/resolution identities; individual resolution, bulk clear and
observation closure retire them at their actual boundaries. No production class,
event ordering, schema, capture policy or game rule is changed by this item.

## Workload and validation

Two sequential JVMs use the same current producer, with the independent memory
agent off/on. Each casts 123 selected Memnite spells across nine cases: depths
1/8/32, each resolved individually, bulk-cleared, or left in flight when the
observation closes. There are 41 individual resolutions per JVM. These are
controlled engine operations, not completed simulation games or a timing study.
Four executable Java check programs also pass; the instrumented run produces
6,491 complete boundary reports. All 50 selected Python tests pass, including
10 new tests against actual designated-boundary and physical-record fixtures.

The source-pinned control and instrumented runs have identical full normalized
record sequences, event positions, joins and engine-operation RNG totals. All
operation and explicit sampler RNG deltas are zero in this workload. Full and
filtered streams retain equal shared values and IDs; privileged cast details
remain absent from filtered projections. Actual execution success joins the
selected action and observed stack entry; resolution/removal and bulk-clear IDs
join those same entries. Parent inputs pass the ordinary reader's input checks.
No outcome or learner-readiness claim is made for these controlled records.

The existing default boundary workload is rerun independently after the runner
extension: all 63 control/baseline/current cases and 1,398 complete instrumented
reports pass its existing validator. Default root sets remain unchanged. This
checks the shared runner/typed-adapter changes, not a new production optimization.

## Measured designated roots

The selected root set contains five collector indexes, plus an explicitly
consumer-retained first selected-action map after selection. Values below are
inclusive identity-deduplicated union bytes for that set on amd64 OpenJDK 21,
compressed object/class pointers, eight-byte alignment. The consumer root alone
reaches 1,184 bytes and must not be added to the union a second time.

| Actual stack depth | Stacked union | At first removal entry | After resolving all | After observation close |
| --- | ---: | ---: | ---: | ---: |
| 1 | 1,880 | 2,008 | 1,792 | 1,816 |
| 8 | 3,584 | 3,712 | 1,792 | 1,816 |
| 32 | 9,728 | 9,856 | 2,176 | 2,200 |

Stacked index counts are exactly depth entries in stackActions and abilityToStack,
with zero pending/completed entries. At first individual removal entry,
completedStacks contains one entry while the stack/ability indexes still have
depth entries. After resolution/clear, all designated logical counts are zero.
Closing observation with entries in flight clears those indexes while the
engine's own stack still contains depth entries. The retained immutable selected
payload remains readable and unchanged. Empty maps retain backing capacity and
can retain cached views; logical retirement does not mean zero reachable bytes,
JVM-exclusive ownership or immediate GC.

## Gap review and assignment

The first prototype registered its removal sampler after the collector and saw
already-cleared indexes. The independent validator rejected it. Registration now
precedes the collector's emission observer, without moving any existing engine
dispatch; both the actual run and the regression require a populated completion
interval. Preliminary rejected data/logs remain archived with receipts, separate
from accepted measurements. This was a probe defect, not an engine/card defect.

| Question | Assignment after review |
| --- | --- |
| Were stack/resolution identity roots actually populated and retired? | Closed for the declared depths and three exits, with real casts and physical joins. |
| Did the index adapter weaken detached JSON validation? | No. Only exact AiActionReference is admitted for INDEX traversal; raw application records remain unsupported in JSON. Both cases have executable checks. |
| Does close incorrectly clear engine state or mutate published payloads? | Closed for these cases; engine stack size and retained payload checks distinguish the lifetimes. |
| Are whole collector/tracker/recorder graphs now measured? | Open OPT-005 owner-inventory work; these remain designated index/payload roots. |
| Are target/search/provenance graphs, counter-pending paths, overlapping or all-player roots certified? | Open OPT-005 broader fixtures/lifetimes. This fixture uses untargeted spells, one casting player, no concurrent mutation and quiescent boundaries. |
| Are all-instant transient peaks or exclusive incremental heap established? | No; separate VM/protocol work remains. Layout/native/model-sharing limits from the first checkpoint still apply. |
| Is CPU/JIT/cross-host attribution resolved, or OPT-003 ordering selected? | No. Separate CPU attribution remains; ordering runtime changes stay deferred by measured priority. |

No unresolved defect was found within this increment's declared scope. The next
work is a separate measurement protocol/priority review of those broader scopes;
these boundary reports must not be relabeled as full-heap or exact-peak evidence.

Evidence: [checks/source freeze](assessments/OPT-005-stack-identities/checks.json),
[commands/classes](assessments/OPT-005-stack-identities/metadata.json),
[validation](assessments/OPT-005-stack-identities/validation.json),
[designated boundaries](assessments/OPT-005-stack-identities/selected-boundaries.json),
[all reports](assessments/OPT-005-stack-identities/measurements.json.gz), and
[physical file receipts](assessments/OPT-005-stack-identities/files.json).
