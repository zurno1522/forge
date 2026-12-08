# F4-E1-T3: adjacent draw-policy baseline audit

**Complete (scoped)**; [RepeatDraw review](Repeat-Draw-Policy-Review.md) and
[DrawAi review](Draw-Ai-Hand-Limit-Review.md). Population D1 stays open.
Contribution: qualify actual native baseline behavior before an affected benchmark
is frozen. No campaign, learned policy, recording/input schema or budget change.

## ST1: RepeatDraw numeric policy

Inventory actual AILogic callers and ChooseNumber/Repeat/Draw/controller units.
Trade Secrets currently supplies the repeat count: its target chooses how many
additional two-card draws, while the caster's four-card draw remains optional.
The integer is a repeat count, not the OptionalDraw card count.

Check upstream master and PR overlap, including #12677; preserve exact source
pins and scoped-search limits. Reproduce actual native controller choices for
finite/unlimited hand sizes, signed extreme stored maxima, received min/max,
short libraries and RNG behavior. Trace/engine checks must not be presumed to
clamp a bad numeric return. Do not replace the original RNG distribution/call
count or rerun selection while adding observations.

Fix demonstrated request-range, arithmetic, inactive-hand-limit and avoidable
library overdraw defects only after documenting the intended bounded heuristic.
Keep normal finite two-card/jitter policy unchanged where its previous result
was in range and safe. Mandatory request minimum remains authoritative if no
safe optional count exists. Strategic questions about feeding an opponent,
replacement effects, alternative wins or a new repeat caller need an explicit
disposition, not an implicit optimization or reuse of OptionalDraw's formula.

## ST2: DrawAi target/X policy

Audit actual targeted, nontargeted, curse/benefit, X-paid/drawback and library/
life/poison checks. Reproduce inactive finite-maximum effects when the player
has no maximum hand size, and arithmetic overflow/absolute-value effects with
real native modules. Preserve normal finite policy, safety/mandatory behavior,
actual X/target mutations and card-specific branches. Check current upstream
patches before selecting a correction; no wholesale policy rewrite.

## Acceptance and review

Each increment gets source-pinned upstream review, real native-unit red/green
evidence for confirmed defects, existing adjacent/module regression checks and
its own review/commit. Tests must assert actual chosen numbers, targets, X,
engine/card outcomes and RNG consumption where applicable. No artificial
coverage tests, manufactured decision packets or playing-strength claim.
Recording-off behavior is required; recording compatibility follows where
native refinements are observed. Preserve engine ordering and observer failure
semantics. Assign newly found broader concerns to a concrete existing owner
before moving on. No external PR is created; potential upstream candidates stay
in the repository log with defect classification and supersession evidence.
