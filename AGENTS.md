# Simulation learning work

For work on AI decision recording, simulation learning/observation/export,
related benchmark/pilot development, or its project planning:

- Read [the five-feature roadmap](docs/Development/Simulation-Learning-Roadmap.md)
  and [the current execution plan](docs/Development/learning/Execution-Plan.md)
  before selecting work. Follow the linked planning/gap-review rules.
- For implementation, identify the owning feature, epic and selected story/task.
  Create a concrete bounded item when needed; do not start from an unowned gap
  or treat all planned epics as authorization to implement them.
- Keep existing COV/HARD/OPT IDs as technical references. They are not the five
  project features, and their local numbering must not replace project order.
- Review acceptance and gaps after each completed item, fixing current/earlier
  defects within the selected scope and assigning remaining work explicitly.
  Preserve reviewable commit boundaries and meaningful behavior-based tests.
- Current user directions determine authorization. Reconcile the plan when they
  change scope; do not repeatedly ask about work already authorized within it.

These planning instructions are scoped to the simulation-learning project, not
unrelated Forge card/UI/platform maintenance. Do not introduce external tickets,
services or a learned-policy implementation merely to maintain the plan.
