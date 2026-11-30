# Top-level Forge learning roadmap

This is the working five-priority project roadmap. The COV, HARD and OPT plans
are supporting workstreams; completing their numbered tasks does not complete
the corresponding number in this table. In particular, the recently completed
memory follow-up priorities 1 and 2 are profiler subtasks, not project stages.

| Priority | Work | Current status |
| --- | --- | --- |
| 1 | Record subordinate choices | Delivered for the audited target, mode, numeric/X, payment and related callback boundaries. Records include observed alternatives, chooser/stage, selections and explicit provenance where supported. Coverage is bounded; this is not every choice or an exhaustive legal-action space. |
| 2 | Define the training input/action contract | Substantial observation work is implemented through V29, with timing, perspective, omissions, candidate-coverage declarations and diagnostic associations. A complete model-facing contract for a supported decision family is still pending; all exported examples remain trainingReady=false. This is the next focus. |
| 3 | Expand decision coverage | Combat, reactive priority and mulligan decision families remain separate work. Committed engine facts, reactive search summaries or subordinate callbacks outside a main-phase parent do not establish their complete decision records. |
| 4 | Establish learning benchmarks | Existing test games, seeded comparisons and trace/resource studies provide useful evidence. A formal learning benchmark contract covering baselines, held-out decks/seeds, seat rotation, comparable budgets, metrics and timeout treatment remains pending. This design can proceed alongside priorities 2 and 3. |
| 5 | Build a narrow learned pilot | Not implemented. Start with one explicitly supported decision type, preserve engine legality checks and heuristic fallback, then train/version/evaluate the policy against the benchmark contract. This remains the last project stage. |

## Delivered foundation and its limits

[Decision records](Simulation-Decision-Records.md) and the
[observation roadmap](Simulation-Observation-Roadmap.md) document choice capture,
permitted inputs, execution/resolution linkage, exports, source accounting and
failure/censoring behavior. The [coverage plan](Simulation-Observation-Coverage-Plan.md)
records their supported boundaries and unresolved coverage. The
[performance follow-ups](Simulation-Observation-Followup-Protocol.md) and
[CPU reassessment](Simulation-Observation-CPU-Reassessment.md) retain deferred
measurement questions; they do not select another production optimization.

Priority 1's documented scopes can close while priority 2 remains incomplete.
Observed heuristic alternatives are not automatically legal-action masks.
Likewise, the [current option bindings](Simulation-Context-Bindings.md) establish
diagnostic associations, not permission to feed pool membership/count/order into
a model. Candidate rejection can describe strategic filtering or affordability
rather than engine illegality. Valid telemetry and causal joins alone do not
certify a training example or assign action quality from the eventual winner.

The current parent record covers own-main-phase play selection with an empty
stack. Supported subordinate callbacks can occur elsewhere, but this does not
complete priority 3. Game-event records of attackers, blockers or mulligans must
not be relabeled as observed choice alternatives.

## Next design work

Reconcile priority 2's existing implementation against explicit acceptance
criteria before adding new capture or learning code:

- Define permitted model inputs and supported timing/perspectives, including
  missing/truncated data and which diagnostic columns remain excluded.
- Specify each supported action domain, safe option/state bindings and how a
  chosen action maps back to an engine operation. Keep legality, affordability
  and heuristic preference distinct; do not infer complete alternatives.
- Define example eligibility and exclusions for ambiguity, unsupported contexts,
  interrupted choices, administrative timeouts, errors and post-outcome records.
- Identify important observation/meaning gaps for the supported family and give
  each remaining implementation gap an owner and completion test. Certification
  must be scoped/versioned; do not globally flip trainingReady.

Design priority 4 in parallel: identify heuristic/Monte Carlo baselines, deck and
seed partitions, seat rotation, resource budgets, outcome metrics and timeout
censoring. Existing functional regression games are not a substitute for a
predeclared learning evaluation protocol. The protocol should be usable with
current pilots before a learned pilot exists.

Priority 3 retains its own family designs and implementation/gap-review commits.
Priority 5 follows the applicable contracts and benchmark design; it does not
require claiming exhaustive knowledge of all Magic cards or replacing every
heuristic. Any narrower supported scope and remaining coverage must be explicit.
The learner, its training objective and policy adapter are still future work.
