# Planning and execution rules

The [five-feature roadmap](../Simulation-Learning-Roadmap.md) is the project
entry point. These files are design and work records in the repository, not
external tickets. Future work must have a concrete place in this hierarchy.

## Hierarchy and stable identifiers

| Level | Meaning | Example |
| --- | --- | --- |
| Feature | One of the five agreed project outcomes; its number also records its priority. | F2: define the training input/action contract |
| Epic | A bounded capability contributing to that feature. State its contribution, deliverable and acceptance criteria. | F2-E3: model-facing action domains/bindings |
| Story | A user/consumer-visible outcome, with observable acceptance criteria. | F1-E2-S2: observe mode alternatives and actual selection |
| Task | An engineering or design deliverable when a user-story formulation would be artificial. Stories and tasks are alternatives at the same level. | F2-E3-T1: audit the input/action contract |
| Subtask | A necessary part of an existing concrete story/task, not a new project priority. | F2-E3-T1-ST1: inventory the contract evidence |

IDs remain stable when scheduling changes. Do not reuse an ID for a different
scope or invent another bare numbered priority list. A story/task has one primary
parent epic. Shared dependencies link to that owner rather than duplicating the
same completed implementation under several features. An epic is justified by
the feature outcome it supplies, not merely by a class/module name.

Existing COV/HARD/OPT IDs, commits, assessments and fixtures remain valid technical
references. The [legacy work map](Legacy-Work-Map.md) gives their primary homes.
This migration does not renumber historical evidence or rewrite its measured scope.

## Status means delivery of the named scope

| Status | Meaning |
| --- | --- |
| Planned | Identified, with implementation or material design decisions still outstanding. |
| Ready | Concrete acceptance, dependencies and validation are settled for the proposed scope. This is not permission to start it. |
| In progress | Work has started under an explicitly selected task/scope. A partially implemented feature can use this status even when no task is currently active. |
| Complete (scoped) | The named deliverable and its acceptance are evidenced, with limitations and remaining work assigned. |
| Deferred | Deliberately unscheduled; record why and what would justify resuming. |
| Blocked | A named prerequisite or decision prevents completion; identify it. |

A completed design task does not mean its design has been implemented. A passed
fixture does not certify every workload. A completed observation epic does not
make a dataset training-ready. Parent completion requires the parent's own
acceptance, not just a count of closed children. State design and implementation
scope in the item itself rather than using a single ambiguous 'done' flag.

## When to create detail

Define feature and epic outcomes now. Create stories/tasks when work is selected,
when a concrete dependency/defect needs ownership, or when backfilling actual
completed work. Decompose into subtasks only when they are independently useful
for execution, review or validation. Do not manufacture a speculative inventory
of every card handler, model layer or future implementation file.

A story/task selected for execution must state:

- Its feature/epic, problem and contribution to that parent.
- Its concrete deliverable and included/excluded behavior.
- Dependencies and unresolved decisions, with responsibility for resolving them.
- Observable acceptance criteria and meaningful validation appropriate to it.
- Expected evidence and an initial gap/limitation statement.

Use existing source contracts as references, not as an excuse to leave acceptance
implicit. Tests should exercise the unit's behavior and failure boundaries; do
not add tests solely to mirror an implementation or inflate a count. For a
documentation-only task, link/consistency review can be sufficient validation.

## Execute only the selected work

The [execution plan](Execution-Plan.md) names the active authorization envelope,
the current work and proposed next items. A planned epic or a list of all five
features does not authorize implementing everything beneath it. Earlier
autonomous instructions for completed COV/OPT batches do not silently activate
new learning, benchmark-campaign or coverage implementation work.

Before starting a selected task, reconcile its current code/evidence/dependencies
and record its scope. Continue routine work and fixes already within that scope
without repeatedly requesting permission. A new feature outcome, training
objective, policy authority, unsupported decision family or material schema/
visibility/budget change outside the selected plan needs an explicit plan update
and user direction before dependent implementation. Record the decision and its
consequences; do not choose it implicitly in code.

After each story/task or independently committed increment:

1. Validate its actual acceptance and review the changed code/design for gaps.
2. Fix demonstrated current/earlier-scope defects before proceeding. Record any
   follow-up commit against the same owner; avoid mixing unrelated changes.
3. Give remaining gaps a named owner, status and completion/decision condition.
   If no existing epic fits, propose the parent scope change before starting it.
4. Update status, evidence and the execution plan. Keep separate reviewable
   commits for independently completed tasks/design items.

No new external tickets, database or tracking service is required. These Markdown
records and their technical evidence are the durable source of project intent.

## Source-of-truth order

Use the feature roadmap for outcomes/order, feature files for epic acceptance,
and the execution plan for selected work. Refer to linked source/design contracts
and assessments for technical facts at their declared revision. Older technical
documents may contain historical 'next' or 'in progress' prose: those sentences
do not override the current hierarchy, authorize new work, or upgrade old data.
When facts conflict, inspect the implementation/evidence, record the discrepancy
as a task/gap and reconcile the plan rather than silently choosing a new order.
