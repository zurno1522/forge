# F4-E1-T8-ST2: classic free-artifact source increment

**Complete (scoped), bounded native audit/backport**;
[completion review](Classic-Mulligan-Mana-Source-Review.md). Contribution: stop the
classic baseline from treating an arbitrary zero-cost artifact as opening mana.
The [ST1 inventory](Upstream-Mulligan-Policy-Inventory.md) establishes that merged
#13098 already narrows scoreHand with OpeningHand.isFreeManaSource.

Reproduce through actual ComputerUtil.scoreHand/wantMulligan using original card
definitions and normal library proportions. Cover free nonmana creatures,
conditional/unusable/uncastable artifacts and genuine free sources; preserve
ordinary lands, existing low-hand stopping and landless-library controls. Check
the actual classic controller dispatch separately with smart disabled. Expected
keeps/rejections must come from explicit card requirements, not a copied scoring
formula. No mocked returned score or batch.

If confirmed, port only the reviewed free-mana predicate and its native script/
cost/entry checks, and use it in the existing zero-cost artifact filter. Keep
the original CMC/NeedsToPlay guard and existing land handling. Port supporting
private predicates at the same native helper boundary; do not rewrite smart
cheap-source scoring, mana pools, LandPlanner, TapAi, aura rules, MDFC handling,
callback counts, hand mutation or wire/input contracts. Correct baseline identity
must remain distinct from playing-strength improvement or learned behavior.

Validate before/after native cases, existing opening/keep/bottom/continuation
tests and relevant recording boundaries, then review the exact changes for
introduced/current gaps. A separately demonstrated predicate defect must be
fixed or assigned explicitly before completion; do not expand to arbitrary mana
availability or general script interpretation. Other ST2 policy subsets retain
their own adoption/design/native qualification gates.
