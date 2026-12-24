# Benchmark scope decisions and remaining design work

Owner: F4-E1-T1 charter decision reconciliation. This records the user's six
answers after the open-decision review. It updates project direction; it does
not run a campaign, implement a learner or assign numeric scoring weights.

## Accepted direction and its limits

| Topic | Recorded direction | Still to design |
| --- | --- | --- |
| D1 population | Four-player regular Commander is the primary target. General Magic heuristics can provide foundations; specific evaluation should suit a normal Commander pod. Prior regular-Commander-first instruction keeps Planechase excluded. | Declare the [benchmark purpose](Commander-Corpus-and-Rotation.md#benchmark-purpose). Require comparable Bracket 3 Clash play for balanced pods only. Exact lists, rules/life/banlist snapshot and matchup remain for corpus qualification. Duels remain development checks, without multiplayer performance claims. |
| D2 initial generalization | Begin with a fixed, known pod. Then rotate comparable opponents and measure transfer to separately reserved families. | New seed/schedule/partition identities before evaluation. Report each population separately. Existing exposed runs remain development evidence. Transfer to similar cards/decks is a goal to investigate, not established capability. |
| D3 policies/opponents | User prefers deck/archetype-sensitive play and asks how fixed opponents relate to Monte Carlo settings. | The [initial comparison](Commander-Pod-Comparison.md) freezes three H opponents and varies standard MC only at the focal seat. Alternative mixtures remain separate. |
| Containment / part of D8 | User accepts benchmark-scoped game abandonment with externally supervised per-game processes. | F4-E4-T3 fatal propagation/completion/status/supervisor contract and implementation increments. The execution-scope approval blocker is removed; no engine-wide rewrite or repaired-runtime claim follows. |
| D4 hardware/resources | Use Codex for staging and testing, with its allocation as the single-game benchmark reference. Select release platforms and hardware guidance using evidence from the intended deployments. | Three visible logical CPUs, two CPUs of sustained quota, 8 GiB environment limit, one game at a time. [Calibrate the matchup](Commander-Runner-Qualification.md#resource-calibration) before setting performance targets. |
| D5/D7 success/advantage | Winning is the best outcome. Investigate how to assess good play and deck-dependent advantage. | Final metrics, uncertainty, acceptable improvement, weights and training objective remain open. No combined win/position reward or elimination-order scoring is selected. |

F4-E4-T3 is no longer blocked on scope permission. The [execution plan](Execution-Plan.md) now records the development runner and remaining campaign gates. D6 corpus,
seat/start rotations and D7 analysis derive from the accepted multiplayer scope
and still-open opponent/resource choices. F5's family/objective remains separate.

## Practical evaluation and campaign scope

The owner accepts development, qualification and confirmation levels. Aim
for a useful evaluation in one or two weeks with time reserved for other PC
use. The owner prioritizes [repeatable Monte Carlo decisions](Adaptive-Search-Budgeting.md#decision-repeatability-targets)
over that calendar target when planning a run. For a full run of
roughly 14,000 to 15,000 games the goal is at least
13,000 verified results. The [worked examples](Commander-Outcome-Analysis.md#planning-an-evaluation-for-a-weekly-pod)
separate this yield from statistical confidence. No specific improvement
threshold, confidence level or fixed failure percentage has been chosen.

Use [file-based campaign progress](Commander-Campaign-Lifecycle.md) and
pause between games. Retain common resource limits, separate diagnostics
and distinct timeout causes. The design keeps midgame restoration and
automatic recovery across a reboot outside the initial scope.

## Benchmark setup

Guided setup is acceptable for the first pass. The existing [Windows
walkthrough](../../../tools/commander-benchmark/Windows-First-Run.md) covers
installation and running a supervised game through WSL2.

The preferred follow-up under F4-E4 is a single setup command. It should detect
the execution environment, reuse installed prerequisites and install missing
ones on supported hosts, prompting when administrator approval or a restart is
needed. Running setup again should pick up where it left off. Check readiness
for a supervised game independently of the crash-recovery capabilities needed
for unattended batches. Linux and Windows through WSL2 are the initial proposed
paths. The macOS execution path remains open.

## Deck-aware strategy and stable comparisons

The user accepts the layered deck-profile direction (general strategy, engines,
winning routes, card roles and search settings). Exact schema, classifiers and
parameters remain design work. Their follow-up asks whether one deck has one
pilot and whether pilots themselves are categorized; that question does not
select separate learned weights for every deck or multiple mandatory pilot styles.

Use explicit proposed terminology: a pilot instance controls one player's deck
in a game; a pilot policy/version is the decision-making implementation that can
be reused across instances; a deck profile supplies strategy/context. Comparing
baseline and candidate on one deck means assigning different policy versions
in separate games, not two pilots making competing decisions for one seat.
F4-E1-T9/E4-T1 must identify policy method/version, configuration and assigned
deck separately. Deck archetypes and policy identity are different dimensions.
F5-E1-T1 still decides shared deck-conditioned versus deck-specific learned
weights; no one-model-per-deck architecture is inferred from a seat assignment.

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

## Familiar-pod knowledge and uncertainty

The owner accepts familiar challenge pods for development and matchup-specific
comparisons. A separate balanced pod needs evidence of comparable power.
Freeze the intended purpose and lists before evaluation. Both use the same
public-information rules. Regular pod members may know an opponent's
winning plan and likely key/game-changing cards without knowing the full current
99. Record this as the intended familiar-pod scenario for design, not permission
to read current hidden deck state or to assume remembered cards are still present.

The user further clarifies that this knowledge is also relevant to LGS pickup
games with strangers. Format experience and publicly visible commander/card
knowledge are a baseline source of strategy and likely-card expectations;
personal familiarity is optional additional evidence, not a prerequisite for
opponent modelling. Knowing a commander's printed abilities is a fact, while
inferring which of its possible strategies this particular deck follows is a
belief that can change as play unfolds.

Distinguish general format/commander knowledge, public pregame disclosures of
power or winning routes, private historical familiarity, and current-game
observations. A pregame statement is a sourced player claim that may be approximate
or incomplete, not an automatic verified decklist or knowledge of current card
locations. Publicly shared claims can be available to the whole pod, while
private memories/observations retain their observer boundaries. No natural-language
negotiation system or automatic trust weighting is selected by this distinction.

F2-E1-T8 owns a proposed knowledge contract distinguishing current observed facts,
general commander/archetype priors, and observer-specific familiarity from approved
earlier games or explicitly declared pregame knowledge. Each remembered/inferred
claim needs a source and uncertainty/staleness meaning. A previously seen card
is evidence about possible deck contents, not proof it is in the current deck,
hand or a particular library position. Deck updates may invalidate old beliefs.
An unobserved card is not thereby absent. Inference from public clues is allowed
only under its declared contract; the actual hidden list is not a lookup oracle.

Knowledge is local to the observing pilot: one participant's private observation
or familiarity must not silently become the whole pod's shared knowledge. Public
current-game reveals can update supported beliefs; a card revealed earlier need
not remain in its revealed location after subsequent game actions. Opponents'
strategies and willingness to answer a shared threat remain uncertain even when
their general plan is familiar. A pilot may prepare for a likely answer without
claiming the opponent currently holds it.

F4-E2-T1 must bind the declared familiarity condition and starting knowledge to
each observer before comparisons. Proposed initial qualification gives compared
policy versions equivalent starting information and keeps hidden runtime changes
from rewriting their priors. Priors must be sourced without inspecting the
upcoming hidden decklist or future test outcomes. Cross-game memory updates,
if later enabled, require an explicit adaptation/history protocol and partitions;
they are distinct from ordinary within-game observation and model-weight updates.

Review distinction: unfamiliar, publicly inferred and historically familiar
opponents are different evaluation conditions. Public pregame-disclosure scenarios
must also be explicit; a disclosed scenario input is different from silently
deriving an opponent profile from its hidden current list. Pickup-game knowledge
must remain useful without an opponent's identity or any personal history.
Exact prior construction,
confidence/decay, memory representation and update rules remain design choices.
No new runtime feature, model input eligibility, exact card-count probability or
online-learning mechanism is selected. Validate future contracts with stale or
wrong memories, changed hidden lists, asymmetric observers and future-information
refusal rather than tests that simply reproduce a supplied hidden decklist.

## Wins, position value and learning feedback

**Accepted design principle:** the user explicitly agrees to keep outcomes and
action assessments distinct. Keep three explicit outputs: actual game results for benchmark strength,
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

The user's multiplayer counterexample adds a required contextual evaluation:
eliminating an opponent reduces competition but also removes that opponent's
potential interaction with the remaining players. A mono-black player may be
able to eliminate a weak green/white player while another white/blue player's
enchantment hinders the pod. Whether to eliminate now depends on the full
continuation, including the weak player's chance and incentive to answer the
enchantment, their opportunity to act, the benefits they gain if it is removed,
the cost/exposure of eliminating them, and the remaining players' winning threats.
Preserving that player is an option with costs and uncertainty, not a general
instruction to spare weak opponents. Eliminating them is likewise not an
unconditional advantage bonus or a reward for the pilot independently of winning.

F4-E3-T1 owns diagnostic specification/validation of these competing interests;
F4-E1-T9 owns declared opponent behavior assumptions; F5-E1-T1 owns any future
learned action/value objective. Opponents retain their own win-oriented incentives:
potential shared benefit is not an alliance or an obligation to help. Colors and
archetypes are uncertain capability priors, not proof of a specific answer in
hand; public/revealed evidence and actual timing/mana constraints matter. Known
matchup manifests do not authorize hidden-hand/deck access. Mono-black is not
assumed categorically unable to answer an enchantment.

Future meaningful scenario qualification must include both directions: eliminating
the weak player improves the focal player's prospects, or preserving them retains
valuable interaction against a stronger rival. Include answer availability,
timing, incentives and recovery/exposure variants under the supported permitted
view. Do not manufacture fixed action labels from colors or require the pilot to
save the weak player in every version. No payoff matrix, numeric probability,
new heuristic, negotiation protocol or cooperation reward is selected here.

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
