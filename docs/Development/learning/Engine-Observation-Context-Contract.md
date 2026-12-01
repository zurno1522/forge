# F1-E4-T5-ST1: shared typed transient engine observation context

**Complete (scoped), design only.** Parent F1-E4-T5, an extension beyond the
completed historical F1 integrity scope. Source baseline `84dff6d6be3`;
[receipt](../assessments/F1-E4-T5/context-sources.json). Discovered during
F3-E4-T1-ST2; prioritized before continuing that design. ST2 now implements the API under this revised design; [validation](../assessments/F1-E4-T5/validation.json).
This revises the combat-only method names in F3-E2-T1-ST4 before implementation.

## Contribution and chosen boundary

Combat and mulligan both need explicit engine continuation/emission witnesses.
Adding another observer method/Game entry per family makes Game's API a growing
family catalog. Select one engine-owned, typed transient context boundary shared
by these designs; preserve family-specific payloads and independent strict wire
schemas. Do not replace it with arbitrary maps, callbacks, serialized ID lookup,
ambient ThreadLocal requests, a retained context registry or an AI dependency.

Select EngineObservationContext as a **method-free engine-owned marker interface**
in forge.game.event. Each implemented family owns its sealed/final variant set.
The shared seam does not import family classes or require future family stubs
to compile. Family adapters match only their exact known variants under declared
capability/original-owner gates; an unknown marker implementation is ignored as
unsupported metadata, never silently interpreted as a known family. Game only
forwards the borrowed context; it does not inspect it or choose rules behavior.

This ST3 review repair replaces ST1's initially proposed sealed root: a root
permitting undeveloped sealed families would prevent the seam from compiling in
its own prerequisite commit. No dummy family or arbitrary-map variant is added.
Known family variants retain actual engine references/scalars without validation,
getters, traversal or copying in constructors. There is no generic result/policy
command or return value supplied to rules code.

Keep EventEmissionObserver a functional interface with capture(Event) as its
sole abstract method. Add only:

```java
default void capture(Event event, EngineObservationContext context) {
    capture(event);
}
default void captureObservation(EngineObservationContext context) { }
```

Game.fireEvent(Event, EngineObservationContext) invokes contextual capture
synchronously, then posts the original Event once at its original point. Plain
fireEvent(Event) continues to invoke plain capture(Event), including existing
custom observers. A null context on the additive event overload takes the plain
path, never a second dispatch or a guessed context. Game.observeEngine(context)
invokes only captureObservation, with no EventBus post; null context is a no-op.
Never call the legacy observer with null/fake Event to express a context-only
fact. No new locks/waits, rule event, event reorder or UI bus protocol.

Both observer paths reuse the existing RuntimeException failure retention,
observer removal/close and suppressed-close-error behavior. Preserve existing
Error propagation and registration/close race semantics rather than claiming
that an added method makes callbacks atomic with shutdown. Family recorders
retain their own open/current-owner/publication fences. Actual native code never
reads a capture result to choose a play, redraw, pay or repair game state.

## Lifetimes and adapter obligations

Contexts are synchronous borrowed references. Never store them on GameEvent,
AiChoiceEvent, AiDecisionEvent, EventBus payloads, JSON, async closures, Futures
or cross-game maps. Existing declaration/starting-hand events deliberately hold
views; they must keep that ownership contract. A native caller may retain its
own request locally through its actual engine operation, releasing on close;
that is not an observer subscription/root registry.

Adapters match exact request identity and original current controller before
optional work. Resolve/freeze bounded detached data before taking collector
monitors; retain current tracker→collector lock direction. No traversal/emission
inside worker Combat locks. Context capture cannot call Game.fireEvent recursively.
A collector can write a prepared detached observation value through its existing
writer path without reposting it to Game/EventBus.

Always capture the original rules event once even when extra metadata is invalid
or unsupported. Isolate optional projection failures into unavailable evidence
and visible observation health; do not lose that event just because its new
association failed. For same-emission evidence, serialize the existing engine
record first when enabled, then diagnostic evidence; decision-only output gets
the same detached diagnostic data without requiring that raw engine event.
Full/filtered eventIndex values are not inferred association tokens.

Close/retirement releases pending request refs without new engine getters or
late snapshots. Prepared/claimed publication, observer return and actual writer
receipt remain separate. Late/unmatched/closed context is unavailable, never
matched to the latest same-valued request or repaired by card-ID coincidence.

## Acceptance and owned implementation

F1-E4-T5-ST2 owns this shared seam's implementation and actual Game/observer unit
regressions: plain/custom/default contextual dispatch exactly once; context-only
noop/null context; original event identity/subsequence/EventBus delivery;
independent observer failure/removal/close with visible health and preserved
native exception; async payload contains no context; copy/close/current lifecycle
behavior. Exercise the actual Game module rather than testing record constants.
Source-only ST1 needs link/contract/source checks, not a runtime test.

F3-E2-T2 owns combat request/controller ingress and depends on the shared seam;
its former duplicate observer implementation is now a dependency, not another
primary owner. F3-E4's lifetime/result contracts own mulligan variants, not
changes to the shared failure protocol. Each family still needs its own frame,
actor, stage, bound, version and consumer acceptance. This shared API grants no
model knowledge, application authority, full history or training readiness.

## Gap review

Reviewed actual Game.fireEvent/observe/close behavior and current view-only
GameEvent payloads. The combat-only hook naming is corrected in the earlier
contracts now; this is a design repair, not a claim of an existing engine bug.
Source hashes/links/hierarchy/whitespace checked. F1-E4-T5-ST2 is now Complete (scoped) under the revised marker contract.
The design itself claims no runtime test/game; the separate implementation
[receipt](../assessments/F1-E4-T5/validation.json) records its 128 passing cases.
No new family capability is activated. Resume F3-E4-T1-ST2 with this shared dependency.


## ST3 review repair: independently compilable shared seam

**F1-E4-T5-ST3 — Complete (scoped), design repair before ST2.** The original
sealed-root proposal required concrete family types before their separately
ordered implementation tasks. Use a method-free marker root with independently
closed family variants instead. Unknown marker implementations preserve original
event dispatch and grant no known-family authority. This removes a dependency
cycle without a new registry, speculative family stubs or Game family switches.
ST2 tests this forwarding/unknown-metadata behavior on actual Game/observer
paths. Source is unchanged; links/IDs/whitespace checked, no runtime test claimed
for this design repair. Runtime implementation is selected next by the latest
continued-list instruction and its execution-plan record.


## ST2 implementation and acceptance review

Implemented method-free EngineObservationContext, backward-compatible default
observer methods, contextual fireEvent and context-only observeEngine. Shared
RuntimeException failure isolation retains the first health failure, removes/
closes the failing observer and preserves suppressed close failure behavior;
existing Error propagation is unchanged. Plain healthy dispatch remains its
original route; no context field/registry, new engine rule caller or data version.

11 real Game unit cases cover default/custom/plain/null dispatch, exact original
object/order, failure/close and Error identity, subscription/retirement, instance
isolation and delayed bus delivery without context. Review found real trace
shuffle/start integration only exercised plain emission; expanded that existing
case for contextual and context-only paths. Final targeted reactor run passes
128 cases, zero failures/errors/skips, including actual pre-start shuffle order,
collector failures, startup cancellation and publication/retirement. This is not
a full-reactor or full-game performance claim. Evidence/source/log hashes:
[validation](../assessments/F1-E4-T5/validation.json).

No remaining shared-seam defect was established. Family contexts/ingress,
identity guards, capture/serialization and future input permissions remain the
owned F3/F2 tasks; this API cannot by itself certify them or activate recording.
