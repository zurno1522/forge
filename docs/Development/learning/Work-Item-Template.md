# Story/task record template

Copy only when a concrete story/task is needed. Keep its record under the owning
epic in the feature file, or link a separate design file when its size warrants
one. Existing technical contracts remain evidence, not duplicated prose.

```markdown
### F2-E3-Tn — Specific deliverable

- Type: Design task / engineering task / story (choose one).
- Parent: F2-E3; link the feature/epic definition.
- Status: Planned / Ready / In progress / Complete (scoped) / Deferred / Blocked.
- Contribution: What part of the epic's outcome this delivers.
- Problem/evidence: Current behavior, source references and why work is needed.
- Deliverable: Concrete artifact or observable capability.
- Scope: Supported families, callers, perspectives, phases and versions.
- Exclusions: What this item does not establish or change.
- Dependencies/decisions: Named prerequisites, unresolved choices and their owner.
- Acceptance: Observable conditions that establish this scoped deliverable.
- Validation: Behavior/unit/integration/design checks appropriate to acceptance.
- Evidence: Design/source/fixture/assessment links and commits when completed.
- Gaps: Remaining work, owner/status and condition for resuming or completing it.

Subtasks, only if useful:

| ID | Contribution/deliverable | Status | Acceptance/evidence |
| --- | --- | --- | --- |
| F2-E3-Tn-ST1 | A necessary bounded part of this task | Planned | ... |
```

For a user story, state the consumer outcome in ordinary language; an optional
"As ..., I can ... so ..." sentence is sufficient. Do not force that form onto
source audits or infrastructure tasks. A subtask should contribute to its actual
parent, and must not introduce a different feature or quietly expand its scope.

Completed historical work may be backfilled with exact evidence and limitations.
Do not invent subtasks or a test history that never happened. A documentation
task can close with a reviewed contract while its implementation story stays
Planned or Blocked. Follow [the governance rules](Plan-Governance.md) for work
selection, completion review and gap ownership.
