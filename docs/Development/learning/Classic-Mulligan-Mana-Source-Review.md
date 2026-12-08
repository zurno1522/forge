# F4-E1-T8-ST2: classic free-artifact source increment review

**Complete (scoped), targeted upstream backport.**
[Selected plan](Classic-Mulligan-Mana-Source-Plan.md);
[validation](../assessments/F4-E1-T8/classic-mana-validation.json).
The broader ST2 policy-adoption task remains open.

The native classic scorer counted eligible zero-cost artifacts as lands even
when they provided no usable opening mana. Twelve of 21 original native cases
fail before correction: free artifact creatures, conditional/unusable/uncastable
sources, the actual classic controller keep and a single-land conditional-Mox
case. Genuine free sources, ordinary lands, nonartifact controls, low-hand
stopping and landless-library behavior already pass.

Port merged #13098's scoreHand predicate plus its isFreeManaSource helper and
supporting script/entry checks from the pinned upstream source. Mana abilities
must have only tap/self-sacrifice costs, be castable as printed, have fixed
output and lack the rejected activation/entry requirements. Existing CMC and
NeedsToPlay filters remain. The three helper methods match current upstream
behavior; local comments/import placement are adapted. This is a conservative
opening-hand heuristic, not engine legality or a complete mana-availability
model. No new upstream PR should duplicate the merged correction.

All **21 new native cases** pass in the **360-case Maven gate**. Tests use real
ComputerUtil scoring and card scripts with ordinary library proportions, actual
keep/reject outcomes and unchanged hand identities. A native controller test
controls only its smart flag; it reaches the real standard scorer. Mox Emerald,
Lotus Petal and Mana Crypt remain genuine source positives; conditional Moxen,
Lion's Eye Diamond, zero-counter Chalice and suspended-only artifacts are negative
controls. Existing keep/bottom/source/continuation/collector/procedure/manifest
and storm regressions pass in the same gate. No campaign or strength measurement
is implied, and historical artifacts keep their original source identity.

Review checked the actual patch, helper dependencies, native cost/entry types,
source/return and mutation boundaries. No further demonstrated defect remains
in this selected classic increment. OpeningHand's existing smart cheap-source
heuristic is deliberately not rewritten. Broader smart mana modelling, MDFC,
auras/retained-hand helper adoption and variant bypasses stay with the separately
qualified ST2 subsets in the [dependency inventory](Upstream-Mulligan-Policy-Inventory.md).
F3-E4-T7 owns canonical count migration. F4-E4-T3 is blocked on worker-containment
execution-scope direction; D1/charter decisions still block a benchmark campaign.
