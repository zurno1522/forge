# First four-player Commander comparison

F4-E1-T9 chooses a working native comparison for development. The question is
whether enabling standard flat Monte Carlo refinement improves the focal pilot's
win rate in one declared matchup under common operating limits. First qualify the
same machinery with H at all four seats in both arms. A learned pilot is a later
comparison.

| Assignment | Focal deck A | Opponent decks B, C and D |
| --- | --- | --- |
| Control | H | H on each deck |
| Treatment | M | The same H instance configuration follows each deck through rotation |

H and M both use the shipped Default profile on the same build. Set the game MC,
max and lite defaults off, the controller max and attack overrides false, and
the controller MC override false for H and true for M. This compares default
spell/response refinement with attack search disabled in both. Keep the native
smart mulligan, land planning, deck plan and all profile-derived gates/budgets.
For example, the inspected Default.ai supplies 5 candidates, 4 rollouts per
candidate and 450/2000 ms decision/turn ceilings. These describe this profile
revision. Record its digest, inherited AiProps defaults, effective per-seat
settings and pauses/fallbacks at qualification. A new build or budget starts a
new comparison. Deck-specific search tuning is a possible later experiment.

| Strategy and information | Treatment in this comparison |
| --- | --- |
| Own list and plan | H and M use existing native choices. DeckPlan reads the player's deck, CommanderPlan uses commander plus supporting cards and ComboPlan recognizes particular lines. The same H settings can therefore produce different play across three decks. |
| Unknown or unusual matchup | Use native defaults and supported public information. An incomplete plan (e.g. the Doctor Who deck's casts from outside hand) is recorded as a limitation. The harness supplies no opposing list, inferred archetype or answer in hand to a controller. |
| Pickup-game knowledge | Public commanders and observations, no personal history or added pregame claims in the first condition. The experimenter can know all four lists. New knowledge features require F2-E1-T8. Native engines retain their own information pathways, which need auditing before a human-equivalent knowledge claim. |
| Future learned policy | Use only F2-qualified inputs at the supported choice boundary. A native evaluator's access to a Game does not grant that access to a model. |

Select the four exact lists at corpus qualification. Record expected routes to
win, interaction, speed and the [purpose of the pod](Commander-Corpus-and-Rotation.md#benchmark-purpose).
Explain the matchup pressure for a challenge pod or the evidence of comparable
power for a balanced pod. Use
all-H development games to investigate severe mismatch, timeouts or a pilot
unable to execute a deck's plan. Equal win rates are neither expected nor a
selection target. Log substitutions and reasons, then freeze all four identities
before examining held-out outcomes. The claim covers this focal deck and pod.

**Review.** SimulateMatch accepts per-seat profiles but its MC switch is global.
The Constructed A/B harness installs controller overrides, but its two-seat name
mapping cannot bind a four-player match. F4-E4-T1 must bind by registered
participant, report actual settings and retain zero-exposure assignments. F4-E2-T1
owns paired seeds, rotations and actual starts. A common resource ceiling can
bind differently across arms. F4-E3-T1 owns the resulting censored outcomes.

[Native controls and source links](Benchmark-Evidence-Inventory.md) ·
[Default profile](../../../forge-gui/res/ai/Default.ai) ·
[DeckPlan](../../../forge-ai/src/main/java/forge/ai/simulation/DeckPlan.java)
