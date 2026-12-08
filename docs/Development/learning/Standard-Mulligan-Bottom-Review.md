# F4-E1-T6: standard mulligan-bottom review

**Complete (scoped), targeted upstream arithmetic backport.**
[Selected plan](Standard-Mulligan-Bottom-Audit-Plan.md);
[validation and provenance](../assessments/F4-E1-T6/validation.json).

The native standard loop removes previous selections from the received hand
before each iteration. Subtracting selected lands again understates the remaining
land count. A seven-card hand of five Forests and two creatures, returning three,
bottomed two lands and a creature although its existing preference calls for three
lands. Six of the initial eleven native cases fail before the correction: five flooded
hands and the real source/context counterpart. Five controls already pass.
The final fourteen-case unit run adds seven/six/five-card input controls and
passes; the two complementary Maven gates pass 219 and 117 cases.

Use landsInHand.size directly. Pinned upstream master
`7940c81b91f53c965dad5bc7a26bdf43a6ffa72e`, PlayerControllerAi blob
`d43010b1ab213cdc2383c2d7bdfc962ba4cd97a0`, already uses that tally in
classicMulliganBottomCards. This is an existing upstream correction, not a new
upstream defect proposal. The source pin establishes the corrected behavior;
it does not establish which commit first introduced it. Merged PR #13098 changes
the keep-rule boundary and other mulligan policy, but its patch does not change
PlayerControllerAi. Those changes are not provenance for this particular line.

The modern upstream helper also copies the supplied hand. That refactor is not
part of this backport. Local input mutation, desired-land preference, scry/worst
selection, card order, native return references, smart/fallback dispatch and
observation lifecycle stay intact. No schema, engine ordering or count convention
changes. This policy correction creates a different baseline source identity;
the tests do not establish stronger play or learning improvement.

The tests run the original controller with only its smart-policy flag controlled.
They check actual batch composition, exact original references, identity uniqueness,
kept-card membership, the unmodified player hand and the existing input mutation
timing. Zero, full, land-only, spell-only and larger valid batches are controls.
The contextual case uses an actual London procedure and real source recorder:
STARTED retains all seven original references after the input shrinks, the one
COMPLETED batch matches actual selections, and STANDARD evidence has the same
choice ID. No mocked batch or synthetic wire fixture supplies the expected result.

Post-change review found no remaining demonstrated defect in this item. Invalid
request normalization and new land strategy remain excluded. F3-E4-T7 owns the
canonical pending-count contract migration; F4-E1-T8 owns other upstream mulligan
policy changes. F4-E1-T5 worker-lifecycle audit follows before affected baselines.
Population D1 and campaign/resource choices remain unresolved.
