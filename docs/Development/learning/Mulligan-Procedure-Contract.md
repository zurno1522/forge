# F3-E4-T1-ST1: mulligan procedure, counts and forced branches

**Complete (scoped), design only.** Source baseline `9e8e1e192ed`;
[receipt](../assessments/F3-E4-T1/procedure-sources.json). Depends on the
[mulligan inventory](Mulligan-Boundary-Inventory.md). ST2 owns source-free
identity/lifetime; ST3 owns exact wire, bounded entry/results, consumer migration
and implementation tasks. No engine/controller/schema change is implemented.

## Select real questions, not reconstructed prompts

Initial scope: built-in Original, Paris, Vancouver, London and Houston rule
instances in ordinary Constructed/Commander nonteam original games, exact native
AI, chooser==affected player, uncontrolled original controller. Multiple opponents
are supported. Unknown/custom rule/controller subclasses, delegated/shared-team,
copy/prediction and truly pre-GAME_STARTED work are explicitly unsupported.
Configured historical rules are observed as the engine actually runs them; this
contract does not certify tournament legality of a format/rule combination.

MulliganService chooses a concrete rule instance per player, in starting-player
rotation, computes the free-mulligan flag and calls beforeFirstMulligan. Record
the **effective built-in rule**, not a later re-read of global StaticData or the
format's expected default. The switch's default is Vancouver; an unknown custom
rule does not inherit that proof. The received first player is distinct from the
chooser, active turn player and the AI's on-play policy flag.

Each actual mulliganKeepHand call is one boolean decision. Each actual
tuckCardsViaMulligan call is one ordered batch decision, even if the native
standard loop selects several cards. OpeningHand.keep's hypothetical bottom
computation is strategy work, not an engine bottom request. Trial removal scores,
redraw/shuffle and Vancouver scry do not create fabricated keep/bottom decisions.

## Preserve short-circuiting and native count timing

The service's `!canMulligan() || controller.mulliganKeepHand(...)` short-circuits.
Capture that existing canMulligan result once at the service point, without
re-evaluating it. Preserve all native rule-internal calls too (London's check
itself asks its tuck count). The service's raw tuck-count getter runs only when
its original callback branch runs. Observation must not invoke it for a forced
keep merely to fill a field. A force/no-ask diagnostic fact has no keep choice ID,
no selector result, and unavailable/not-applicable prompt count, never zero by
assumption. It is a rule fact, not an AI strategy sample.

`timesMulliganed` is the native mulligan counter at entry, not a count of
completed redraws, a global service-loop number or the number of questions asked. It increments in the
existing mulligan method before mulliganDraw. Empty-hand early return can leave
it unchanged; no observer increments it. During London bottoming it already
includes the in-progress redraw; never label that count completed mulligans. `firstMulliganFree` is the actual rule
instance's flag, not a recomputation from the number of still-present players.
All count values retain native signed-int semantics; diagnostics never clamp or
normalize the callback's argument.

| Rule | Keep count and stage | Actual bottom boundary / forced behavior |
| --- | --- | --- |
| Original | Raw API count zero; initial all-land/no-land eligibility, then at most one native redraw. | No bottom callback. Mixed initial hands and exhausted rule force keep without a keep-policy question. |
| Paris | Raw API count zero; current hand already reflects shrinking redraw and free flag. | No bottom callback. Empty/exhausted hand forces keep. Do not turn a smaller hand into a London-style pending count. |
| Vancouver | Paris-style raw count zero/current hand. | Later scry follows starting-hand-finalized; separate effect, not a bottom batch or initial keep decision. |
| London | Raw **rule tuck total**, not a claim about additional cards still in the current hand. Initial hand is separate from redraw/bottom stage. | Each mulliganDraw draws max hand then asks bottom on a copied current hand and moves returned cards before the next keep question. A zero-count bottom call is still a real callback. |
| Houston | No keep callback because canMulligan=false. | beforeFirstMulligan draws three extra; keep asks one actual bottom batch with count three. Forced keep is not a policy keep, nor evidence of a preceding rejected hand. |

