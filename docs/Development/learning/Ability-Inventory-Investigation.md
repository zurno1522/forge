# Incremental ability inventory investigation

F4-E4-T1-ST73y · Design review of the original Commander AI priority path

**Recommendation.** Keep the current rebuild. Defer a persistent
per-player inventory prototype. The most conservative inventory
could save only a small part of the measured fixed turn, and no
profile here measures its maintenance cost. A more aggressive
filter could omit a newly playable action. A legality check on
the remaining actions cannot recover an omitted choice.

## What the current controller builds

The review follows the source at b282beec2b5.

1. [AiController.getSpellAbilityToPlay](../../../forge-ai/src/main/java/forge/ai/AiController.java)
   collects sources for the acting player. [ComputerUtilAbility.getAvailableCards](../../../forge-ai/src/main/java/forge/ai/ComputerUtilAbility.java)
   adds the player's hand and graveyard, each nonempty library's
   top card in player order, the filtered command zone, all exile
   and the battlefield. This internal collection can include hidden
   cards. No new identities or metadata may flow to a pilot or trace.
2. [ComputerUtilCard.dedupeCards](../../../forge-ai/src/main/java/forge/ai/ComputerUtilCard.java)
   handles hand duplicates in encounter order. It tests the incoming
   card's perpetual changes, hand zone, owner and name. Changing
   the representative or order can affect later choices.
3. When responding to its own stack object the controller can
   return early for a combo or a forced line can bypass the copy
   check. Otherwise it can build the list early and pass if there
   is no copy spell. A nonempty early list survives to ordinary
   selection if that path continues. Other responses can return
   before ordinary enumeration. An empty working list at the
   ordinary site triggers getSpellAbilities. Preserve this control
   flow, including bypasses and the first matching copy spell.
4. getSpellAbilities walks the deduplicated cards, obtains possible
   abilities and removes redundant alternative costs when the base
   spell remains. Further AI filtering, worker evaluation and any
   search use the resulting list. The recorder ends before that
   filtering. A list with zero results can still require every check.

[Player.getCardsActivatableInExternalZones](../../../forge-game/src/main/java/forge/game/player/Player.java)
is another on-demand collection. It uses
[PlayerZone.getCardsPlayerCanActivate](../../../forge-game/src/main/java/forge/game/zone/PlayerZone.java)
and different filters and sources, including the stack and some
opponents' zones. Substituting it would change the candidate domain.

## What could be reused

| Proposed scope | Required refresh or invalidation | Work remaining |
| --- | --- | --- |
| Ordered source references per game and seat | Zone membership and order, library top, hand duplicates and perpetual changes, control, seat removal, face state, phasing and command exclusions | Resolve current card instances in native order. Run all rules and heuristics on them. |
| Structural descriptors for a card face | Split, modal, adventure, face-down and transformed states, copied effects, keywords and added or removed traits | Rebuild current effective abilities and player-dependent alternatives. No proven safe exclusion based solely on printed type. |
| Playability or an empty result | Phase, priority, stack, mana, costs, targets, permissions, restrictions and continuous effects, including other players' actions | Recheck in the current game. Do not persist a result across calls. |

[CardState.getSpellAbilities](../../../forge-game/src/main/java/forge/game/card/CardState.java)
assembles a collection on demand. [Card](../../../forge-game/src/main/java/forge/game/card/Card.java)
applies changes and keywords and can include other faces. Its
getAllPossibleAbilities sets the activating player and checks
canPlay and, where applicable, isPossible. [SpellAbility.setActivatingPlayer](../../../forge-game/src/main/java/forge/game/spellability/SpellAbility.java)
also updates related abilities. [GameActionUtil.getAlternativeCosts](../../../forge-game/src/main/java/forge/game/GameActionUtil.java)
can construct alternate hosts and stack copies and reevaluate static
effects. Even a player who moved no cards can gain a new option,
for example when another player removes a casting restriction.

An event-only index has a concrete gap. [Zone](../../../forge-game/src/main/java/forge/game/zone/Zone.java)
publishes ordinary membership changes, but reorder mutates the
list directly, forced removal can clear it without events and
shuffle uses onChanged. A listener for GameEventZone alone cannot
certify order or completeness. A prototype would need authoritative
invalidation at mutation boundaries or a full refresh on uncertainty.
Preserve existing event order, including shuffles before game start.

For any later experiment, isolate each game instance and actor.
Check current card incarnation and game timestamp, and separately
verify zone and order. Do not rely on the card ID or timestamp
alone. Drop all references on [restore](../../../forge-game/src/main/java/forge/game/Game.java),
restart, game end or observation failure. Start
[rollout copies](../../../forge-ai/src/main/java/forge/ai/simulation/GameSimulator.java)
with independent state. Keep the global [AiCache](../../../forge-ai/src/main/java/forge/ai/AiCache.java)
out of this path. Shared references to mutable cards or abilities
would risk crossing seat, game and simulation boundaries.

## How much work could disappear

The probe starts **after** gathering and deduplication. An index
that supplies identical cards still pays for the timed enumeration.
For an intentionally generous ceiling on direct gathering time,
start with controller time outside evaluation, remove land choice,
pre-cancellation handling and the measured enumeration exactly once.
The remainder includes unrelated work and scheduling. Use only
enabled post-warmup turns. Each row below contains 24 repeated
fixed turns, including both orders. Keep the runs separate.

| Run | Native elapsed | Enumeration retained | Remainder | Remainder / native |
| --- | ---: | ---: | ---: | ---: |
| ST73w original | 2,668.67 ms | 181.78 ms | 81.47 ms | 3.05% |
| ST73w reversed blocks | 2,810.11 ms | 165.58 ms | 79.43 ms | 2.83% |
| ST73w swapped builds | 2,587.05 ms | 184.61 ms | 81.84 ms | 3.16% |
| ST73x within-build | 2,394.78 ms | 207.42 ms | 81.75 ms | 3.41% |

Run [inventory_bound.py](../assessments/F4-E4-T1/turn-intervals/inventory_bound.py)
with Python 3.11 or newer to reproduce these figures. The ceiling
is conditional on retaining the measured enumeration and all other
known work. It bounds time in these observations, without predicting
a speedup, savings in copies or a full Commander game. The fraction
of empty lists supplies no evidence of safe cache hits.

The entire remainder averages 3.31–3.41 ms per fixed turn.
An inventory must save more than it spends on lookup, refresh,
maintenance, allocation and copying. Retaining each seat's ordered
sources duplicates shared battlefield and exile references, and
each live simulation would require its own storage or a rebuild.
Actual source time and net savings remain unknown.

## Conditions for reconsideration

Under F4-E4-T1, first qualify the clocks and show a measurable
source-gathering cost on representative boards. Only then consider
a separate prototype. Start in observation mode with native decisions
authoritative. Compare ordered source identities before enumeration.
For each implementation run enumeration once in isolated equivalent
states to avoid mutating the same abilities twice. Check ordered
ability identity by host incarnation, face, ability origin and
position, player, mode and alternative cost or permission. Preserve
duplicates, early passes and empty results. Check committed choices,
trigger and event order, next random draw and game-copy isolation.

Exercise hand duplicates, a zone change and return, a library
reorder, changing control, flashback and exile permissions, a
transformed face, a newly granted ability, an opponent changing a
restriction, stack responses, a restore and a rollout. A missing
candidate, extra candidate, order change, stale identity or hidden
information exposure disqualifies the shortcut. Keep the native
path on uncertain validity. Reconsider deployment only after a
separate cost comparison including maintenance and memory.
