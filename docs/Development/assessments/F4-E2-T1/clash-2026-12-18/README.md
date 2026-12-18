# Clash development lists, December 18, 2026

F4-E2-T1-ST6 archives the [candidate inventory](inventory.json) for the
[fixed-pod review](../../../learning/Commander-Corpus-and-Rotation.md#clash-development-and-field-testing).
All 16 lists are exposed development material. The 12 commander families are
a minimum grouping for tracking related revisions. Different commanders can
still share strategies. No family here qualifies as unseen.

## Reading the snapshots

- `average-` files are EDHREC Bracket 3 average decks. Each source count
  describes the page at retrieval. It measures neither power nor confidence
  in bracket classification.
- `individual-` files are individual EDHREC deck previews for Isshin,
  Y'shtola and Teysa. Their list IDs differ from the corresponding averages.
- `owner-` is the regular Commander version of the
  [original Doctor deck](../../../../../tools/decision-records/hardening/decks/doctor-who.dck).
  Both commanders occupy one seat. The ten planes remain in the original.
  The average and owner lists share 69 of 100 cards counting the smaller
  quantity of each name, including the two commanders and 22 lands.

The inventory groups files in sets of four in inspection order. Only the
first four form the proposed average pod. To examine the owner's build,
replace the first file with the fifth and keep the other three fixed.
Neither substitution nor source popularity qualifies a pod for evaluation.

## Rechecking a revision

Keep this snapshot immutable. Record changes in a new snapshot with the new
source and reason. Forge chose the printings, which may differ from source
artwork. The file hash covers the exact UTF-8 bytes with LF endings. Run the
desktop `forge.view.CommanderBenchmarkChild --inspect` with a fresh JSON
output path and four absolute deck paths, as in
[prepare_first_run.py](../../../../../tools/commander-benchmark/prepare_first_run.py).
Use the desktop module as the working directory. Compare each registration
by seat using [schedule.digest](../../../../../tools/commander-benchmark/schedule.py)
on the participant's `deck` and the corresponding format check's
`resolvedPrintings` for `deckSha256` and `printingsDigest`, respectively.
The classpath digest uses the same function on the ordered array of JAR
SHA-256 strings. The inspection used the [convoke replay AI JAR](../convoke-replays.json)
and the [previous eight resource trees](../resource-tree-check.json).
Repeat inspection under the actual build before launching a comparison.

## Inspection and identity review

All 16 lists reloaded with 100 cards, 40 starting life, no conformance
problem and no card outside the loaded Commander format. The source names
and quantities matched by section. All resolved printings matched the
earlier inspection. No strength or in-game behavior was tested.

The original Doctor registration in the [independent controls](../independent-rotations.json)
has a different deck hash because the full registration includes Planes.
We compared the Main and Commander sections directly, including printing
requests, art indexes and quantities. Both sections matched. The owner's
`sameRegularPoolAs` entry links that prior exposure. Keep the exact hashes
for execution and use the shared playable pool for the split audit. The
average Doctor has a different playable pool in the same family.

## Bracket review flags

Game Changers use the [December 14 guidance](../../../learning/Commander-Corpus-and-Rotation.md#december-2026-expectations-and-pod-selection).
The average Doctor has Jeska's Will. The owner's list has none. The
following possible interactions in averages warrant separate play review.

| List | What to check |
| --- | --- |
| Krenko | Staff of Domination with Howlsquad Heavy can generate unlimited red mana at max speed with at least five Goblins and Heavy able to tap. |
| Atraxa | Vorinclex, Monstrous Raider can double both Vraska, Betrayal's Sting's starting loyalty and poison from her ultimate. |
| The Ur-Dragon | Dragon Tempest can turn a successful Ancient Gold Dragon hit into a large burst depending on the die roll. |
| Meren | Recurring Spore Frog can repeatedly deny combat damage. |
| Meren and Teysa | Liliana, Dreadhorde General's ultimate can remove most opposing lands. |

The review is incomplete for combinations and intent. Retain the original
cards and investigate the actual frequency and role of these plays before
selecting any such list. The inventory gives no win estimates.
