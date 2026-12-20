# Optional choices during resolution

**F1-E2-T1-ST1 · Architecture decision**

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

## Writer and reader contract

**F1-E2-T1-ST2 · Writer and reader contract.** Reuse the existing
`AI_SUBORDINATE_CHOICE` start and terminal records, their V1 per-record
envelope and the existing choice ID namespace. Add exactly one visible
type `RESOLUTION_CHOICE` and boundary `OPTIONAL_PERMANENT_SACRIFICE`.
The family discriminator selects a closed payload. Adding another
boundary requires its own validator. Keep run-level schema declarations
and input profiles separate from this family version.

**Start.** Require stage `RESOLUTION`, an original AI chooser and
`entryLocation` at `BEFORE_OPERATION` on rules state when captured.
The effect owns this timing. Do not label a hypothetical call as a real
resolution based on a busy stack. Preserve the existing unknown entry
reasons. Omit model input context in this diagnostic version. Source
masking overrides the entire visible variant, including its payload.

The following two fragments illustrate the contents of `options` and
`selection` respectively. They are synthetic. The archived Fandaniel
trace did not contain these observations.

```json
{
  "version": 1,
  "affectedPlayerId": 2,
  "activatingPlayerId": 1,
  "minimum": 0,
  "maximum": 1,
  "eligible": [{"type": "CARD", "id": 42, "gameTimestamp": 17}]
}
```

```json
{
  "confirmed": true,
  "selector": "RETURNED",
  "proposed": [],
  "submitted": [],
  "returned": []
}
```

The first adapter accepts only minimum zero and a positive Java int
maximum. The options object has exactly the six illustrated keys. Require integer
player IDs when present and reject booleans in integer fields.
Preserve the affected player separately from chooserPlayerId.
The initial ordinary native path requires matching chooser and affected
player with the same controller. The activator may be different or
unknown. Every list contains at most 256 detached card references.
An empty array means an observed empty collection. Null means that a
list is unavailable or inapplicable. Never encode an omitted prefix as
an empty array. No prompt strings, life-loss forecasts or card names.

**Terminal.** Use the standard terminal fields and elapsed interval for
the whole operation. A normal completion can include a false confirmation.
Keep each step independent, including the empty batch the native effect
may still pass to the application after declining.

| Observation | Terminal representation |
| --- | --- |
| Confirmation declined | COMPLETED, confirmed false, selector SKIPPED and proposed null. |
| Selector returned a collection | COMPLETED, confirmed true, selector RETURNED and proposed in native order, including an empty list. |
| Selector returned null | Preserve the native null. If the operation finishes normally use selector NULL_RETURN and proposed null. If processing it throws, apply the error rule. |
| Confirmation, selection or application threw | ERROR with null selection. Preserve original propagation. The terminal cannot prove which step failed. |
| Hidden source | Existing MASKED_CHOICE options, unavailable hidden entry and null terminal selection. |
| Pool unsafe at entry | Eligible null. Suppress the entire dependent answer with a null selection on completion. |
| Later binding lost or projection unavailable | Keep a safe start. Withhold the affected answer and any dependent lists. Use null selection if even the callback result is uncertain. |
| Closure before terminal | Preserve an incomplete start under the existing cutoff rules. Never invent a decline or an application result. |

A visible, available answer contains exactly the five illustrated fields.
The selector is SKIPPED only for false confirmation. When confirmed,
RETURNED requires a captured array and NULL_RETURN requires null. If
the proposed array cannot be safely captured, withhold the entire
selection. Also withhold it if the selector received different arguments
or the controller changed. A missing submitted list also withholds returned. Record an
actual submitted list immediately before the engine call. Record the
returned list only when safe pre-move witnesses and the direct return
establish the correspondence. Otherwise use null. Neither list proves a
destination or a subsequent choice. A later zone change never fills it
in. Keep independently witnessed violations of the requested bounds
as diagnostics. Never turn a proposed card into a successful sacrifice
by assuming the lists match.

**Release together.** The [strict reader](../../../tools/decision-records/choice_events.py)
currently enumerates known type and boundary pairs and validates terminal
selections against their start. Add the pair, entry timing, exact payload
shapes and terminal constraints together with the producer. Older readers
will reject an unknown pair. Keep existing streams readable and their
exports byte-identical. Count one wrapped operation in a single named
[accounting cell](../Simulation-Invocation-Accounting.md) for a visible
source. Use existing masked and unclassified accounting elsewhere.
Keep collector receipts independent of publisher returns. Check both
full and filtered streams without requiring a game-only event for decoding.

**Review.** The current reader rejects a non-null answer on DECLINED
or ERROR. Recording a false confirmation as DECLINED would lose the
distinction from a skipped operation. Use COMPLETED with the actual
boolean. ST3 must reject unknown versions, wrong stages, extra fields,
boolean counts, invalid card references, hidden answer leaks, contradictory
selector states, terminals without starts and duplicate terminals. Exercise
real cancellation separately from malformed output. The first version
leaves exact post-replacement destinations and failure-step attribution
unavailable. A stronger claim needs separate engine evidence.


