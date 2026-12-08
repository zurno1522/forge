# F4-E1-T8-ST1: upstream mulligan policy dependencies

**Complete (scoped), source inventory.** Native qualification/backports remain
ST2. [Plan](Upstream-Mulligan-Policy-Review-Plan.md);
[source receipt](../assessments/F4-E1-T8/source-inventory.json).
Source-only classification makes no playing-strength or upstream-runtime claim.

Pinned upstream master: `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e`.
Merged #13098 is `4d1c49dfb093f1924e2d5dd4f9319951af7085ab`; merged #12809 is
`4772bbf95e8ff060ba4ea9cec75cb3d9a591461e`. Both are broad changesets. Inspecting
their actual patches prevents treating all current code as belonging to either.

| Policy / source evidence | Local difference and dependency | Disposition |
| --- | --- | --- |
| #13098 rule pending-count callback | Modern AbstractMulligan defaults cardsToBottomIfKept to zero; Houston overrides three. Local callback/diagnostics retain raw total; controller normalizes internally. | F3-E4-T7 owns explicit count/consumer migration. Do not import caller silently. T4 local compatibility fix stays valid. |
| Current classic bottom tally | Modern helper counts lands in its remaining copy once. | Completed F4-E1-T6 ports only tally; no duplicate defect/PR. |
| Current nonmutating classic bottom helper | Modern controller copies hand and exposes helper for hypothetical kept-hand scoring. Local native callback intentionally still mutates supplied view during selection. | ST2 qualification if this refactor is selected; input mutation, timing and frozen source/actual results need native controls. First introducing commit not established by scoped search. |
| Current classic kept-hand aura rejection | Controller evaluates actual hypothetical retained hand; ComputerUtil and smart keep reject only-land/creature-aura hands. Local copies lack these guards. #13098's ComputerUtil patch already has the aura guard in its context, so it did not introduce that guard. | ST2 retained-hand/threshold/aura qualification, with canonical count semantics reviewed. No new general keep strategy or blanket aura rejection. Origin beyond current source not established. |
| #13098 classic free-artifact source predicate | Local scoreHand treats any eligible zero-cost artifact as a land. Upstream requires isFreeManaSource: tap/self-sacrifice costs, castable card, fixed output and no unsupported activation/entry requirement. | Bounded independent ST2 candidate. It can be audited/backported without changing callback counts, smart scoring, input mutation or the broader mana planner. Needs native negative and genuine free-source positive controls. |
| #13098 smart opening-hand mana/land planning | ManaUnit pool models restricted/conditional output, activations, entry counters/energy, filters, sacrifice fodder and life decisions. LandPlanner and TapAi share dependencies such as free permanent enablers and land-entry payment decisions. | Broad coupled policy adoption remains unselected. Separate design and real helper/payment/land tests before adoption; do not label the whole patch one arithmetic correction. |
| #12809 modal spell/land cards | Patch changes smart land counts, colors, dredge exception, raw score and backside mana source discovery. Local OpeningHand lacks isMdfcLand. | Newly explicit ST2 policy gap, separate from artifact correction. Native front/back identity, actual mana ability and keep/bottom controls required before selecting backport. No new trace capability implied. |
| #12809 basic-land variants | Controller keeps Momir Basic/MoJhoSto/avatar hands before smart/standard dispatch. | Variant policy adoption unselected. Current F3 diagnostics deliberately exclude applied variants; do not manufacture SMART/STANDARD evidence for a new early bypass. Separate boundary inventory if selected. |

The #12809 patch changes basic-land variants and MDFC handling, but does not add
the current classic bottom helper or aura guard. Scoped PR queries for mulligan
with aura/artifact and classicMulligan identify overlap, not complete code history.
Issue references in comments or PR descriptions do not establish introduction.
The exact current blobs and relevant inspected patch hashes are in the receipt.

## Native qualification evidence to reuse

Current upstream OpeningHandTest includes landless free-creature/Phyrexian-spell/
Leyline cases; Mox Diamond/Opal/Amber, Chrome Mox, Lion's Eye Diamond,
Everflowing Chalice and Mox Tantalite negative cases; Mox Emerald/Lotus Petal/
Mana Crypt positives; one-land cheap-source controls; real two-London-redraw keep
service cases; and aura-only versus creature-present controls. These are proposed
regressions to adapt to the actual selected local unit, not tests executed here.

The local T4/T6 gates already prove their original raw-count/source/return
contracts. They do not qualify modern mana modelling, variant bypasses or changed
input mutation. Historic artifacts retain their original source/baseline IDs.

## Gap review and next increment

No new production code or tests are delivered by ST1. Review found the MDFC and
variant changes in #12809 and assigns them explicitly to ST2 rather than folding
them into #13098. No new upstream PR is appropriate for already merged work.

Select only the independent **classic zero-cost artifact source** audit/backport
next: reproduce scoreHand/wantMulligan on original native cards, preserve ordinary
land/source/threshold/no-land-library behavior, then port the reviewed predicate
only if confirmed. Smart source modelling, aura/retained-hand mutation, canonical
callback migration and variants remain separate, unselected runtime scope.
Worker containment implementation still awaits its explicit execution choice.
