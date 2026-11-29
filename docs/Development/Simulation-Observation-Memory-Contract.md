# OPT-005: named memory roots and lifetime boundaries

The [matched CPU checkpoint](Simulation-Pipeline-Calibration-Assessment.md) is
delivered with continued CPU/JIT uncertainty. The next selected item is memory
measurement design. Existing getObjectSize graph samples, allocated-byte counters
and heap-pool high-water marks answer different questions. None currently
establishes exact peak transient capture retention.

This inventory selects a first implementable checkpoint: identity-deduplicated
reachable footprints at named boundaries, with shared roots and writer buffer
capacity reported explicitly. It changes no production code, trace field,
permission, cap, admission policy or lifetime. Implementation and measurement
will have their own commit and review. True all-instant transient peaks remain
open until a suitable VM-level protocol can account for intervening locals and
allocation/liveness; boundary sampling will not be renamed as that result.

## Source-owned root inventory

| Owner / inspected source | Relevant roots and aliases | Lifetime and measurement boundary |
| --- | --- | --- |
| [AiInputContext.Capture](../../forge-ai/src/main/java/forge/ai/AiInputContext.java) | JSON players/cards/bindings/omissions and envelope builders; currentCardRefs/cardIncarnations also contain live Card keys; chooser/state/suppliers lead into the engine | Build invocation. Separate JSON builders from engine-index containers. Never traverse the entire Capture object and charge the reachable Game as capture overhead. A freeze-return sample omits other live build locals. |
| [AiInputContext.State](../../forge-ai/src/main/java/forge/ai/AiInputContext.java), [AiInputAdmission](../../forge-ai/src/main/java/forge/ai/AiInputAdmission.java) | Remaining-work and ordinal AtomicLong cells, configuration/overflow receipt and disclosure owner | Original controller/Game ownership. Admission stores a counter and one overflow receipt, not a ticket history. Inclusive graphs can contain shared configuration/constants. Reading a lazy state getter must not create a state for the sampler. |
| [AiContextDisclosures](../../forge-ai/src/main/java/forge/ai/AiContextDisclosures.java) | facts, missing reasons and proofs; Proof deliberately holds a live Card plus timestamp/zone/epoch; owner holds Player/Game/subscription | At most 32 facts/proofs with bounded text under current constants. Prompt/stack/control/close transitions reset facts/proofs. Clearing logical contents need not shrink backing arrays. Snapshot lists and engine proof links are distinct from published detached JSON. |
| [AiDecisionEvent](../../forge-ai/src/main/java/forge/ai/AiDecisionEvent.java), [AiEntryLocation](../../forge-ai/src/main/java/forge/ai/AiEntryLocation.java) | Raw freeze source, validated result, entry receipt and enclosing event data; trusted children can be shared by identity | Sample first freeze separately from enclosing-event freeze. Published immutable values can outlive parent/controller retirement while a consumer retains them. Sharing is not stale engine-state caching. Unknown legacy Number paths require an explicit incomplete/unsupported graph result. |
| [AiDecisionRecorder](../../forge-ai/src/main/java/forge/ai/AiDecisionRecorder.java), [AiActionTracker](../../forge-ai/src/main/java/forge/ai/AiActionTracker.java) | Recorder data, bounded target/search material, selected identities/provenance, action attempts and live SpellAbility aliases | Parent/preparation/publication/action scopes. closeCapture seals accounting and closes admission; it does not clear the recorder's data. Tracker retirement clears attempts and closes its observer. Report designated index release separately from continued caller ownership of a recorder/event. |
| [SimulationTraceCollector](../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceCollector.java) | Current scoped record; unstartedActions, stackActions, completedStacks, abilityToStack, mulligan/accounting collections; Game/controller/participant links | Synchronous conversion/publication; longer-lived action/stack identities until matching transitions or executionFinished. Finalization clears designated identity collections and closes observations/accounting. Game/controller references are ownership fences, not newly allocated trace payload. |
| [SimulationTraceWriter](../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceWriter.java) | Current input record, BufferedWriter, OutputStreamWriter/encoder and selected char/byte buffer storage | write/flush/close scopes; one or two configured sinks. Record identity may be shared across full/filtered writes while buffers are separate. Recursive iterators, transient encoder wrappers, native resources and OS page cache are not all captured by an entry/exit sample. |

Source limits are inventory facts, not heap-size measurements. A reference to a
Card, Player, SpellAbility or Game does not mean that this observation feature
allocated that engine graph. Conversely, replacing a reference with a scalar ID
does not prove all owner/index storage has been released.

## Counting contract

For each sample, publish the named root set, boundary, profile/status, actual
producer/JDK/layout settings and traversal policy. Walk object identities and
sum Instrumentation.getObjectSize once per identity. Exclude static fields;
do not use equals/hashCode as identity, stringify objects to discover children,
or allocate collection views merely to inspect a target graph.

