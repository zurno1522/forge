# Detached numeric telemetry: implementation and review

The [separate compatibility contract](Simulation-Numeric-Compatibility-Contract.md)
selects correctness hardening at the shared AI event freeze boundary. Mutable or
custom Number leaves now become private immutable numeric spellings before
publication. Finite exact standard numeric types keep their identity and wire
format. Invalid custom spellings and nonfinite Float/Double fail before an event
exists. No event key, schema, game ID, capture policy or ordering rule changes.

## Reproduction and implementation

Against the installed baseline event class, 34 of 35 new numeric cases fail and
one passes. Failures include published AtomicLong values changing after capture,
custom conversion running later, and invalid numeric JSON being accepted. The
pre-edit receipt pins the source, installed class and test source independently
of the later reactor rebuild. The before/after tests use the same source.

The new private final Number holds only a String, never the original Number or
its object graph. Full ASCII JSON-number validation preserves valid spelling
without rounding or normalizing negative zero, precision, exponent signs/case
or trailing zeros. The grammar is initialized only for custom sources. Each
ordinary source-tree occurrence is read once; already trusted trees reuse the
snapshot. Custom conversion exceptions retain their identity, and a non-String
map key still fails before its value is processed. Numeric error messages never
echo source text.

All three event constructors have mutation regressions. Tests also cover
standard scalar identity, custom and BigInteger/BigDecimal subclasses, invalid
spellings, nonfinite values, one-time conversion, ordinary Number conversions,
out-of-range exponent conversion and the actual physical UTF-8 writer. A real
recorder callback mutates its source after STARTED publication; the earlier
option stays fixed. Invalid option/selection metadata retains failure health
without rerunning a callback, altering its return or replacing its exception.

The existing legacy trust-denial test is updated explicitly: the original custom
leaf never earns trust, but its detached snapshot now allows container reuse.
The development memory walker recognizes only the exact private snapshot class
with AiDecisionEvent as its nest host. Raw custom numbers remain unsupported in
detached JSON graphs. An engine-owning custom source exercises the new path;
its published graph must be complete without traversing the engine owner.

## Validation

The selected reactor suite passes 240 Java cases with zero failures/skips,
including all 35 numeric cases, the existing container mutation matrix,
recorder/input/accounting/action-execution tests and writer/collector/run tests.
Six native heuristic games compare an isolated baseline event class against the
new event class while holding the rest of the producer fixed. Both damage/X and
four-player Doctor Who/Ur-Dragon normal pairs have equal complete normalized
event/input sequence hashes, event-index hashes and engine RNG state/counts.
Their RNG counts are 1,092 and 13,796 respectively. Both one-second-cutoff games
are TIMEOUT, remain censored and have zero outcome-eligible decisions. Full and
filtered exports agree; normal games preserve two/four pre-start shuffles.
These are compatibility games, not a new throughput or Monte Carlo benchmark.

The adapted memory tool also passes its four executable Java checks and all
63 fixture cases across control/baseline/current JVMs, with 1,398 complete
instrumented boundary reports. Physical inputs and complete normalized fixture
record sequences agree across the three runs. All 40 selected Python measurement
validator tests pass. This rerun verifies compatibility of the tool; it does not
replace the earlier measured memory assessment or claim an exact transient peak.

Evidence: [checks and source freeze](assessments/numeric-compatibility/checks.json),
[before source/class receipt](assessments/numeric-compatibility/before-source-freeze.json),
[native commands/classes](assessments/numeric-compatibility/native-metadata.json),
[native results](assessments/numeric-compatibility/native-results.json),
[physical file receipts](assessments/numeric-compatibility/native-files.json),
[memory validation](assessments/numeric-compatibility/memory-validation.json).
Compressed before/after TestNG XML, reactor logs, memory reports and Java check
logs are retained beside those receipts; raw native streams are archived
losslessly in the workspace with the recorded hashes.

## Compatibility and remaining gaps

This intentionally changes custom-number Java identity and concrete types.
Consumers must use Number or the exported JSON representation. Generic reflective
serializers may need a Number adapter for private subclasses; the compatibility
guarantee here is Forge's production trace encoder, not arbitrary third-party
reflection formats. The prior custom Number API never guaranteed such formats.
Standard integral conversion follows BigDecimal and can reject extreme exponents;
the original JSON spelling remains writable without that conversion.

| Review question | Assignment |
| --- | --- |
| Can the source mutate a published numeric value or retain its engine graph? | Closed by the snapshot boundary and mutation/graph regressions. |
| Do invalid numeric values silently produce malformed AI JSON? | Closed at AI event freezing; the generic raw writer retains its separate contract. |
| Can errors change callback execution or disappear from observation health? | Covered by original-callback and existing collector/run failure tests. |
| Are custom Number methods bounded or safe to execute? | Caller responsibility; this boundary is not a sandbox. One call per ordinary occurrence is explicit. |
| Are all source strings/containers safe or learning-ready? | Existing Unicode and bounded-capture contracts remain; cycles/concurrent source mutation and learner readiness are not added here. |
| Does this change improve performance? | No new speedup claim. Existing cost evidence is historical and source-pinned; further attribution belongs to OPT-005. |
| Are true transient peaks/full owner graphs now measured? | No; OPT-005 retains its explicitly broader root/lifetime scopes. |

This is a PR-003 branch observation compatibility/hardening candidate, not a
newly established upstream card or rules defect. No upstream PR is opened.
