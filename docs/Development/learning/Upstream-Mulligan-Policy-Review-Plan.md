# F4-E1-T8: additional upstream mulligan policy review

**ST1 Complete (scoped), source inventory**;
[dependency review](Upstream-Mulligan-Policy-Inventory.md). Contribution: identify
which merged policy changes would alter the baseline beyond the completed count
and tally corrections, before choosing a larger backport.

ST1 pins current upstream controller, rule caller, ComputerUtil, OpeningHand,
LandPlanner and TapAi sources. Inspect the actual merged #13098 patch and scoped
current PR/history searches; distinguish historical introduction from current
content when origin cannot be established. Classify classic kept-hand/auras,
free artifacts, smart helper/land planning, nonmutating bottom helper and basic
land variants. Trace their callback dependencies, input mutation and relevant
native test additions. No strategic preference is classified as a defect merely
because it differs, and no new playing-strength claim follows.

Deliver a source-pinned adoption/dependency matrix and gap review in a separate
commit. Canonical pending-count convention is F3-E4-T7, and corrected remaining
land tally is completed F4-E1-T6. Do not duplicate either or silently change
existing v1 diagnostics by importing a modern caller/helper.

ST2 native qualification/backport selection follows only after the intended
policy subset and prerequisites are settled. It must use actual controller/rule/
policy regressions, relevant upstream examples and any before/after source
artifacts needed for a selected change. A wholesale OpeningHand/LandPlanner/
TapAi rewrite, new keep strategy or changed input mutation is not selected by
this inventory. If no bounded independent correction is established, retain
ST2 as Planned/Blocked with explicit reasons rather than manufacture tests of
unadopted upstream code or claim the full task complete.
