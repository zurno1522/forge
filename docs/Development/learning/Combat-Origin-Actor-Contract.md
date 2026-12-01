# F3-E2-T1-ST1: combat origin, actor and source-free choice contract

**Complete (scoped), design only.** Parent: F3-E2-T1. Source baseline:
`b1316536c65`; [receipt](../assessments/F3-E2-T1/origin-sources.json).
The [combat inventory](Combat-Boundary-Inventory.md) establishes reused callers,
mutations and bypasses; [shared requirements](Coverage-Shared-Boundary-Requirements.md)
explain why a spell source cannot be fabricated. No API/schema is implemented by
this document. ST2 assignment/commit, ST3 ordering/allocation and ST4 exact wire/budget
consolidation are distinct follow-on owners.

## Selected first ingress and roles

The initial declaration scope is actual phase-driven own attack/block requests
for the current original native AI controller in ordinary Constructed/Commander
nonteam games. It can include multiple opponents/defenders; it does not grant
extra hidden knowledge or claim complete legal-assignment coverage. Other formats,
shared/delegated control, prediction, copies and effect-resolution reuse stay
explicitly unsupported until their own contracts are approved.

The chooser is the controller's player. The subject is the received attacker or
defender. The turn player is a separate entry-clock role. Initial input permission
requires chooser==subject, original/current receiver ownership, same game, actual
active Combat and the declared engine origin. A player's isAI flag, turn position,
method name or visible card cannot replace those checks. Banding/opponent-assigned
damage and other delegated roles are not silently included by this declaration
scope; ST3 defines allocation separately.

## Additive engine carrier and virtual compatibility

Select an engine-owned final `CombatDeclarationRequest` in forge-game, holding
only `Origin`, actual chooser, subject and received Combat references. The initial
enum distinguishes PHASE_ATTACK_DECLARATION and PHASE_BLOCK_DECLARATION. It
retains arguments without validation, rule probing, getters or collections at
construction; published data contains detached values, never these references.

Use distinctly named additive controller entries, following the already validated
NumberChoiceContext compatibility pattern:

```java
public void declareAttackersWithContext(Player attacker, Combat combat,
        CombatDeclarationRequest request) {
    declareAttackers(attacker, combat);
}
public void declareBlockersWithContext(Player defender, Combat combat,
        CombatDeclarationRequest request) {
    declareBlockers(defender, combat);
}
```

PhaseHandler constructs the carrier at its actual declaration call sites, using
its resolved declarer and subject. It calls the contextual method once at the
same original point; costs, tapping, triggers, native retry and committed events
stay in their existing order. Camouflage and prediction keep their original
plain calls and do not acquire a phase-origin witness.

Base/non-AI/default behavior delegates to the original virtual method once.
The exact native PlayerControllerAi shares its original implementation through
one private native helper and one observation boundary. Unknown subclasses retain
the original virtual override through a plain-method fallback, with typed capture
unsupported. Do not wrap contextual plus plain entry and record twice. Do not
intercept AiAttackController/AiBlockController helpers globally.

Initial validation checks actual receiver ownership before extra context work,
identity agreement with the received chooser/subject/Combat, same original game,
recording/copy/close gates and audited phase origin. Active Combat is established
via the chooser game's actual combat, not a nonexistent Combat.getGame API.
Cross-game/reused/mismatched/null/unknown metadata never changes the native call,
return/exception or mutation. Typed request proof and permitted observation stay
distinct; unsupported perspective/origin cannot supply a model view or fabricated
source. Off/copied/closed paths do no new capture work.

The carrier is synchronous received-context evidence, not a cryptographic origin
certificate or asynchronous action/freshness token. ST2 owns any explicit engine
attempt/commit witness that must outlive the controller callback; this carrier
alone does not prove later commitment. No ambient ThreadLocal request lookup or
new global registry is introduced by the design.

## Source-free wire: choose a declared V2 container, preserve V1

Select a new standalone choice capability/version rather than weakening schema 1:
new producers declare `choiceEventSchemaVersion:2`; supported readers accept
legacy schema-1 choices plus explicitly defined schema-2 families in those runs.
Existing V1 formats/fields/required spell IDs and lifecycle meanings remain exact.
Old consumers must refuse the declared unsupported V2 capability. Recheck that
allocation before implementation; do not reuse a version consumed by another change.

Schema-2 source-free family records share real choice/run/game identity, actual
chooser and subject/origin, start/terminal status and independently captured entry.
They do **not** fabricate or populate abilityId, sourceId, candidate/assessment
or main-phase action links. Their exact field set omits inapplicable spell-only
fields; null, absence and unsupported origin must have declared meanings rather
than a universal optional-field bag. A live parent choice may be linked only when
it actually exists; controller return and a later engine declaration are not a
fabricated open parent. ST2/ST3 define result/association semantics; ST4 finishes exact wire/row
shapes and bounds before implementation. New generic exported rows/manifest must declare their supported
container version; old rows retain old bytes and cannot silently acquire keys.

Alternative rejected for the first implementation: a parallel operation event/
artifact with an independent lifecycle/ID registry. It duplicates capture/closure
machinery and can be silently ignored by older full-trace readers unless their
known capability is changed anyway. Reuse the detached AiChoiceEvent transport
and bounded lifecycle/failure primitives, with strict per-family V2 validation;
this does not require rewriting every legacy numeric/target callback.

No observation-profile number or new model field is allocated here. Existing
own/public fields can only be reused at explicitly audited entries. V31 hand-limit
permission remains native-draw-specific; combat diagnostics are not a certified
F2 training tuple. Any new combat inputs need their own subsequent permission,
budget and version contract. General trainingReady remains false.

## Ownership, coupling and failure requirements

Keep origin metadata in the engine layer and observation implementation in AI/
trace code; no forge-game dependency on AI classes. The internal shared lifecycle
may be factored only where needed for the new source-free path; preserve legacy
admission, failure and exact-return behavior with actual-module tests. Publish
only detached bounded values; engine Game/Player/Combat references must not escape
into retained payloads. No persistent DB, retained cross-game registry or lookup
that grants future policy authority from an old recorded ID.

Reuse original-controller input ownership and fixed capture allowances. Missing
source identity is legitimate for this family, distinct from failure to resolve
a required actor/subject. Source accounting covers declared original typed-entry
calls; plain effect/helper paths and unknown subclass overrides do not become
zero unobserved work. Context admission, captured input, publication and collector
receipt retain separate meanings. Source-free capture failure remains visible
without triggering another native callback, changing deadlines or a smart-policy
fallback. Close/retirement must prevent late snapshots/publication.

## Design acceptance and gap review

Meaningful future tests must run actual engine/controller/consumer paths for:
base and custom virtual dispatch; one native mutation/callback; original/subclass/
foreign receiver; absent/cross-game/mismatched context; own/delegated/team roles;
active versus predicted/copied/effect Combat; disabled/closed/hidden or unavailable
inputs; native exception and expiry; source-free exact V2 shapes and V1 bytes;
new capability refusal by an old reader; detached data and bounded retirement.
No tests are added for this documentation-only task.

Reviewed engine call sites, native/helper ownership, current non-null-source
assumptions and serializer/reader capability checks. Local links/IDs/source hashes
and whitespace pass. No remaining ST1 origin/actor design defect was established.
ST2 still owns assignment/attempt/cost/repair/commit lifetime and exact associations;
ST3 owns order/insertion/damage algebra. Their unresolved details are not claimed
implemented or implied by a new envelope. The parent combat design and any
recording implementation remain incomplete until those contracts are settled.
