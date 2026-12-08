# F4-E1-T1-ST1: current benchmark evidence and pilot inventory

**Complete (scoped), source/design inventory.** Baseline `3f52c7b10dd`;
[source receipt](../assessments/F4-E1-T1/inventory.json). No benchmark was run
for this task, and no historical cohort becomes a held-out strength result.

## Available execution and policy controls

| Component | Current capability | Qualification for a charter |
| --- | --- | --- |
| [SimulateMatch](../../../forge-gui-desktop/src/main/java/forge/view/SimulateMatch.java) | Constructed/Commander deck loading; ordered per-player `-a` profiles; game seed `-s`; per-game timeout `-c`; `-mc off/on/max`; full/decision outputs and prefix/hash4 capture. | MC CLI flags set game-wide defaults. Profiles and controller overrides can change effective per-player behavior; a global pilotMode is not per-seat policy proof. Simulation default MC is off, not the GUI default. |
| [AiController](../../../forge-ai/src/main/java/forge/ai/AiController.java) | Per-player MC/max/attack overrides already exist; native effective gates also use profile, simulation mode, phase, budget, pause and error state. | Do not invent a missing per-player API or infer actual rollouts from an enabled switch. Resolve settings and observed reached work per participant. |
| [AiProps](../../../forge-ai/src/main/java/forge/ai/AiProps.java) and [Default.ai](../../../forge-gui/res/ai/Default.ai) | Configurable candidates, rollout/playout counts, decision/turn milliseconds, discovery/targets/attack/reactive behavior, deck plan and mulligan policy. | Profile names alone are insufficient fingerprints; include file/default/override source and resolved values. MC max/lite and slowness adaptation can change effective settings. |
| [FlatMonteCarloBenchmark](../../../forge-gui-desktop/src/test/java/forge/ai/FlatMonteCarloBenchmark.java) | Opt-in two-player Constructed A/B harness; H/MCorig/MCnoTV/MCnew/MCmax arms; per-player overrides; deck/seat alternation in four-game blocks. | Reusable source, not an accepted learning campaign. Needs status, resource, starting-player, manifest and provenance qualification described below. |
| [FlatMonteCarloStats](../../../forge-ai/src/main/java/forge/ai/simulation/FlatMonteCarloStats.java) | Bounded process-wide search/rollout/failure/latency statistics. | Aggregate positive rollouts prove some reached search, not every assigned seat's authority. Repeated decisions are not independent games. |
| [SimulationTraceRun](../../../forge-gui-desktop/src/main/java/forge/view/SimulationTraceRun.java) / strict exporter | Deck/participant/profile/seed/source metadata, actual start and execution statuses, source/write receipts, censored diagnostic outputs. | A schedule/arm manifest still has to bind resolved per-participant treatment. Diagnostic coverage and F2 scoped eligibility are separate from whole-game evaluation. |

`HEURISTIC` means MC refinement is disabled under the actual gates. It does not
mean every subsystem uses the old standard policy: `useSmartMulligan()` also
uses FLAT_MC_MULLIGAN, true in the shipped default, independently of the MC
master switch. Preserve smart mulligan/land-planning/common policy settings
across arms unless deliberately comparing a bundled policy change. No neural
learner or per-candidate training target follows from MC activity.

## Existing evidence and its original purpose

| Evidence | What can be reused | What it does not establish |
| --- | --- | --- |
| [Native resource cohort](../Simulation-Native-Resource-Cost-Assessment.md) | Eight source/command-pinned games: damage duels and four-player Commander, actual positive rollouts in all four MC runs, complete/censored resource examples. | H used 90-second and MC 45-second limits; both Commander MC runs timed out. Not equal-budget strength, tracing-overhead isolation or a held-out set. |
| [Native admission cohort](../Simulation-Native-Admission-Assessment.md) | Normal/control equality, scarce/sampled inputs, timeout/rejection retention, startup repair and replay evidence. | Observed seeds/results are exposed development data. A later normal replay does not replace a censored original or prove deadline neutrality. |
| [Initial F3 diagnostic manifests](Mulligan-Diagnostic-Completion-Manifest.md) and linked combat/reactive manifests | Native choice/path/execution facts, source-versus-writer failures, missingness, cancellation and pre-start absence, strict full/filtered compatibility. | Diagnostic capability is not a model input/action contract. Natural examples cover their declared paths, not all decks/rare branches or playing strength. |
| [F2 draw-family completion](Draw-Count-Family-Completion-Review.md) | One explicit request/action/input/eligibility capability for future bounded learning. | No automatic eligibility for combat/reactive/mulligan choices; no learner or reward source. |
| F4-E1-T2/T7 repair receipts in [Feature 4](Feature-4-Learning-Benchmarks.md) | Corrected OptionalDraw and MC winning-attack baseline identities. | Those corrections are not gains produced by a new learned policy. T3–T6 baseline concerns are not thereby closed. |

Already inspected regression decks/seeds must be tagged development evidence.
A within-known-deck/new-seed claim can deliberately reuse a deck under a new
partition design; it cannot be called unseen-deck generalization. No final deck
list, seed range, holdout role, baseline arm or sample size is selected here.

## Source findings and reprioritization

1. The existing A/B `play()` returns -1 for native draw, timeout and execution
   failure; the report counts all as draws. Reuse must separate those statuses
   before scoring. This is a source finding, not a new runtime reproduction;
   F4-E3-T1 defines disposition and F4-E4-T1 qualifies any implementation repair.
2. Its `flatmc.budget=fixed` writes 10,000/60,000 millisecond ceilings. Deadlines
   still exist. A deterministic fixed-effort or nonbinding-budget claim needs
   reached-work/limit evidence; it cannot follow from the option's name.
3. Deck/seat swaps do not by themselves prove a balanced observed starting
   player. F4-E2-T1 must specify and verify these separately, including actual
   game-start mapping and multiplayer analysis blocks.
4. Standard CLI metadata has a global pilotMode and per-player profile names;
   the A/B harness already has per-player overrides. F4-E4-T1 must bind effective
   per-participant policy/activity and every scheduled result. No API absence,
   per-seat MC proof or accepted campaign is inferred from either path alone.
5. Runtime/worker cancellation and known mulligan/draw policy concerns retain
   F4-E1-T3–T6 ownership before affected baselines. Do not change them in this
   documentation task or silently merge source versions in a comparison.

These are prerequisites to a campaign; they do not block the reviewable charter
proposal. No new production defect is claimed fixed. ST2 next proposes explicit
population/arm/resource choices, then ST3 assembles the versioned draft and
decision dependencies. The pending population question is a real design input,
not permission for a speculative experiment.
