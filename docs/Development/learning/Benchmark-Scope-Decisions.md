# Benchmark scope decisions and remaining design work

Owner: F4-E1-T1 charter decision reconciliation. This records the user's six
answers after the open-decision review. It updates project direction; it does
not run a campaign, implement a learner or assign numeric scoring weights.

## Accepted direction and its limits

| Topic | Recorded direction | Still to design |
| --- | --- | --- |
| D1 population | Four-player regular Commander is the primary target. General Magic heuristics can provide foundations; specific evaluation should suit a normal Commander pod. Prior regular-Commander-first instruction keeps Planechase excluded. | Exact rules/life/banlist snapshot and pod power/strategy range. Duels remain development checks, without multiplayer performance claims. |
| D2 initial generalization | Begin with known decks and known matchups. | New seed/schedule/partition identities before evaluation. Existing exposed runs remain development evidence. Transfer to similar cards/decks is a goal to investigate, not established capability. |
| D3 policies/opponents | User prefers deck/archetype-sensitive play and asks how fixed opponents relate to Monte Carlo settings. | Explain and design distinct per-deck strategy versus search resource settings. Exact heuristic/MC comparators, opponent mixture and configurations remain unselected. |
| Containment / part of D8 | User accepts benchmark-scoped game abandonment with externally supervised per-game processes. | F4-E4-T3 fatal propagation/completion/status/supervisor contract and implementation increments. The execution-scope approval blocker is removed; no engine-wide rewrite or repaired-runtime claim follows. |
| D4 hardware/resources | Personal use first, with an average-user hardware case considered if distributed. | Define a measurable reference environment, wall/memory/concurrency policy and calibration. No hardware specs, numeric limits, batch runtime or equal-effort claim was supplied. |
| D5/D7 success/advantage | Winning is the best outcome. Investigate how to assess good play and deck-dependent advantage. | Final metrics, uncertainty, acceptable improvement, weights and training objective remain open. No combined win/position reward or elimination-order scoring is selected. |

F4-E4-T3 is no longer blocked on scope permission. The current user request
prioritizes decision/design discussion before more isolated implementation, so
the next work is concrete contract design after this reconciliation. D6 corpus,
seat/start rotations and D7 analysis derive from the accepted multiplayer scope
and still-open opponent/resource choices. F5's family/objective remains separate.

## Deck-aware strategy and stable comparisons

An opponent's configuration comprises its deck, strategy/profile, search settings
and supported information policy. These can differ across the three opponents.
An aggressive token deck, a controlling spells deck and a combo deck need not
share tactical preferences or the same play horizon. A declared common resource
envelope can still permit different actual work and deck-specific strategy.

For attribution, hold each opponent's assigned configuration and any declared
distribution/schedule of opponent types stable across the compared focal pilots.
Rotate seats/starts as specified by F4-E2-T1. Do not replace or strengthen the
opponents only for one candidate. A later robustness study may deliberately vary
opponent policies with predeclared weights; that is a separate reported question.
Changing all four players at once instead evaluates a different population of pods.

Existing native DeckPlan, CommanderPlan and ComboPlan already provide archetype,
commander and combo heuristics. GameStateEvaluator and StrategicEvaluator contain
position/resource terms. These are reuse/audit candidates, not a new learner or
certification of four-player accuracy. For example, some strategic life terms
still reference 20 life and a weakest opponent: inspect applicability before
claiming they measure overall Commander advantage. No isolated weight retuning
is selected by recording these source facts.

## Card similarity and representation

F2-E1-T7 owns a proposed representation design: reuse engine card definitions
and existing native classifiers before inventing a parallel manual database.
Consider multiple functional roles (ramp, draw, interaction, sacrifice outlet,
payoff, finisher), ordinary card attributes and deck/commander context. A card
can fill several roles; a role does not certify that the card is currently
usable or substitute for native legality. A draw effect can become a win condition
in a particular deck, so a single fixed category or universal weight is inadequate.

Static identity/rules features, contextual roles and learned similarity are
distinct mechanisms to evaluate. No embeddings, taxonomy implementation or
new input schema is selected. Representations must obey the applicable permitted
view: knowing a matchup in the experiment manifest does not grant the policy
access to opponents' hidden hands or complete decklists. Any broader observation
requires its own F2 contract, versioning and eligibility work before training.

## Wins, position value and learning feedback

Keep three explicit outputs: actual game results for benchmark strength,
intermediate advantage estimates for diagnosis/search, and an independently
justified training objective. The user's interest in advantage does not select
weights or make an existing heuristic score a ground-truth label.

Recommend a win-oriented primary benchmark with completion reliability and
uncertainty reported separately. A full symmetry argument gives 25 percent only
for an exchangeable four-seat, single-winner population without draws; asymmetric
decks/pods have different expected rates. Compare a focal pilot against its own
matched baseline and opponent population rather than an unconditional 25 percent.
Timeout/abandonment/engine failure remains censored execution status, never a
natural win/loss or useful-play reward merely to complete the score.

A future value estimator could predict each player's eventual win probability
from permitted information under a declared opponent population. Until validated
and calibrated, describe current evaluator output as a heuristic position score.
Candidate factors include usable mana, deployable cards, board quality, available
interaction, commander/engine access, combo progress and opponents' immediate
winning threats. Context and multiplayer incentives can reverse their value.

To judge an action, compare alternatives from the same permitted decision state
using a qualified evaluator/search; report uncertainty and supported action scope.
A later board-score change alone mixes the action with draws, opponent choices
and hidden information. Winning a game does not prove every action was good;
a losing game can contain the correct action. Equal-seed rollouts do not guarantee
identical randomness after alternative policies diverge.

If intermediate rewards are later considered, F5-E1-T1 must justify them against
actual winning outcomes and test for exploitable proxies: accumulating tokens,
mana or cards indefinitely is not success by itself. No heuristic reward shaping
or reinforcement-learning architecture is authorized by this discussion.

## Dependency order and review

Before implementation: clarify deck-aware comparator design (F4-E1-T9), multiplayer
metrics/advantage boundaries (F4-E3-T1), hardware calibration/resource proposal
(F4-E4-T1), and the accepted containment contract (F4-E4-T3). Corpus design
(F4-E2-T1) can now use four players but cannot freeze final opponents/schedule
before the remaining choices settle. F2-E1-T7 and F5-E1-T1 constrain future
representations/objective; they do not reopen completed diagnostic coverage.

Review: D1 and containment permission are resolved; D2 is accepted for initial
scope. D3/D4/D5/D7/D8 are only partially specified and D9 remains unselected.
No unanswered preference was turned into a numeric parameter. Existing native
classifiers/evaluators and public/permitted-view limits have explicit owners;
no runtime changes, new experiment or test-only-for-coverage work is needed for
this decision record. Historical charter receipts retain their original source
and proposal status; this linked record supplies the current decisions.
