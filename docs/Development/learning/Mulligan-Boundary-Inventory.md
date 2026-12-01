# F3-E1-T2-ST3: keep and bottoming procedure inventory

Source baseline: `c94a6a7c133`. **Complete (scoped), source/design only.**
[Source manifest](../assessments/F3-E1-T2/mulligan-sources.json) pins rules,
controller, policy and trace/export paths. No mulligan decision records or model
permissions are implemented here. Shared inventory ST4 and later repairs are recorded in the
current execution plan.

## Actual startup and rule boundaries

GameAction.startGame determines the starting player and fires GAME_STARTED,
then performs pre-opening-hand actions, enters GameStage.Mulligan, draws initial
hands and handles Backup Plan hands. MulliganService runs except for Puzzle;
start-game scripts and transition to GameStage.Play follow. Therefore ordinary
mulligan callbacks have a game/player mapping already, while phase/turn clocks
may still be unestablished. They are pre-play, not normally pre-GAME_STARTED.
Preserve existing initial shuffles before GAME_STARTED and all subsequent event
positions. Do not move the start event to simplify an envelope or infer that its
presence means the game reached play.

MulliganService rotates players from the starting player, instantiates the actual
configured rule, and derives the free-mulligan flag from player count/Brawl.
It repeatedly skips players who already kept, asks the controller only when the
rule permits mulligan, and otherwise forces keep without that policy callback.
Concession/game-over is checked after the ask. Redraw/shuffle, rule-specific
bottoming and final hand facts are later engine actions, not the keep decision.

| Rule / engine path | Actual callback/argument timing | Classification and known bypass |
| --- | --- | --- |
| Original | Can ask only for the initial all-land/no-land hand; one redraw, default tuck argument zero. | Conditional keep question; other hands and exhausted rule force keep without callback. |
| Paris | Keep questions use default zero tuck count; redraw size reflects number of mulligans and free flag. | Shrinking-hand procedure, not London bottoming. Empty/exhausted rule bypass differs from a voluntary keep. |
| Vancouver | Paris-style keep/redraw, then afterMulligan may scry after the starting-hand-finalized fact. | Later scry is a separate procedure/child if actually recorded; not an initial bottoming batch or a keep result. |
| London | Redraw uses maximum hand size; mulliganDraw asks tuckCardsViaMulligan on a copied hand and immediately bottoms returned cards before the next keep ask. The keep callback still receives the rule's total tuck count. | Received rule count can describe already completed tucks, not additional cards to remove from the current hand. Do not reconstruct the previous hand from this later keep entry. |
| Houston | beforeFirstMulligan draws three extra; canMulligan is false, so keep policy is bypassed. keep then asks for three bottom cards and moves them. | Forced keep with a genuine bottom batch. It must not create a fabricated keep-policy selection or assume every bottom callback follows a rejected hand. |

The exact configured rule/free flag/round/count and current supplied hand must
be explicit received facts in a future contract. Card counts alone, format name,
GameStarted or a final mulligan count cannot establish that procedure.

## Native policy branches and mutation

- **mulliganKeepHand:** receives first-player role and raw cardsToReturn. Smart
  OpeningHand.keep uses current own hand, on-play role, deck plan and threshold;
  early size/no-land-library cases or scoring can choose keep. Runtime exception
  falls back to `!ComputerUtil.wantMulligan` on the current hand. That local
  fallback is not a clean successful smart-policy result, nor an engine-forced keep.
- **Smart bottoming:** OpeningHand.toBottom works on a copied remaining list,
  repeatedly scores hypothetical removal and returns a batch in selection order.
  Internal trial removals are planning evaluations, not genuine engine prompts.
  Its keep evaluator can itself compute a hypothetical bottom batch: that is not
  the actual tuckCardsViaMulligan call or a committed removal.
- **Standard bottoming:** native controller loops, mutates its received hand view
  by removing prior selections, computes desired lands, and chooses a land,
  scry-disfavored card or fallback worst card. It returns a batch view. Snapshot
  the original offered hand/count before mutation; do not rerun the loop or
  infer separate per-card questions from the final list.
- **Later engine movement:** London and Houston iterate returned cards and move
  them to the library bottom. Return order and actual bottom movement are separate
  facts. Zero-count calls, empty results, partial/error/cancelled work and forced
  keep are distinct; a successful return alone does not prove engine commitment.
