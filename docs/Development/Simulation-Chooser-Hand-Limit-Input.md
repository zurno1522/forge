# V31: effective chooser hand-limit input

Owner: **F2-E1-T3**, under permitted observations. V31 extends the validated
[V30 native draw-request seam](Simulation-Native-Draw-Request-Input.md) with
`policy.chooserHandLimit` and `coverage.chooserHandLimit`. Every newly emitted
envelope uses `PERMITTED_CHOICE_VIEW_V31`, schema 31; old profiles stay unchanged.

The component is captured only when the same context has permitted
DRAW_COUNT_REQUEST parameters. It therefore inherits original/current chooser,
rules-state, BEFORE_SELECTOR and captured RESOLUTION permissions. Other callbacks
have null / UNSUPPORTED. Whole unavailable contexts retain policy:null and
UNAVAILABLE coverage. No field is added to every player or the numeric request.

A finite value is `{kind:LIMITED, maximum:signed-int32}`. Negative values and both
integer endpoints are preserved. Unlimited is `{kind:UNLIMITED, maximum:null}`;
the inactive integer getter is never read. The capture reads the unlimited flag
once and, only when finite, the numeric getter once. Detached values are frozen
before the selector. Neither tag changes the action range or predicts actual
draws, discards, strategy or replacement effects.

Existing work accounting charges one component unit, one flag unit and, for a
finite maximum, one value unit. Budgets are unchanged. Off/copied/closed/hidden,
sampled-out and unsupported paths do no new hand-limit getter work. Budget or
closure between getters refuses the whole view; no partial finite tag survives.
Unexpected getter errors are visible through existing observation-failure
reporting and whole-context CAPTURE_FAILED isolation; the original callback,
return and exception retain their behavior.

The reader requires exact versioned fields, tagged signed values, coverage/null
agreement and the same permitted request. Unsupported boundaries cannot publish
a hand limit; known component refusals require a matching HAND_LIMIT omission.
Budget/interruption/capture failures use the whole-context refusal. Old readers
reject V31. The optional `chooserHandLimitAudit` counts observed V31 context
references and kinds; these can overlap and are not all request opportunities.
Unobserved counts remain unknown. General exports stay trainingReady=false.

## Acceptance and gap review

- 460 selected Java cases pass, including 19 new hand-limit cases. Tests exercise
  actual capture/recording and DrawEffect resolution, all
  finite/unlimited representations, inactive-getter exclusion, exact work,
  entry freezing, bypasses, getter failures and closure/budget between getters.
  Fault injection uses real engine-player construction so zones keep the actual
  registered owner; controller/capture/selector code runs normally.
- Four new reader/export unit methods cover exact values, valid missingness,
  scope reports, contradictory shapes/permissions and old V30 inputs. The full
  Python suite passes 480 tests.
- 32 historical streams (absent/V1–V29, native V30 synthetic and actual V30 game)
  retain 223 byte-identical artifacts. No new field is backfilled into old data.
- One seeded draw mirror finishes NORMAL with 12 native requests and 12 captured
  LIMITED components. Its 1,630 normalized engine facts and order match the V30
  control, including both shuffles before GAME_STARTED. Full/filtered dataset,
  choices, examples and validation files match. Recorded callback counts match
  the control, with zero reported observation failures in that scope.

[Validation/source receipts](assessments/F2-E1-T3/validation.json),
[legacy byte comparison](assessments/F2-E1-T3/legacy-compatibility.json),
[smoke/control/export checks](assessments/F2-E1-T3/smoke-validation.json),
[dirty-build source manifest](assessments/F2-E1-T3/smoke-source.json) and
[one actual STARTED message](assessments/F2-E1-T3/actual-example.json) retain
scope/provenance. Raw game streams are losslessly archived with hashes in the
workspace. These are correctness checks, not a full-reactor, resource, timing or
playing-strength claim; the excerpt is not a complete stream or training example.

Review found no remaining V31 module defect. An existing OptionalDraw teacher
heuristic uses the inactive finite maximum for unlimited players and can overflow
its int arithmetic. That concern is owned by
[F4-E1-T2](learning/Feature-4-Learning-Benchmarks.md#f4-e1-t2-audit-the-optionaldraw-heuristics-hand-limit-behavior)
and [PR-007](Upstream-PR-Candidates.md#pr-007-optionaldraw-hand-limit-heuristic),
prioritized before freezing a draw-count baseline. It does not justify silently
changing native policy during observation capture. Scoped capability/provenance
validation and the opt-in family export remain **F2-E4-T3**, next after this item;
V31 fields alone do not certify family eligibility or activate a learner.
