# F4-E1-T6: standard bottom land accounting

**Complete (scoped)**; [completion review](Standard-Mulligan-Bottom-Review.md).
Originally reprioritized directly after T4 and before T5.
Contribution: remove a demonstrated arithmetic distortion from the standard
mulligan baseline. No new learning/campaign, land-preference strategy or schema.

The standard loop removes prior selections from the received hand at each
iteration. Audit whether counting lands in that already-reduced hand and then
subtracting selected lands again understates the actual remaining lands.
Check pinned upstream/current PR supersession before correction.

Reproduce through the original native controller with smart policy disabled:
mixed hands requiring several land removals, seven/six/five ordinary stopping
points, zero and full-hand counts and a larger valid hand/count. Assert actual
selected identities, uniqueness, land/spell composition, unselected references
and the existing input-view mutation timing. No mocked returned batch or copied
new formula as the test oracle. Preserve the existing desired-land preference,
scry/worst-card behavior, ordering and batch question semantics.

Where recording is exercised, use the actual source/controller context and prove
entry precedes mutation and result matches the actual native batch, with no
extra per-card policy choice. Existing bounded capture/lifetime/engine/collector
regressions must pass. Invalid request normalization, a new desired-land formula,
full replacement/strategy modelling or a legal-action-mask claim is excluded.
Record any separately demonstrated concern with an owner before proceeding.

After review, fix only the current double count with a native regression-backed
commit and source/PR provenance. Retain prior artifacts' baseline identities;
better playing strength is not established by arithmetic tests. T5 worker audit
and pending charter choices remain separate.