## Native operation review

**F1-E2-T1-ST3 · Complete for optional permanent sacrifice.**
[ResolutionChoice](../../../forge-game/src/main/java/forge/game/player/ResolutionChoice.java)
carries step notifications for one iteration.
[AiChoiceRecorder](../../../forge-ai/src/main/java/forge/ai/AiChoiceRecorder.java)
shares admission, event identity, accounting and masking between callback
and operation capture. No operation remains installed as an ambient parent.
[AiOptionalSacrifice](../../../forge-ai/src/main/java/forge/ai/AiOptionalSacrifice.java)
requires the resolving root or its wrapped ability. The effect supplies the
filtered pool once and keeps its virtual confirmation and selector calls.
The selector sees the same bounds and collection as before. No sorting,
eligibility checks or policy evaluation are repeated by the observer.

The adapter binds live cards by object and timestamp before application.
A changed object after a zone move cannot prove correspondence by ID.
In that case the submitted evidence survives and the return is null.
An independently observed empty return remains an empty array.
Control changes invalidate the answer even if the original controller
returns. Closing and reopening recording cannot publish an old terminal.

The first regression produced the expected gameplay and zero records.
[Native cases](../../../forge-gui-desktop/src/test/java/forge/ai/AiResolutionChoiceTest.java)
now compare a four-player Fandaniel resolution with recording on and off,
exercise Braids repeats and the strict Giant Opportunity bypass, and check
source and pool masking, reentry, foreign cards, control changes, recording
closure, projection failure and a throwing controller.
[Exporter cases](../../../tools/decision-records/test_resolution_choices.py)
check the distinct answers, diagnostic eligibility, censoring and rejection
of malformed lifecycles and unsupported claims. Review corrected the field
count in ST2 to six, including the version. The illustrated wire shape is
unchanged.

Validation passed 592 selected TestNG cases on Java 21 and all 557
decision-records tests. Review identified a separate interruption case
for ST5 before live trace validation.

## Interruption review

**F1-E2-T1-ST5.** The ST3 review found two paths through an interrupted
confirmation. With the flag still set, a completed operation lost its
terminal. Clearing the flag before selection allowed a return to be paired
with an unobserved confirmation defaulting to false. Both regression
cases failed on `23fe81bf325`. The operation now stops collecting facts
after an interrupted step. A live recorder can still emit the real terminal
status with a null selection. The observer leaves the interrupt flag alone.
An expired recording permission continues to suppress publication even if
recording has since resumed. This fix is local to multi-step operations.
Both cases passed in the Java 21 rerun of 594 selected TestNG cases.

## Live trace review

**F1-E2-T1-ST4 · Complete for this adapter.** Repeated Isshin rotation 2
on `3aabfe61366` with seed `17163255244618`, the same four deck files,
seat order, Default profiles, Monte Carlo off and 90-second game limit.
The [review record](../assessments/F1-E2-T1/isshin-resolution-review.json)
includes hashes, counts and the actual turn 30 choice and engine events.
Used Java 21 classes compiled from the changed sources ahead of the
verified development classpath. The CLI received the revision explicitly
and reported dirty status unknown. This was a diagnostic replay only.

Five Fandaniel end steps produced 13 choices. Two prompts had an empty
pool and eleven offered at least one creature. All 13 confirmations were
true. Each selector returned an empty list, followed by an empty submission
and empty engine return. The Doctor seat's pool grew from zero on turns
15 and 19 to two on turn 23, three on turn 27 and five on turn 30.

For player 2 at 13 life, choice `choice:1191` opened at 6265 and completed
at 6266. The engine recorded eight life lost at 6267 and resolution of
ability 3450 at 6268. The same sequence of game facts appears in the
archive. The alternatives are evidence from this replay alone. There is
no claim that sacrificing would have won the game.

- Exported `-log-game` and `-log-decisions` separately. Both validated
  1,664 decisions. Their `choices.jsonl` files were byte-identical.
  The closed ledger matched 1,328 starts and 1,328 terminals. The new
  boundary recorded 13 entries, returns and finishes, with zero omissions
  or observation failures. All 13 rows retained `trainingReady=false`.
- Compared the ordered records after excluding run envelopes, AI records
  and the shifted `eventIndex`. All 2,190 records matched, including four
  shuffles before `GAME_STARTED` and Y'shtola winning on turn 32.
- Re-exported the original trace with the reader at `44ced4b12fa` and the
  current reader. All eight output files were byte-identical.
- Reviewed the compiled effect. Disabled and simulated games branch past
  observer creation before stack inspection. The ordinary branch still
  checks flags and a null handle. The capture-off native test verifies
  the same life totals, zone outcomes and cleanup. No timing claim follows.
- The replay had no positive proposal or masked source. Native tests cover
  those cases. A replacement's final destination, policy quality and
  other choice families remain outside this evidence. No further defect
  was found in the selected operation.