Report each root's inclusive reachable bytes, union bytes over the declared
roots, bytes shared by two or more roots counted once, and bytes reachable only
from one root **within that declared set**. Preserve root-membership counts so
objects shared by three roots are not miscounted by summing pair intersections.
An equal-valued copy and a shared object must remain distinguishable.

These are reachable-footprint measurements. They are not exclusive incremental
JVM retention: Strings/boxed constants may also be owned by the engine/model or
other consumers outside the declared roots. Report raw allocation and separate
heap-pool observations under their original scopes rather than subtracting one
from another to invent exclusive bytes.

Use explicit traversal families:

- **Detached JSON:** known payload containers/scalars and their storage. A live
  engine object is an error for this family. An unknown/subclassed Number is not
  evidence of immutable detachment; report incompleteness rather than following
  arbitrary application fields or snapshotting/reformatting the value.
- **Owned indexes/cells:** selected existing containers and counter/proof cells,
  with explicit engine-reference fences. Count owned container storage and
  excluded reference identities/edges; do not descend into engine referents.
- **Writer storage:** shallow selected writer/encoder objects and actual backing
  char/byte arrays, with identity deduplication. Record capacity versus logical
  occupancy separately. Do not traverse file-descriptor/cleaner/global-service
  chains as writer-owned payload. Native buffers/OS cache remain outside Java
  heap counts unless separately measured.

Unsupported/inaccessible fields, unclassified edges and traversal limits produce
an explicit incomplete sample with reason/counts; a partial graph is not an exact
or healthy smaller footprint. Required module opens belong only to the development
probe command. The sampler must not silently omit a field or weaken runtime
encapsulation/policy to produce a number.

## Selected first measurement and retirement checks

Run memory probes in separate JVMs from CPU timing. Use the accepted writer and
source-pinned before/after event classes with matching producer/probe receipts.
Start with the existing three real-capture fixtures and populated disclosures,
then keep captured/partial, unavailable and deliberate failure cases separate.
The first checkpoint samples:

1. Input freeze source/result and enclosing-event source/result, with root
   membership/alias counts; these extend the existing sampled payload boundary.
2. Event/collector record sharing and selected full/filtered writer buffer roots
   at quiescent before/after write/flush/close boundaries.
3. Selected already-created disclosure/index/counter contents before and after
   their documented close/retirement transitions.

Observe existing fields directly. Do not invoke lazy getters, disclosures.snapshot,
accounting.snapshot, toString or helpers that create/freeze additional target
objects as part of discovering roots. Do not synthesize states for disabled/copy
paths, replenish work or force an extra game event. Reentrant/concurrent rules
mutation is outside this first fixture scope; sampling needs known quiescent
points or the existing owner monitor, without reversing lock order.

The sampler's own root slots and identity sets hold strong references. Release
them in finally on success, publication/capture failure, sampling failure and
close. Any deliberate retained comparison roots belong to the development
fixture and must be declared. Logical index clearing is checked directly; GC or
WeakReference timing alone cannot prove retirement. A consumer-retained immutable
event must remain readable after retirement and must not be mistaken for a leak.

Regression tests must exercise identity aliases versus equal copies, three-way
sharing, cycles in implementation containers, engine fences, inaccessible/unknown
values, buffer alias/capacity accounting and sampler failure cleanup. Actual
fixtures must retain callback results/exceptions, source/accounting receipts,
permissions, represented inputs, event order and output health. No CPU benefit
may be inferred from an instrumented memory run.

## Decisions and remaining scope

This design completes the source/root inventory and selects the boundary-footprint
checkpoint. It does not deliver its implementation or an exact transient peak.
Full in-flight locals/iterators, intermediate allocation between sample points,
object liveness over time, native storage and cross-host/JVM layout calibration
remain OPT-005 work with explicit profiler/protocol requirements. Source bounds
and observed plateaus are useful evidence but are not proof of all-time peaks.

Precise CPU/JIT attribution remains under the separate matched-CPU review. Legacy
numeric acceptance follows its own compatibility design; this sampler must not
change it. OPT-003 runtime ordering remains deferred. Coverage policy, durable
history/control/domain completeness and a learning/training loop retain their
separate owners. All prospective measurement reports remain trainingReady=false.

## Delivered first checkpoint

The [boundary assessment](Simulation-Observation-Memory-Assessment.md) records
three isolated memory/control JVMs, 63 real-capture fixture cases, 1,398 complete
named graph reports, four Java check runs and 42 selected Python cases. It
preserves the first-copy/reuse tradeoff and explicitly assigns unmeasured owner,
workload and all-instant peak questions. Numeric compatibility is the next
separate design item; this result is not full closure of OPT-005.