- **Knowledge:** OpeningHand.Library scans actual remaining library composition;
  deck-plan/scoring logic can inspect information outside a future permitted
  opening-hand projection. Raw library composition, explain text, manifests and
  scores are not automatically model features. Own known deck composition needs
  an explicit future F2 permission/derivation contract, never hidden-order leakage.

## Known keep-count issue and existing upstream proposal

The current London path already tucks before asking keep, but both smart and
standard keep policy receive the total rule count and can subtract it again.
[Upstream PR #12713](https://github.com/Card-Forge/forge/pull/12713) proposes
normalizing only the still-present excess before evaluating keep; it is open,
not merged in the [reviewed proposal snapshot](../assessments/F3-E1-T2/mulligan-upstream-proposal.json).
This inventory does not duplicate, apply or claim runtime validation of that fix.
**F4-E1-T4** owns review/reproduction and any appropriate backport before a
mulligan-policy baseline. Record old/new source identity rather than silently
changing policy during instrumentation. The raw received count still needs its
truthful rule/phase meaning even if the selector is corrected.

## Envelope/export constraints and assigned gaps

Current AiChoiceRecorder only admits a non-null SpellAbility with a same-game
host; current standalone schema requires abilityId/sourceId and a closed family
set. Keep/bottom methods do not supply a spell source. Creating a fake card or
ability to fit the old schema is not a design. Conversely, normal mulligans
already occur after GAME_STARTED, so a new pre-start participant registry is not
automatically required. Truly earlier startup choices remain separate scope.
Decision-only trace currently omits raw mulligan/final-hand facts; a new declared
capability needs deliberate full/filtered compatibility and censored setup rules.
A setup timeout without GAME_STARTED still has no game-start player mapping.

Before recording implementation, **F3-E4-T1** owns:

- **ST1 — Procedure/count/forced-choice contract:** actual rule/free flag, round,
  first-player role, total versus remaining tucks, received hand and forced/no-ask
  cases. Distinguish keep policy, hypothetical bottoming and actual batch/commit.
- **ST2 — Source-free identity/lifecycle:** pre-play stage after GAME_STARTED,
  absent source/ability, current participant, retries and cancellation, setup
  failure and any truly pre-start scope. No fabricated main-phase parent or source.
- **ST3 — Inputs/results and consumer migration:** own-hand snapshot before
  mutation, safe known-deck information, smart/fallback/result vocabulary,
  batch/order versus engine movement, new versioned shapes, default/legacy and
  full/filtered export. Keep prospective training eligibility with F2.

## Validation and gap review

Verified engine startup order, all five rule paths and native callback bypasses,
keep/smart/standard fallback and mutation, library-knowledge use, committed facts,
source requirements and exporter constraints. Source hashes/method anchors,
local links/hierarchy and whitespace are checked. No new runtime tests/games
are claimed for this source-only work. Future tests must call actual rule,
controller/capture/consumer units through London repeated draws, Houston forced
keep, zero/batch mutation, smart failure fallback, cancellation and exact events.
The startup-order design assumption is corrected now; remaining new-family
contracts stay with F3-E4-T1, and the existing policy fix with F4-E1-T4.


## ST7 inventory repair: post-mulligan finalization after cancellation

Source baseline `966bf058f5f`; [receipt](../assessments/F3-E1-T2/mulligan-cancel-sources.json).
F3-E4-T1-ST2 review found a cancellation qualification missing from the original
manifest. runPlayerMulligans returns after a game-over check, but perform then
unconditionally calls runPostMulligans. afterMulligan can therefore emit
starting-hand-finalized and Vancouver scry after an administrative game outcome.
GameAction's later guard prevents transition to Play; it does not retroactively
mean those native finalization routines were skipped.

Record real event positions and post-outcome qualification. A final-hand fact is
not proof of completed startup, voluntary keep, actual uncensored hand or reward.
Do not move GAME_STARTED/initial shuffles, suppress/reorder native routines or
revive GameStage to simplify recording. Cancellation close is distinct from a
later native fact; closed recorders perform no new snapshots/publication.

Added F3-E1-T2-ST7 as a prior-inventory repair before lifetime design. No native
bug/fix is claimed here: the contract must handle the existing source behavior.
F3-E4-T1-ST2 owns cutoff/identity, ST3 consumer censoring. Validation is actual
caller/guard/source hashes plus links/hierarchy/whitespace; no runtime test/game
claimed. Future tests must cancel during a real keep ask and retain actual
post-finalization order without treating a final-hand fact as successful play.
