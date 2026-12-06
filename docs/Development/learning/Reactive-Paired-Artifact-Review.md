# F3-E3-T3-ST4: paired reactive artifact review

**Complete (scoped).** Producer `30f329665de`, clean repository, heuristic native
CLI games with full and filtered output from each same execution.
[Receipt](../assessments/F3-E3-T3/actual-validation.json),
[two actual linked examples](../assessments/F3-E3-T3/reactive-examples.json), and
[controlled native reproduction](../assessments/F3-E3-T3/NativePriorityArtifact.java).

| Evidence | Native result | Reactive parents | Linked successful actions |
| --- | --- | ---: | ---: |
| Constructed Trace Green / Trace Red, seed 12121 | NORMAL, turn 8 | 282: 277 null, 5 nonnull | 5 spells |
| Regular two-player Commander Doctor Who / Ur-Dragon, seed 12122 | NORMAL, turn 8 | 288: 287 null, 1 nonnull | 1 ability |

Both games have complete root source/receipt cutoffs: entered, prepared, returned,
finished, publication attempts/returns and collector receipts agree with actual
parents; no root observation failures or saturation. All six actions have native
execution and stack-added/resolved/removed links. Target-choice origins remain
explicitly unknown. These are two diagnostic games, not a strength comparison,
held-out corpus, CPU benchmark or learning experiment. Commander does not activate
Planechase; its deck's stored plane section does not change that format selection.

All six supported entry windows occur: own premain, own/other combat, other end,
other empty and nonempty stack. No own-main empty-stack question becomes reactive:
51 Constructed and 59 Commander V1 parents retain their existing family. All
570 reactive rows remain outcome-ineligible, with null labels and
trainingReady=false; examples.jsonl excludes them. No inputContext/observation is
borrowed from the draw family. All 564 null causes remain UNKNOWN and candidate,
stage and worker projections remain unavailable pending the owned T4 probes.

Full and filtered dataset.jsonl, choices.jsonl, examples.jsonl and validation.json
are byte-identical within each accepted pair; reactive audit and root accounting
also agree. Initial shuffles still precede GAME_STARTED. Standalone unsupported
omissions are 40 and 7 respectively. That existing combined UNCLASSIFIED bucket
includes unsupported paths and planning suppression; it cannot be represented as
an exclusive count of reactive planning children or reconstructed boundary names.

## Controlled native boundaries

Six separate fixtures call the real configured AI and collector/run modules.
They use explicit collaborator faults, a constrained remaining observation budget
or unsupported request metadata; their administrative draw/timeout finalization
is not evidence of actual wall-clock expiration.

| Fixture | Observed result and contract |
| --- | --- |
| Wait | COMPLETED / NULL_LIST / UNKNOWN; no synthetic action. |
| Outer expiry | Actual outer Expired catch gives AI_TIMEOUT / NULL_LIST; callback returns rather than throws. |
| Native error | Original native exception escapes; ERROR / NOT_RETURNED, one callback throw, no observation failure. |
| Budget prefix | Original nonnull list still executes its spell; capture is PREFIX / BUDGET_EXHAUSTED and registers no aliases. |
| Unsupported request | Original callback returns; entered/omittedUnsupported=1, no invented parent or input capture. |
| Observation expiry | Optional entry getter fails; policy stays COMPLETED / NULL_LIST, observationFailures=1, finalization aborts. Already-written parent receipt remains 1. |

Seven full/filtered pairs export successfully: the two real games and five
controlled fixtures. The observation-failure pair deliberately lacks
GAME_EXECUTION_FINISHED after failed finalization. Current strict export refuses
both before publishing artifacts, reporting the missing execution finish; this
is the intended incomplete-trace boundary, not an AI timeout or a valid training
sample. Do not relax validation or fabricate an execution finish to accept it.

The pre-reactive reader at `ef3ecf67be2` refuses all sixteen new streams at their
headers before publishing artifacts. Earlier ST1 evidence still owns 37 prior
inputs / 258 unchanged export artifacts; this review does not count the same
full/filtered game as independent evidence. Original raw inputs and exports are
losslessly gzip-archived after SHA-256 verification; archive paths, original
hashes, commands, deck hashes and reproduction hashes are in the receipt.

## Gap disposition and next work

No new producer/reader/link/cutoff defect was demonstrated by these artifacts.
A native complete-empty return did not occur: capture/protocol/publication unit
tests cover its distinction from null and an unknown prefix, without claiming a
fabricated native branch. Lifecycle, emitter, stale-generation, sampling and
resource boundaries retain the linked module-test scope; these games do not
certify every rare path.

F3-E3-T3 is Complete (scoped). F3-E3 and F3 remain In progress. The next selected
item is F3-E3-T4-ST2, coordinator stage/pass-cause evidence, with a source inventory
recheck and a bounded implementation plan before editing. Candidate/check and
worker-receipt probes follow under T4; final actual branch/resource manifest is
T5. Broader planning-child lineage is T6, reactive model inputs/eligibility are
F2-E1-T5, and native worker termination/mutation remains F4-E1-T5. No broader
learning permission, campaign, worker-policy correction or optimization is added.
