# F4-E1-T1-ST2: benchmark population, comparisons and resource options

Historical proposal: [current scope decisions](Benchmark-Scope-Decisions.md) now
select four-player regular Commander and known decks/matchups initially. The
two-player-first recommendation below is superseded; other options remain design
background, not unanswered population scope or automatically selected settings.

**Complete (scoped), proposal with decisions open.** Depends on the
[source inventory](Benchmark-Evidence-Inventory.md). No option below is a selected
campaign, corpus, numeric budget, success threshold or F5 objective. The pending
user population answer is required before the dependent corpus design.

## Population decision

| Option | Question it can answer | Cost / limit |
| --- | --- | --- |
| Two-player Commander | Does the assigned policy improve piloting for the declared Commander duel decks/opponents? | Proposed smaller first benchmark aligned with the user's decks. It cannot establish four-player performance or multiplayer threat/politics quality. Requires explicit duel rules/life/banlist settings. |
| Four-player Commander | Does one assigned policy improve results against the declared three-opponent pod population? | Directly relevant to multiplayer; more compute, interacting opponents, seat/pod blocks and different draw/scoring/uncertainty design. The old two-player Constructed A/B harness cannot directly supply it. |
| Two-player Constructed | Does it improve results for the declared Constructed decks/opponents? | Simplest existing harness and regression workloads. It is a separate population from the requested Commander decks, not evidence for them. |

Recommendation for discussion: start with two-player Commander for a smaller
first evaluation, then separately qualify four-player Commander. This is a
scope tradeoff, not an assertion that duel improvement transfers. Keep regular
Commander first, as previously directed; Planechase remains outside this draft.
Do not silently add modern Duel Commander conventions or a particular banlist.

Already inspected Doctor Who/popular-commander and simpler regression decks
are development material. F4-E2-T1 must distinguish within-known-deck/new-seed
evaluation from genuinely held-out deck-family generalization. No automatic
test partition can be created by renaming these decks or replaying exposed seeds.

## Comparison decision and stages

Propose a small baseline qualification before adding a learned policy:

1. **Same-policy qualification:** verify schedule, resolved settings, actual
   start/seat mapping, status/export/receipt handling and reproducible commands.
   This is an integrity check, not a tiny-sample assertion of equal win rates.
2. **Existing-policy baseline comparison:** choose H versus one precisely
   versioned MC configuration if native search is to be a comparator. Existing
   profile/override APIs are available; qualify the execution path first.
3. **Future learned comparison:** after F5's objective/data/adapter qualification,
   replace only the declared decision type at one assigned focal seat. Keep other
   choices and opponents on the frozen baseline. F4 does not select that learning
   objective or pretend the learned arm already exists.

H means an explicit profile with MC refinement disabled and max/attack overrides
resolved. It may still use the same native smart mulligan/land planner as MC.
Propose holding common settings constant, including smart mulligans, card scripts,
rules, fallback, observation policy and engine revision. Any deliberate difference
becomes an arm component, not an undocumented teacher change.

MC on/default versus maximum-strength MC are different candidates. Select one
primary configuration rather than pooling MCnew, MCmax and historical profiles.
Record resolved defaults/profile contents, overrides, budgets and actual reached
search/fallback. A run-wide flag or process-wide positive rollout count alone
cannot establish which participant received the treatment.

In a multiplayer proposal, put one focal candidate against a frozen opponent
mix, then rotate that focal policy across seats and the declared deck/pod blocks.
All-MC versus all-H pods can answer a system/workload question; they do not isolate
one player's policy strength. Alternative opponent mixtures require explicit
weights and their own claims. Do not change all opponents when attributing a
gain to a narrow learned decision.

Retain assigned games with zero reached MC/learned decisions. Report exposure,
fallback and unknown opportunity coverage separately; selecting only games where
search happened would change the evaluation population after assignment.

## Resource-policy decision

| Proposal | Meaning | Required evidence |
| --- | --- | --- |
| Common operational limits (recommended first) | Each arm runs within the same declared allowed wall-clock/memory/host envelope, with its actual native search/inference settings frozen. | Report actual process/game duration, compute and reached work separately. Equal ceilings do not mean equal actual compute or deadline-neutral decisions. Never pad H with sleep. |
| Fixed search effort study | Compare defined candidate/rollout/playout work allowances, measuring actual time as an outcome. | A qualified logical-work implementation and reached/short-circuit/expiry receipts. The existing fixed option still has millisecond deadlines and cannot supply this claim by name. |
| Current packaged modes | Compare user-facing native presets and their actual resource use. | Explicitly a comparison of policy/resource bundles, not equal-effort algorithmic superiority. Preset/global labels still need resolved participant settings. |

Do not reuse the historical 90-second H / 45-second MC limits as an equal-limit
comparison. Choose actual game/process/search/inference limits only after the
population and acceptable runtime are settled. Specify game limit separately
from startup/shutdown/process limits. The default 120-second simulator limit
and default profile milliseconds are inventory facts, not campaign decisions.

Propose one game per isolated process, fixed explicit profiles and serialized
execution for initial qualification: MyRandom and MC statistics have process-wide
state, and native continued worker activity after cancellation is a separate
F4-E1-T5 prerequisite. Isolation is a proposed campaign design, not an implemented
runner or proof of worker termination. Retain every timed-out original; longer
diagnostic replays keep separate identities and never replace its result.

## Precision, outcomes and stopping choices

Choose a precision objective and maximum runtime before finalizing sample size.
Count independently scheduled games/rotation blocks, not thousands of decisions
as thousands of independent outcomes. F4-E3-T1 must handle deck/pod/seat clustering,
draw scoring and multiplayer scores after the population is known.

Propose predeclared complete blocks with a fixed stopping schedule selected from
development/calibration variance and the desired interval width. If precision
cannot be achieved within the runtime cap, the result is inconclusive. Do not
stop because an observed win-rate curve looks favorable, or adapt the final test
schedule after examining candidate results. Sequential alternatives need their
own predeclared valid stopping/inference design.

Report normal wins/losses/natural draws separately from TIMEOUT, EXCEPTION,
rejected traces and unfinished schedules. Administrative draws are not draw
scores. Completed-game strength is conditional on completion; include reliability
for every assigned case and censoring sensitivity/bounds rather than a universal
strength claim from selected survivors. A favorable loss curve or lower callback
error count alone does not establish stronger whole-game piloting.

No numeric sample size, draw score, meaningful improvement margin, interval width
or reliability threshold is chosen here merely to complete a template. Those
values need the intended population, acceptable compute and claim. ST3 will keep
the decision register and campaign gates explicit; the draft can be delivered
without pretending these choices have already been made.
