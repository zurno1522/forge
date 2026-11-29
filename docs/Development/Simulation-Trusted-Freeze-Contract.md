# OPT-002: trusted detached container reuse

This records the original optimization contract and its historical numeric
compatibility limit. The later, separate [numeric compatibility contract](Simulation-Numeric-Compatibility-Contract.md)
supersedes that limit; its [implementation review](Simulation-Numeric-Compatibility-Assessment.md)
documents the explicit Java API change rather than attributing it to OPT-002.

The [post-encoder assessment](Simulation-String-Encoder-Assessment.md) selects
repeated freezing as the next allocation investigation. In the NUMBER pipeline,
context/event freezing allocate approximately 165/208 KB per operation in
MULTIPLAYER and 226/281 KB in CAPPED. These inclusive spans include useful first
copies and other entry/event work; those totals are not promised savings.

## Current boundary and selected representation

AiInputContext builds and freezes an input tree through
AiDecisionEvent.freezeMap. Decision, subordinate-choice and execution event
construction subsequently freezes enclosing trees again. Entry-location and
source/capture-accounting maps use the same boundary. The collector consumes
Map/List values; it does not require a concrete collection implementation.

Keep that boundary and the public Map/List event API. Introduce private final
Map/List implementations owned exclusively by AiDecisionEvent. A trusted
container is created only after copying its input container and recursively
validating/freezing every member. No original mutable map, list or engine object
may back a trusted container. Only these private implementations can bypass a
subsequent copy. Ordinary Collections.unmodifiableMap/List, Map.of/List.of,
caller marker interfaces and arbitrary Map/List implementations remain untrusted.
There is no caller-set flag, identity registry, weak/global cache, Game/controller
state, cross-capture memoization or new trace key.

Trust propagates in constant time from already trusted children and known
immutable scalars: null, String, Boolean and the exact Byte, Short, Integer, Long,
Float, Double, BigInteger and BigDecimal classes. Exact class checks matter:
Number is extensible and BigInteger/BigDecimal may be subclassed. All other
values remain rejected as before, except for the legacy Number behavior below.

## Compatibility and explicit legacy limit

Preserve insertion/list order, null values and currently accepted null String
keys, equals/hashCode/toString semantics, and unmodifiable Map/List APIs. Reuse
must not introduce an engine/ID ordering key or change numeric spelling, event
fields, source counts, schema, permissions, admission, cancellation or budgets.
All published views, entries, iterators and sublists remain unmodifiable.
Mutating default methods must reject even no-op attempts before invoking supplied
callbacks, matching the existing unmodifiable wrappers.

Today any Number is accepted by reference. That does **not** prove deep
immutability: AtomicLong or a custom Number can retain mutable state. Preserve
that pre-existing acceptance behavior in this optimization, but never mark a
container containing an unknown Number (including nested occurrences) as
trusted. Such containers retain ordinary defensive container copying on every
freeze. Do not snapshot/reformat/reject those numbers as an incidental speed
change. Strengthening this legacy numeric boundary needs its own compatibility
decision; this increment makes no all-Number detachment guarantee.

Unsupported Game/Card/etc. values, non-String keys, arrays and arbitrary Iterable
values keep their existing rejection behavior. Cyclic/concurrently mutated
caller trees gain no new support. Concrete implementation class names and Java
object serialization are not the JSON/Map/List wire contract.

## Acceptance gates before runtime enablement

First verify independent source and nested mutations cannot rewrite published
data, including unmodifiable views over mutable backing structures. Reject live
engine/unsupported objects even when hidden inside ordinary wrappers. Exercise
Map entries/views/default mutations, List iterators/sublists/default mutations,
empty/no-op attempts and callback non-invocation. Cover nested unknown/subclassed
Number trust denial and accepted known scalar/numeric/null values. Identity reuse
is supplementary evidence; it cannot replace mutation and published-value tests.

Compile the source-pinned old and candidate event classes independently, keeping
the accepted writer and all other producer classes identical. Before selecting
the candidate, measure first freeze and repeated enclosing-event freeze as
separate strata, including small/large trees and unknown-Number fallback. Then
repeat real collector/UTF-8 pipeline costs in opposite JVM orders, separating
healthy/unavailable/failure windows. Require lower attributable repeated-copy
allocation without changes to callback results, complete represented inputs,
work/source receipts or normalized record order. Report extra first-copy wrapper
allocation, inclusive phase scopes and JVM variability honestly.

Native ordinary full/filtered/order/RNG/timeout checks must compare the event
implementation alone. Existing context permission/hidden-world and event
publication/failure tests remain relevant. No new capture limits or schema are
authorized by this representation change. If the candidate fails compatibility
or does not earn its allocation/complexity cost, retain evidence and defer the
runtime change rather than presenting the prototype as delivered.

## Gap ownership and sequencing

This is a design increment; runtime remains unchanged. Implement/measure/review
OPT-002 separately. Unknown-Number hardening is an explicit later compatibility
question, not an assertion that legacy arbitrary numeric objects are immutable.
OPT-005 retains host calibration, exact transient heap, copied-controller costs
and broader workload distributions. OPT-003 runtime work remains deferred by the
post-encoder ranking; hidden-world canonical ordering retains its current rules.

## Delivered implementation

The [implementation assessment](Simulation-Trusted-Freeze-Assessment.md) records
63 focused/244 integration Java cases, 23 Python checks, source-pinned detached
and collector/UTF-8 costs, and six native compatibility runs. It accepts the
24–27% healthy pipeline allocation reduction with explicit first-copy and CPU
tradeoffs. The legacy arbitrary-Number limit, exact transient heap and host/JVM
calibration remain assigned; OPT-003 runtime work stays deferred by measurement.
