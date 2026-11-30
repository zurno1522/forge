# OPT-005: typed collector and accounting field measurement

This implements priority 1 of the [follow-up protocol](Simulation-Observation-Followup-Protocol.md).
The measurement root is an existing collector, with separately named existing
controller ledgers, caller participant map and configuration. Typed traversal
classifies every nonstatic field by exact declaring class, name and erased Java
type. New, missing, retyped or unclassified fields invalidate exact totals.

Count owner headers, primitive storage, approved child containers/scalars and
existing counter arrays by identity. Borrowed storage remains inclusive and
explicit; matching controller/collector references must be shared in one union.
Game/controller/LobbyPlayer referents are engine fences. Writer objects and their
buffers retain separate existing measurements. Subscriptions and failures are
named opaque fences: their closures, stack traces and native/service graphs are
excluded, not silently treated as zero-sized complete owner heaps. This is a
typed, fenced reachable footprint, not JVM-exclusive allocation or an all-instant
peak. No production code may depend on the adapter.

Different edge families must validate independently. An object visited through
an index edge must not bypass stricter JSON validation when reached again through
a JSON field. Count its bytes once while checking each traversal family. Unknown
raw Number/application values retain the earlier rejection rules.

Use two/four-player controlled fixtures and normal, exhausted, failed capture,
failed writer, failed callback, disabled and copied paths. Inspect raw existing
fields without snapshot() proxy allocation or lazy state creation. Sample before
callbacks, active pending selection and retirement. Check callback-once/results,
original failures, logical retirement and still-readable immutable publication.
Closed source ledgers may remain reachable for final accounting; do not infer a
leak merely because a deliberately retained collector still references them.

Run source-pinned sequential instrumentation-off/on controls. Require unchanged
physical event/AI data, ordering, full/filtered shared fields and engine RNG.
Require complete reconciled reports for supported fixtures, explicit incomplete
reports for adapter/schema/fence failures, no sampler roots after scope closure,
and no state synthesized on disabled/copied paths. Keep the default boundary and
stack-identity workload contracts intact and validate them after shared walker
changes. Document measured bytes, fences, limitations and the gap review in the
separate implementation commit.

Recorder/attempt/target/search/provenance holders and their wider lifetimes belong
to priority 2, with their own typed adapter extension and fixtures. CPU/JIT and
cross-host/peak work stay separate; no speedup or learning-readiness claim follows
from this checkpoint.

The [implementation and gap review](Simulation-Collector-Owner-Memory-Assessment.md)
delivers this typed collector/accounting scope with real shared-source and
retirement evidence. The other owner/lifetime scopes remain separate work.
