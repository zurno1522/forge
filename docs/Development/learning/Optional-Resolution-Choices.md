# Optional choices during resolution

**F1-E2-T1-ST1 · Architecture decision · Design only**

Use one operation for each opportunity presented to one player during
resolution. An effect supplies the facts it already has. The shared
recorder handles identity, observation lifetime, visibility and delivery.
The first adapter covers optional permanent sacrifice. A new effect
can reuse the operation without adopting sacrifice rules or paying for
an extra decision pass.

## Why one operation per player

In the [Isshin comparison](Commander-Corpus-and-Rotation.md#isshin-matchup-check),
rotation 2, the Doctor player lost eight life at event 6241. Rechecked
the original trace against the [receipt](../assessments/F4-E2-T1/clash-isshin-comparison.json).
On resolving ability 3450, events 6237 and 6239 belong to player 1's
payment. Player 2 sustained the loss. There is no recorded offer or
answer for player 2. The four earlier resolutions of the same card
are separate opportunities too.

[Fandaniel](../../../forge-gui/res/cardsfolder/f/fandaniel_telophoroi_ascian.txt)
asks several opponents. [Braids](../../../forge-gui/res/cardsfolder/b/braids_arisen_nightmare.txt)
first asks the controller, then can repeat another request for each
opponent. A source, stack entry or ability ID alone cannot identify a
particular choice. Use the existing game and choice ID for each operation.
Keep the affected player, actual chooser and ability activator distinct.
Reuse an established parent, resolving ability, decision or action link
only where the existing recorder can prove it. Preserve absent links.
Do not introduce a second sequence, global map or event-order join.

## Responsibilities

| Owner | Responsibility |
| --- | --- |
| Effect in forge-game | Compute the eligible pool and bounds once, invoke the original callbacks and apply results in the native order. Give an optional observer the facts at each step. |
| PlayerController | Provide an additive observation entry with an inactive default. Continue calling the existing virtual decision methods, including overrides. |
| PlayerControllerAi | Verify the live game, original AI receiver, affected player and ability. Select the typed adapter for this audited call site. Bypass unsupported contexts. |
| AiChoiceRecorder | Reuse admission, identity, masking, existing parent rules, lifecycle, error reporting and bounded accounting. |
| Family adapter | Define the meaning of the prompt, returned value and application evidence. Detach only permitted facts while they are current. |
| Trace and offline reader | Preserve the choice stream and independent engine events. Validate the family and distinguish absent, partial and complete evidence. |

Use a local observation handle for the exact operation. The effect passes
a typed request to the controller after filtering, before any answer.
The handle can observe a confirmation result, a selector return and the
application result. It has no method to supply an answer, change the
pool or call the game. Keep the handle local to one loop iteration.
Release it on normal return, bypass and throw. No callback, collection,
card, controller or game reference may escape into a published record.

The existing [AiChoiceRecorder](../../../forge-ai/src/main/java/forge/ai/AiChoiceRecorder.java)
wraps a single callback. Factor out its lifecycle for this operation.
Keep the current single-callback path compatible. In particular, never
leave its active parent installed across owner ordering, triggers or
zone changes. Only a directly owned callback can establish nesting.
A later observer failure must never retry a callback or game action.
Preserve the original exception, surface live recording failures through
game observation health and ignore late publication after closure.
Disabled capture and simulated copies must bypass request construction,
pool traversal and ID allocation.

## First adapter

Use the ordinary per-player optional branch in
[SacrificeEffect.resolve](../../../forge-game/src/main/java/forge/game/ability/effects/SacrificeEffect.java).
Start with positive amounts and non-strict selection. Exclude self,
random, destruction, mandatory, strict-amount and SacEachValid branches,
special cost processing, and calls from other effects such as Balance.
The [payment picker](../Simulation-Sacrifice-Pick-Contract.md) stays separate.
Each excluded branch keeps its original dispatch.

| Point in the original flow | Evidence to preserve |
| --- | --- |
| After last-state, validity and sacrifice filters | The effect's eligible pool and exact minimum and maximum. Distinguish a known empty pool from unavailable data. |
| After confirmAction | The returned boolean. A false answer skips selection. A true answer only admits the next step. |
| At choosePermanentsToSacrifice | Record the actual controller and received bounds. Verify that the pool still corresponds to the earlier snapshot before associating a selection with it. |
| Immediately on return | Freeze the proposed cards in returned order before owner ordering. Preserve empty, null, error, duplicates and out-of-range results separately. Never repair them in the recorder. |
| After owner ordering and GameAction.sacrifice | Record the actual submitted batch and returned collection independently of the proposal. Keep the original iteration, remembered cards and triggers intact. |

Pool state and answers are independent. Even with an empty pool the
ordinary branch may still ask for confirmation and call the selector.
A skipped selector differs from one returning an empty collection.
Neither false nor an empty collection is a thrown callback. Keep
incomplete operations explicit if recording stops between steps.

[GameAction.sacrifice](../../../forge-game/src/main/java/forge/game/GameAction.java)
rechecks eligibility. It tracks last-known cards for CARDS_SACRIFICED
separately from the changed cards it returns. A replacement can affect
where a card ends up. Record a proven application or movement only from
a direct witness. Absent that witness, leave it unknown and retain
CARDS_SACRIFICED, ZONE_CHANGE and LIFE_LOST in their original order.
Never infer a failed sacrifice from a missing graveyard move, or a
counterfactual benefit from later life loss.

## Reuse checks and implementation gates

| Case | Expected behavior |
| --- | --- |
| Fandaniel with multiple opponents | Each chooser has distinct evidence. Test an empty pool, a confirmed empty selection and a successful sacrifice within the same resolution. |
| Life loss of eight at 13 life and at lethal life | Run the actual effect and native AI. Check returned cards, life totals, remembered cards and the recorded steps against capture-off games. Do not change strategy. |
| Braids with repeated prompts | The first sacrifice and each opponent's choice remain distinct even with the same source. Verify actual controller and no borrowed parent. |
| Giant Opportunity with insufficient Food | The strict-amount bypass creates no invented response. The card remains outside the first adapter. |
| Controller override, cancellation and projection failure | Verify exactly-once dispatch, preserved exceptions, health reporting, cleanup and no late result. |
| Future discard or payment effect | A family can skip confirmation or use a different return type. Require independent visibility and application rules before adding an adapter. |

The [discard path](../../../forge-game/src/main/java/forge/game/ability/effects/DiscardEffect.java)
can have a different chooser and hand owner, conditional disclosure and
a zero-maximum bypass. The design therefore keeps confirmation optional
and pool handling specific to the adapter. No generic interception of
confirmAction, localized text parsing or speculative discard implementation.

**Review at 4301acd8d8e.** Confirmed separate virtual calls in
[PlayerController](../../../forge-game/src/main/java/forge/game/player/PlayerController.java),
the native [AI delegate](../../../forge-ai/src/main/java/forge/ai/PlayerControllerAi.java)
and the optional heuristic in [ComputerUtil](../../../forge-ai/src/main/java/forge/ai/ComputerUtil.java).
The current heuristic can confirm and still propose nothing when the
life loss is survivable. The recorded game alone cannot establish the
actual pool. F2-E3-T3 owns visibility. F1-E2-T1-ST2 must settle the wire
contract, direct application evidence and reader compatibility before
the native implementation. These are acceptance cases for future code.

## Visibility and binding review

**F2-E3-T3 · Complete for design.** The first adapter is diagnostic only.
Neither the pool nor the observed answer is a learning input, label or
legal-action mask. Keep the generic export at `trainingReady=false`.
The draw-count contract and its eligibility rules stay unchanged.

| Question | Decision for optional sacrifice |
| --- | --- |
| Whose perspective applies? | Use the actual chooser at the callback. Bind that controller, affected player, ability and game by object identity. Preserve the activator separately when established. A different receiver at the second callback breaks the association. |
| Is the source visible? | Respect the existing face-down and chooser-visibility checks in AiChoiceRecorder. A masked source uses the existing masked lifecycle with no family, pool or answer disclosure. |
| Which pool is this? | The filtered collection computed by the effect before confirmation. A selector may never see it. Only claim that it was received when the actual selector arguments match. |
| Which references are safe? | For this public battlefield adapter, require same-game, current, face-up, chooser-visible battlefield objects. Bind by exact object and game timestamp at capture. Reject last-known copies, foreign objects, stale incarnations and ambiguous associations. |
| What if capture is incomplete? | Use the existing work limits and 256-reference ceiling. Withhold the whole list on incomplete proof, masking or truncation. Do not expose a hidden member through counts, positions or partial identifiers. A complete empty list requires positive observation. |
| What survives a move? | Preserve the proposal as it was at return. Bind submitted objects to that snapshot only with a matching witness before application. Keep any post-move object separate. No lookup by recycled ID, name, event distance or final zone. |
| What can be used for training? | No new fields. A later F2 review would need to establish permitted chooser state, the exact decision domain, safe binding and label eligibility independently for confirmation and selection. |

[Existing option capture](../../../forge-ai/src/main/java/forge/ai/AiOptionInput.java)
retains exact objects temporarily, while the [reference helper](../../../forge-ai/src/main/java/forge/ai/AiTargetChoiceRecorder.java)
can serialize an ID and timestamp without proving visibility. Check
visibility *before publishing* any diagnostic list. Use the same
current-object protections as [AiInputContext](../../../forge-ai/src/main/java/forge/ai/AiInputContext.java).
Do not retain raw witnesses after the operation or use later public
information to fill an earlier hidden choice.

**Gap found during review.** A visible ability can have a partly hidden
pool. Source visibility alone would leak membership. F1-E2-T1-ST2 must
specify refusal of dependent selection details too. ST3 must exercise a
face-down candidate among public cards, a card leaving and reentering,
a foreign equal-ID card and a controller switch. No extension to hidden
hands follows from the discard example.
