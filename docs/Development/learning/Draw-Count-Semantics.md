# F2-E2-T2: Draw-count semantics and applicability audit

**Status: Complete (scoped), revised request-only design.** The
[scope decision](Draw-Count-Request-Scope-Decision.md) explicitly replaces the
earlier restricted-population requirement. Its absence-of-replacements claim
was not proved and is no longer part of this initial contract. Parent:
[F2-E2](Feature-2-Training-Contract.md#f2-e2-received-constraints-and-effect-semantics).
Source baseline: `060704e0cc9` (runtime unchanged from `b805d0a001e`).
The source audit below explains the original blocker. The scope decision is the
current authority for caller/binding eligibility: requested count plus declared
partial observation, without complete-effect or strategic-sufficiency claims.
Runtime capture/validation remain unimplemented. [Permitted inputs](Draw-Count-Input-Contract.md)
retain their current visibility and missingness rules.

## What the native caller proves

[DrawEffect.resolve](../../../forge-game/src/main/java/forge/game/ability/effects/DrawEffect.java)
has this order for each unique affected player still in the game:

1. Calculate the native draw amount and multiply by the target multiplicity.
2. For optional/up-to draws, invoke that player's native confirmation. A declined
   confirmation skips the player and supplies no numeric choice.
3. For up-to draws, call
   [StaticAbilityCantDraw.canDrawAmount](../../../forge-game/src/main/java/forge/game/staticability/StaticAbilityCantDraw.java).
4. Skip a nonpositive amount. Otherwise call that player's numeric controller
   with exactly minimum zero and the adjusted positive maximum.
5. Pass the returned integer into `drawCards`; optionally reveal/remember the
   returned cards. Follow-on abilities may resolve outside this method.

The action is a **requested draw count**, with unit cards and affected player
equal to the controller's chooser. It is neither mana X, a bid, counters, an
amount of life, a target ordinal, nor the number eventually drawn. The source
controller/activator may be a different player. “Self” refers to the drawer,
not ownership of the source spell/trigger.

`minimum=0`, `maximum>0`, signed native-int request, AFTER_NATIVE_CONFIRMATION
and AFTER_NATIVE_DRAW_LIMIT are proposed typed facts of this call site. These
names describe a future witness, not new emitted fields. A generic range from
the controller cannot prove the call site: equal 0..3 requests also occur for
other effects. Neither an API/name/title nor a later CardsDrawn event is proof.

The upper bound is the native request domain, not library availability or a
guarantee of possible outcome counts. Keep the native arithmetic/result as
received; observation must not expand, clamp or recalculate it. The native
controller's out-of-range return remains diagnostic, never a repaired label.

[DrawAi.confirmAction](../../../forge-ai/src/main/java/forge/ai/ability/DrawAi.java)
currently considers library size and Laboratory Maniac before reaching this
callback. Therefore reaching the selector is already conditioned on a heuristic
choice. Observed numeric rows cannot measure all draw opportunities or train
the omitted confirmation decision. No inverse-propensity claim is justified.

## Resolution association

[MagicStack.resolveStack](../../../forge-game/src/main/java/forge/game/zone/MagicStack.java)
keeps the current stack ability until resolution finishes.
[AbilityUtils.resolve](../../../forge-game/src/main/java/forge/game/ability/AbilityUtils.java)
can resolve subabilities, and
[WrappedAbility.resolve](../../../forge-game/src/main/java/forge/game/trigger/WrappedAbility.java)
executes its wrapped ability through `playSpellAbilityNoStack`. Consequently a
DrawEffect's ability need not be the same Java object as the recorded resolving
root. The existing root-only stack view and equal source/ability IDs cannot
certify the whole relation or a fresh atomic operation.

Required future binding: same active game and exact executing ability/affected
player at the native call, proved by an explicit caller-to-controller witness,
with one current entry/lifetime. Native wrapper/subability execution does not
require equality with the public resolving root or a complete graph model.
Unknown caller identity, stale/foreign objects and copied/planning requests
remain unsupported. Current root stack context keeps its existing limited
meaning. No historical association or main-phase parent is invented.

The witness must originate at the native DrawEffect seam and travel explicitly
to the existing recorder. A later implementation must choose its typed carrier/
controller API design under F2-E3-T2, preserve original controller dispatch and
non-AI behavior, and avoid ambient global state or a new ID registry. The engine
must not depend on AI implementation classes. Original callbacks, confirmation,
rule calculations and event publication run once in their original order.

## Why the earlier exclusion was not certified

[Player.drawCards / doDraw](../../../forge-game/src/main/java/forge/game/player/Player.java)
apply batch DrawCards and per-card Draw replacements after number selection.
They can produce fewer/different cards, trigger more choices, or change game
loss behavior. Current card presentations omit complete abilities/keywords and
the active effect graph. CAPTURED does not assert absence of such effects.

[ReplacementHandler.getReplacementList](../../../forge-game/src/main/java/forge/game/replacement/ReplacementHandler.java)
visits engine cards/effects and checks their conditions. Calling it for an
observation would inspect a different, broader scope than the permitted view;
it is not an authorized public-information query. Do not evaluate replacements
or peek at library/hand identities to decide whether to offer policy control.
A hidden-dependent AVAILABLE/UNSUPPORTED flag or fallback is itself a leak.

The proposed restriction “no custom replacements/linked payoffs” therefore has
no proved permission-safe general-runtime predicate today. Likewise source name,
an unmodified printed card file, empty root targets or no recorded omissions
cannot prove an unchanged live ability graph. Classifying all unknowns as
supported would silently weaken the agreed initial scope. Classifying unknowns
as unsupported is truthful, but establishes no useful positive population.

This was a missing proof for the earlier stronger profile, not a demonstrated
bug in V29's partial observations or Forge's replacement engine. The revised
request-only contract does not need absence of replacements to state what the
current native numeric request means. It does not add a replacement query.

## Source candidates and historical restrictions

The last column below records the earlier restricted proposal's findings.
These are historical exclusions, superseded by the
[current request-only cases](Draw-Count-Request-Scope-Decision.md#evidence-and-positivenegative-specifications).
Multiple/linked/history-derived native requests can now be in the design scope
one current callback at a time, without certifying the outer operation/history.

A bounded literal-card scan at this revision finds **nine Draw/Upto lines in
eight card files**. This is neither every generated/native draw path nor a
runtime invocation/eligibility count. The inspected receipt is
[source-inventory.json](../assessments/F2-E2-T2/source-inventory.json).

| Source | Relevance and unresolved scope |
| --- | --- |
| [Indentured Djinn](../../../forge-gui/res/cardsfolder/i/indentured_djinn.txt) | Direct draw trigger for Player.Other. A duel provides a one-recipient candidate; multiplayer does not automatically satisfy the proposed restriction. Native wrapper/public-semantic proof is still required. |
| [Shah of Naar Isle](../../../forge-gui/res/cardsfolder/s/shah_of_naar_isle.txt) | Direct draw trigger after echo payment; duel candidate, not evidence that payment itself belongs to this policy. Same wrapper/applicability gaps. |
| [Arcane Denial](../../../forge-gui/res/cardsfolder/a/arcane_denial.txt) | Delayed remembered recipient; current public card/name does not prove its historical player/operation associations. Excluded until that history is supported. |
| [Trade Secrets](../../../forge-gui/res/cardsfolder/t/trade_secrets.txt) | Two literal up-to draw lines within linked/repeated choices. A simple range is insufficient for the initial restricted scope. |
| [Truce](../../../forge-gui/res/cardsfolder/t/truce.txt) / [Temporary Truce](../../../forge-gui/res/cardsfolder/t/temporary_truce.txt) | Remembered draw results and life-gain follow-ups; same bounds as simpler requests but different consequences. Initially excluded. |
| [Diminishing Returns](../../../forge-gui/res/cardsfolder/d/diminishing_returns.txt) | Chained operation/multiple players. No automatic supported allocation or inherited history. |
| [Fatal Lore](../../../forge-gui/res/cardsfolder/f/fatal_lore.txt) | Choice-dependent draw subability/ChoosingPlayer role. Do not infer the relation from source identity. |

Djinn/Shah show concrete candidate seams to test a future applicability proposal;
they are **not certified examples or a selected deck/benchmark corpus**. No game
or positive-population claim is made from this scan.

## Acceptance cases and blocker resolution

| Case | Required semantic decision |
| --- | --- |
| Draw 0..3 after confirmation, proved direct native witness | Request count semantics established; input/return/lifecycle and implemented capability gates still apply. No absence-of-replacements proof. |
| Counter/vote/life callback with the same 0..3 bounds | Reject draw family; numeric values alone cannot identify units or effect. |
| Source controlled by opponent, chooser is affected drawer | Preserve actual drawer role; do not relabel it as the activator. |
| Multi-recipient or dependent follow-on effect | Each current native callback can satisfy the revised request contract; no complete outer-operation semantics/history is inferred. |
| Wrapper/root mismatch | Require exact native request binding, not identity equality with the root or a name/ID inference. |
| Replacement changes actual result | Retain requested count as request evidence; do not call it actual draws or an optimal action. Do not use future result to certify earlier applicability. |
| Hidden worlds differ only in private effects | Same support decision for the same permitted inputs; no hidden replacement query for gating. |
| Declined confirmation / adjusted maximum ≤0 | No numeric example; zero is a result only when the numeric callback actually returns it. |

F2-E2-T2 is now **Complete (scoped), revised design**, under the explicit
[route comparison and scope decision](Draw-Count-Request-Scope-Decision.md).
It resolves the blocker by choosing a different guarantee, not by claiming the
restricted predicate was proved. Native source cases establish concrete request
semantics; runtime positive examples and competitive usefulness remain unproved.
F2-E3-T2 still needs interface/version design and selected implementation.

## Review and evidence

Reviewed call order, confirmation conditioning, limits, role identity,
root/wrapper lifetime, actual draw replacements, literal source candidates and
equal-number/different-effect counterexamples. The review corrected the tempting
assumptions that root identity always equals the callback ability and that
absence of represented replacement text proves absence of replacements.

Validation is source/hash inventory and documentation link/ID/whitespace review.
No runtime code, new unit test, full game, benchmark, schema or readiness flag
changes. Native event/RNG ordering, including pre-start shuffles, remains a
future implementation acceptance condition. The earlier blocker and restricted
scope remain preserved in the prior commit and pinned source inventory; no
historical certification is backfilled. F2-E1-T3 owns hand-limit capture;
F2-E3-T2 owns typed domain/current-request binding; F2-E4-T2 owns the reconciled
eligibility/version design. The scope decision records the weaker guarantees
and remaining implementation/learning gates.
