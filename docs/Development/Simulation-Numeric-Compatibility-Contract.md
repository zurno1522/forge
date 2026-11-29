# Detached numeric telemetry contract

Baseline: `7e801a0d102`. This separate compatibility decision follows the
[trusted-container increment](Simulation-Trusted-Freeze-Contract.md) and
[boundary-memory review](Simulation-Observation-Memory-Assessment.md).
It hardens observation publication; it changes no game rules or AI evaluation.

## Audit and defect

`AiDecisionEvent.freezeMap` is shared by decision, choice and action-execution
events, input contexts, entry locations and accounting snapshots. It currently
copies ordinary containers but accepts every `Number` by reference. Unknown
numbers prevent trusted reuse, yet copying their enclosing containers still
retains the original numeric object. An `AtomicLong` can therefore change an
already published decision, or a custom number can retain an engine object.
`SimulationTraceWriter.appendJson` reads `Number.toString()` later, so subscriber
order or later mutations can change the wire value. Nonfinite Float/Double and
arbitrary custom spellings can also produce invalid JSON.

The audited recorder paths publish primitive integral IDs, bounds, counters and
durations, not their AtomicLong/AtomicReference owner cells. The Monte Carlo
summary in `AiDecisionRecorder` publishes reason, boolean, int counts and a long
duration from `FlatMonteCarloPicker.Result`; it does not publish rollout scores.
This source audit is not a guarantee about future callers of the public events.

## Selected behavior

Keep exact Byte, Short, Integer, Long, BigInteger and BigDecimal instances and
finite exact Float/Double instances. Their types, identities and numeric wire
spellings remain unchanged. Reject nonfinite Float/Double at construction.

For any other Number, including subclasses of BigInteger/BigDecimal, call
`toString()` once per occurrence in an ordinary source tree. Require the JSON
number grammar `-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?`, using ASCII
digits and a full match. Store only that immutable string in a private final
Number. Its wire spelling is preserved exactly, including negative zero,
precision, trailing zeros, exponent case/sign and very large exponents. No
rounding or double conversion is permitted during capture. The owned snapshot
and its containers may then receive the same private trust as other validated
leaves. Refreezing a trusted tree must not call the source number again.

Null, whitespace, leading plus, leading zeros, hexadecimal, NaN, infinities and
JSON injection spellings fail with IllegalArgumentException before an event
exists. Exceptions thrown by the source's own `toString()` propagate unchanged
to the existing capture/publication error boundary. Do not include the spelling
in errors: it may contain private or arbitrarily large text. Retain the current
map-key validation order. Do not reinterpret telemetry construction failure as
successful publication or change callback execution/error handling.

## Compatibility and migration

This deliberately changes the Java object contract for custom/mutable numbers:
the published leaf is no longer the original type or identity. Consumers should
read Number or exported JSON, not cast to AtomicLong or a caller-defined class.
Custom conversion methods cease to be authoritative; the captured JSON spelling
defines the value. Standard int/long conversion uses BigDecimal's truncation and
range behavior; float/double conversion uses the JDK parsers. Valid JSON with an
exponent outside BigDecimal's supported scale can still be written losslessly,
but int/long conversion may throw NumberFormatException. This is a wire snapshot,
not an unbounded arithmetic implementation. Separate snapshots do not promise
cross-type numeric equals/hashCode semantics. No schema field or version changes:
valid existing producer values have the same wire representation.

Rejecting formerly accepted invalid spellings moves failure earlier. The generic
trace writer also handles non-AI engine records and keeps its separate input
contract; this item guarantees numeric detachment/validation at the AI freeze
boundary, not validation of every possible raw writer input. Arbitrary source
Number methods can still block or allocate during their one capture call; this
item is not a sandbox for hostile producer code. Cyclic source containers and
malformed source strings remain outside this numeric increment.

## Acceptance and gap ownership

Demonstrate the mutable-leaf failure against the pinned baseline before editing
production. Test nested mutation, all known scalar types, custom/subclass inputs,
exact wire spelling, one-time conversion, invalid values, original exceptions,
key-error precedence and all three event constructors. Exercise the real UTF-8
writer after mutating the source. Keep existing mutation and publication/failure
suites. Compare native heuristic output, RNG, event order including pre-start
shuffles, filtered/full parity and censored timeout reporting against the old
event class. Do not require identical wall-clock-cutoff game prefixes.

Adapt the development memory walker for the exact private snapshot type only;
unknown raw Number objects must remain unsupported in detached-JSON graphs.
Validate that the new snapshot has no edge to its source object. Memory numbers
already collected for ordinary producers remain historical, source-pinned
measurements; do not rewrite them as results for the changed implementation.
No speedup is claimed. Any new numeric performance investigation belongs to
OPT-005. The implementation and its review have a separate commit.