London example: after two paid redraws without a free mulligan, bottom count is
2. Native bottoming has already reduced the usual seven-card hand to five before
the next keep callback, which still receives 2. Preserve both observations at
their own entries; never subtract two again in a diagnostic input or claim that
the received 2 means two further required removals. With a free first mulligan,
the first redraw can ask a genuine zero bottom count. Modified starting hand
sizes, draw replacement and unusual counts stay native observations, not normal-
seven assumptions or inferred successful movement.

## Additive engine provenance

Select engine-owned final MulliganDecisionRequest, kind KEEP or BOTTOM, retaining
actual rule-instance identity, chooser, affected player, first player when
received, raw count, current native redraw counter/free flag, and an origin:
SERVICE_KEEP, LONDON_REDRAW_BOTTOM or HOUSTON_KEEP_BOTTOM. For bottom requests it
also retains the exact received CardCollectionView. Construct from already held
arguments/fields without getters, copying, validation or virtual rule probes.
KEEP receives no fabricated hand argument; its current hand snapshot is a later
admitted diagnostic operation before the callback.

Add mulliganKeepHandWithContext(Player firstPlayer, int cardsToReturn,
MulliganDecisionRequest) and tuckCardsViaMulliganWithContext(CardCollectionView
hand, int cardsToReturn, MulliganDecisionRequest). Defaults delegate to the
original virtual methods once, with exact boolean/list/view/exception/mutation
behavior. Exact native AI shares a private native implementation and one capture
boundary; unknown subclasses fall back to the original virtual entry. Plain
calls remain plain; no global wrapping of OpeningHand/ComputerUtil helpers.

The service and two built-in rule call sites supply contexts at the original
points. Rule metadata can be added as observation-only immutable fields at
initialization, using the actual effective rule/first player/free flag. It must
not change rule constructors' original behavior or require a new external
registry. Identity validation does not grant hidden-card knowledge or freshness
for later policy application. ST2 finalizes retained associations and retirement.

## Native return versus engine procedure

A true keep result means the native policy returned true. Engine game-over check
can prevent applying it; later keep/finalization can fail. False means the policy
requested another mulligan, not that redraw/shuffle completed. The service checks
game-over after the question; retain that order and do not synthesize successful
keep/mulligan labels on cancellation.

A completed bottom callback returns an ordered batch/view, possibly empty,
partial or invalid. The caller subsequently iterates it and calls moveToLibrary.
A returned batch does not prove each movement happened, went to the library or
has a particular eventual hidden order. Null, duplicate/outside-hand, impossible
count and capture-unavailable results remain distinct and must not be repaired
or rerun. Standard policy mutates its received hand view: freeze the original
sequence before invoking it, not from its later loop state. ST3 specifies results.

Smart policy success, disabled smart policy and RuntimeException fallback to
standard policy are separate native paths; an observational exception must never
trigger that native fallback. Library composition/deck plan/threshold/scoring
facts read by native policy are not thereby permitted training inputs.

## Policy defects stay separate from observation

F4-E1-T4 owns existing London keep-count PR #12713 review/reproduction/backport.
Do not silently fix policy, normalize the raw prompt or claim upstream resolution
while adding records. Recheck the proposal/source before any policy patch.
The standard bottom loop also mutates its hand before computing a land count
that subtracts prior selected lands; **F4-E1-T6** owns a newly identified source
concern for a separate native reproduction/upstream audit before affected
baselines. This design does not claim a demonstrated bug or choose its fix.

## Acceptance and review

Future actual-module tests must cover the service's single short-circuit rule
check and skipped getter/callback, actual all-five-rule procedures, starting-
player/free/round roles, London two paid redraws and free zero-count bottom,
Houston forced keep plus three-card batch, Vancouver later scry and cancellation
after a keep result. Assert exact native callback/result/view/exception identity,
mutation and event order, including initial shuffles before GAME_STARTED.
Include original/custom/non-AI/plain/foreign/copied/closed dispatch and no helper
pseudo-choices. No documentation-only runtime tests are added.

Reviewed actual service/rule/controller/startup source and ruled out count/phase
inference, duplicate rule queries and fabricated forced decisions. Source hashes,
links/IDs and whitespace checked; no runtime test/game or implementation claim.
ST1 design is complete. ST2 remains source-free participant/lifetime/engine-fact
ownership; ST3 remains bounded entry/result/safe-knowledge/wire/consumer design.
