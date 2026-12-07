# F3-E4-T1-ST2: source-free pre-play identity and lifetime

**Complete (scoped), design only.** Source baseline `dd3c5b9ed30`;
[receipt](../assessments/F3-E4-T1/lifetime-sources.json). Depends on
[procedure/count semantics](Mulligan-Procedure-Contract.md), the repaired
[post-cancellation inventory](Mulligan-Boundary-Inventory.md#st7-inventory-repair-post-mulligan-finalization-after-cancellation)
and [shared engine context](Engine-Observation-Context-Contract.md).
ST3 owns exact record/row/input/result/receipt bounds and implementation tasks.
No runtime records, registry or observation profile is added here.

## Identity without a spell or a second startup registry

Normal engine mulligan questions occur after GAME_STARTED has established the
game's player→run-participant mapping and before GameStage.Play. Validate that
mapping in the consumer; actual synchronous engine provenance and GameStage.Mulligan
are producer ingress gates. Do not move GAME_STARTED, initial shuffles, draws,
Backup Plan or scripts to simplify observation. Event emission phase/turn can be
absent; pre-play entry has no fabricated MAIN1, turn 1 or active turn player.
Starting player is a procedure role, not proof of an established phase clock.

Reuse existing run/game identity and the existing long-backed choice namespace.
One actual keep/bottom callback gets one source-free schema-2 choice ID and
STARTED/native terminal, under its explicitly declared mulligan capability.
No abilityId/sourceId/main-phase decision/action/candidate fields, fake spell,
new global allocator, DB, per-procedure public ID registry or source-card join.
Actual redraw count is received metadata; identical counter/player/hand values
do not identify a callback or establish causation between two choices.

The engine-owned request binds actual built-in rule instance, chooser/subject,
first-player role, origin and raw native count/hand references as specified by
ST1. Match request by object identity, current original exact native controller
and same original game; validate the exact received arguments. A mismatched,
foreign, null, custom or plain request cannot borrow a nearby startup/choice frame.
Unsupported/no-start/copy/control/team/closed work still executes natively.
The consumer rejects an actual emitted unknown-participant/pre-start choice;
it never invents earlier player mappings to rescue it. Truly earlier startup
choices remain a separate scope, not silently included.

## Two lifetimes; one pending supported question per controller

One original controller owns at most one active callback/pending engine frame,
with exact request identity, actual published choice ID, admitted work permit
and bounded detached data. No process/global map or retained cross-game history.
Native callback terminal is not an engine success; later observed engine facts
have explicit diagnostic associations to that same choice. parentChoiceId remains
null for these independent roots, never a completed previous keep or a fictional
source spell. Unsupported reentrancy cannot overwrite an active frame.

| Real source point | Diagnostic meaning and release |
| --- | --- |
| Before native keep/bottom | Freeze admitted original entry/hand facts; publish STARTED once if open. |
| Native returns / throws | COMPLETED carries boolean or batch; ERROR preserves the original escaping exception. Close callback capture, retain only bounded pending engine frame. |
| Service sees game-over after keep ask | Actual CANCELLED close, no applied keep/redraw success; retain real position if recording is still open. |
| True keep, rule.keep returns | KEEP_APPLIED close observes that routine's return, not starting-hand-finalized or successful play. |
| False keep, before entering rule.mulligan | MULLIGAN_SELECTED close at the actual engine branch, releasing frame **before** London bottom callback can occur inside redraw. It does not prove redraw finished. |
| Bottom batch consumed | Actual per-item move-routine-returned evidence, then BATCH_ITERATED close only if native loop exhausts. No claim the card reached the library or future hidden order. |
| Native callback or continuation exception | ERROR native terminal or ERROR engine close as applicable; no second terminal and no observer-triggered fallback/repair. |
| Retirement/control replacement/execution cutoff | Release refs without getters/late publication; missing terminal/close remains censored rather than synthetic success. |

The MULLIGAN_SELECTED boundary avoids retaining a completed keep frame across a
new bottom question. Initial scope does not claim a full redraw transaction or
link bottom to the prior false keep by round/card equality. Final redraw events
and final-hand facts remain actual independent engine evidence. If a future
analysis requires that cross-question cause, design a distinct explicit engine
relation; do not reopen the parent or add a guessed parentChoiceId now.

Completed bottom return and its later iteration can fail separately. Keep native
return identity/aliases and mutations intact; detach only observation data.
A moveToLibrary return, even a nonnull Card, is the routine's returned value,
not proof of destination after replacement. Raw final zone/library order is not
queried to certify it. Native received/result collection is never copied/iterated
again to fill a missing field or normalize an invalid batch.

## Typed transient facts; do not retain live requests on UI events

Use F1-E4-T5's shared EngineObservationContext family boundary, not new per-family
Game methods. Select MulliganObservationContext variants in forge.game.event:
ForcedKeep(metadata), KeepApplied(request), MulliganSelected(request),
MoveReturned(request, requestedCard, returnedCard), BatchIterated(request),
and Close(request,outcome). Immutable metadata
holds actual effective rule, free flag/redraw counter/first player and native
rule-instance/subject references, constructed without new getters/traversal.
Native code ignores observation results entirely.

Context-only observation handles forced/no-ask and engine continuation. Mirror
starting-hand-finalized directly from its existing GameEvent's player view and
handSize scalars; no extra FinalHand request/context or live-hand traversal is
needed. The existing full trace retains its separate raw final-hand payload. Default legacy
observers still receive original events once; no null/fake Event, recursive
fireEvent or new rules/UI event. Capture the original event first when enabled,
then detached diagnostic fact. EventBus receives only its original view-based
GameEvent, with no rule/request/Game/hand reference added. Resolve identity and
freeze optional data before collector monitors; preserve tracker→collector lock
direction and shared observer failure/close handling.

Native keep/bottom records reuse AiChoiceEvent transport. ForcedKeep and the
scalar existing final-hand event become separately declared trace diagnostic
procedure facts with no choice ID
or selector result; they cannot increment callback counts. No extra hand snapshot
or admission ticket is taken just to describe a forced branch. An unmatched
continuation cannot acquire the latest choice. ST3 defines exact wire/export.

## Cancellation is not successful startup

Game.isRecordingAiDecisions remains true until capture is closed; GAME_OUTCOME
alone is not that authoritative cutoff. Actual scalar close/final-hand evidence
can therefore occur after outcome while the collector is still open. Preserve
real event position/postOutcome and censor affected choices; do not reinterpret
the administrative draw as a learning result. No new graph/hand capture after
the admitted procedure scope ends or game stage leaves Mulligan.

ST7 shows native runPostMulligans can still run after cancelled runPlayerMulligans,
including final-hand facts and Vancouver scry. Their existence proves neither
that startup reached Play nor that a keep policy was asked. Capture closure or
observer removal prevents late publication; it does not change those native
calls or revive GameStage. A timeout before GAME_STARTED can have no mulligan
choices and unavailable identity; report that absence rather than a forced keep.

## Failure and dispatch isolation

Wrap observation around the native implementation; preserve smart-policy try/
catch and its fallback exactly. Observation preparation/projection/publication
failures enter existing health handling outside that native catch, so they
cannot trigger the standard policy or count as smart-policy failure. Source
stage hooks also isolate their own observation failures; no callback replay,
extra rule/score/getter, RNG, deadline, sleep, cancellation or policy correction.
Existing native exceptions and Errors propagate unchanged.

Prepare/open/claim/publication versus collector receipt remain distinct. Failure
to publish STARTED must not leave a resolvable pending engine association. A
closed/retired or replaced frame cannot publish after a blocked projection
finishes. Release all request/hand/rule/Player refs on each actual close and
retirement. No late snapshot can repair an unavailable earlier hand.

## Acceptance and review

Future tests must run actual rule/service/controller/collector/reader units for
post-start pre-play absent phase; London false-keep→bottom without frame overwrite;
Houston force without a fake parent; same-valued distinct request objects;
callback return then continuation failure; actual move routine versus destination;
control replacement, missing start, cancellation before/after ask and execution
cutoff. Verify smart native exception fallback versus observation failure, original
return/view/exception/mutation/RNG and exact original event sequence. Test real
retirement while projection is blocked, with no new work/late publication.

Prior shared-hook and cancellation inventory gaps were repaired before this item.
Source/current ownership, existing flags/collector cutoff, hashes, links/hierarchy
and whitespace checked; no runtime tests/games claimed. ST2 design is complete;
ST3 must finish exact schemas, diagnostic hand capture/known-deck exclusions,
result/movement missingness, source receipts and implementation acceptance.


## ST2 capture-core implementation refinement

The [inactive core review](Mulligan-Capture-Core-Review.md) implements this boundary
without activating recording. Exact request identity is now represented by an
intrinsic root-free token on the final request carrier, preserving its constructor
and metadata accessors. Only that request owns that token; equal-valued distinct
requests have distinct tokens. The observer retains the whole request only during
the callback, then releases its native hand/rule/participant references while
retaining the token for pending engine matching. No new public wire ID, key,
registry or equality-based join is added. At most 64 native entry instance bindings
exist during the callback and clear at callback close/retirement; remaining
continuation work uses the same original permit, never another admission/share.
