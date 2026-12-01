# V30: native conditional draw-count request inputs

**Implementation: F2-E3-T2-ST2/ST3, Complete (scoped).** At this checkpoint producers emitted
`PERMITTED_CHOICE_VIEW_V30`, schema 30, including hidden/unavailable and unrelated
contexts. The [interface/version contract](learning/Draw-Count-Interface-Version-Contract.md)
specifies the API and permissions; the [request-only decision](learning/Draw-Count-Request-Scope-Decision.md)
defines the limited guarantee. [V31 hand-limit input](Simulation-Chooser-Hand-Limit-Input.md)
is subsequently implemented; the evidence below retains its original V30 scope.
Scoped family eligibility/derived export remains F2-E4-T3. General exports remain
trainingReady=false.

## Actual seam and wire

The up-to numeric site in DrawEffect creates an engine-owned NumberChoiceContext
and calls chooseNumberWithContext after native confirmation, limit calculation
and nonpositive guards. The base controller delegates to its original plain
virtual method. Native AI shares that plain selector path with one recorder and
one callback; map/discrete methods retain their original routes. AI subclasses
keep original overrides without claiming typed capture. No extra IDs, ambient
lookup, source-accounting slot, budget increase or policy/legality probe is added.

The new receipt is under existing options.callbackParameters, schema 1:
COMPLETE / DRAW_COUNT_REQUEST / values `{drawer:PLAYER reference, minimum:0,
maximum:positive-int32}`. The receiving controller must own the current original
chooser; source/chooser/game/ability/bounds must agree with the actual native
invocation. Invalid non-null metadata is UNSUPPORTED, not NONE.
Absent metadata keeps the original generic receipt. Titles, names, API matches
and parameter maps cannot establish this origin.

The policy projection reuses receivedParameters with local drawer reference and
the same exact bounds. Permission requires rules-state BEFORE_SELECTOR, the
owning recorder's captured RESOLUTION stage, public stack resolution and the
current original chooser. Wrapper/subability identity need not equal the public
resolving root. Nonresolution/planning receipts can remain diagnostic while
their projection is explicitly unavailable. Input budget/copy/hidden/closed and
unsupported-perspective gates retain their meanings.

The reader validates declared profiles/kinds, exact native numeric shape, own
entry, chooser/reference correspondence, receipt/options/prompt bound agreement
and policy permission. A complete diagnostic receipt is not a model input when
the matching permission condition is refused. The new exception is specific to
this kind; other received kinds retain their earlier rules. New readers accept
V1–V29 unchanged; old readers reject V30.

The original numeric return and domainMatch remain exact. Zero is requested zero
draws, not confirmation decline. Out-of-range returns remain diagnostics rather
than being clamped into teacher labels. Skipped confirmation/zero-limit paths do
not invent numeric choices. Replacements and follow-on effects still run normally;
the returned count is neither actual cards drawn nor proof of a best action.

## Actual output and coverage

A real captured resolution request has this policy fragment:

```json
{
  "kind": "DRAW_COUNT_REQUEST",
  "minimum": 0,
  "maximum": 2,
  "drawer": "p1"
}
```

The enclosing actual message has choiceId `choice:134`, boundary
CONTROLLER_NUMBER_RANGE, stage RESOLUTION and profile V30. See
[actual STARTED messages](assessments/F2-E3-T2-ST3/actual-examples.json);
these excerpts are not independently complete game streams or training examples.

Coverage reports now count observed complete native receipts with and without
permitted parameters, separately from context availability and source admission.
Unobserved request count remains unknown. The raw diagnostic source and permitted
projection retain their separate denominators; no full legal-action or complete
learning-example claim follows. Existing V29 admission rules are inherited, with
V29+ report wording only for streams containing V30. Legacy reports are unchanged.

## Validation and current-item gap review

- Producer: **441 selected Java cases** pass, including 16 new draw-count cases.
  Earlier 128/425-case checkpoints overlap and are preserved as historical evidence.
  Tests exercise actual direct/wrapped/subability/opponent resolution, current
  drawer identity, pre-draw frozen state, native limit adjustment and skip paths,
  old/custom/non-AI dispatch, malformed metadata, recording bypasses, original
  return/exception identity, receiving-controller ownership and the three added
  projection-field work charges.
- Reader: **476 Python tests** pass, including five new unit methods for native
  receipt/actor/range checks, permission refusal, unavailable views, invalid
  shapes/versions and refusal to infer origin from a card name. The exporter and
  disposable spool are exercised, not a parallel fake implementation.
- Compatibility: **30 historical streams** (absent context and V1–V29) retain
  **209 byte-identical artifact files**. The pre-change reader refuses V30.
- Smoke: draw-heavy mirror, its seven-class pre-change overlay control and a
  simple-deck game all finish NORMAL. A fourth execution repeats the draw mirror
  after the controller-ownership fix and also finishes NORMAL. Each new-producer
  mirror contains **12 native receipts / 12 permitted parameter projections**. Full/filtered dataset,
  choices, examples and validation files match byte for byte in all four executions.
  Provenance/count artifacts may differ by source stream, as expected.
- Control: **1,630 normalized engine facts and their order** match between the
  mirror and pre-change control. Each run retains two shuffles before GAME_STARTED.
  Recorded callback-accounting counts, including numeric callbacks, match the
  control; reported observation failures in that scope are zero.

Evidence: [producer tests/source hashes](assessments/F2-E3-T2-ST2/validation.json),
[reader/game validation](assessments/F2-E3-T2-ST3/validation.json),
[game statuses/order](assessments/F2-E3-T2-ST3/games.json),
[export comparisons](assessments/F2-E3-T2-ST3/exports.json),
[legacy hashes](assessments/F2-E3-T2-ST3/legacy-compatibility.json),
[command settings](assessments/F2-E3-T2-ST3/commands.json) and
[overlay scope/hashes](assessments/F2-E3-T2-ST3/baseline-overlay.json).
Raw smoke streams are losslessly archived in the workspace with
[initial checksums/receipts](assessments/F2-E3-T2-ST3/raw-archive-receipts.json).
The [ownership regression/fix](assessments/F2-E3-T2-ST2/ownership-followup.json)
pins the failing pre-fix and passing final Java runs; the
[final-producer repeat](assessments/F2-E3-T2-ST3/owner-fixed-validation.json)
separately pins its revision, archives, export hashes and control comparison.
Initial game/example receipts retain their original producer provenance.

Review fixed the initial reader integration's incorrect assumption that nested
target options have the standalone parameter-map shape, and retained the original
shape there. It also tightened the new projection to require its own numeric
prompt and permit only a proved matching permission refusal. Existing development
overlay tests now recognize the V30 production marker while still refusing an
unsafe old-profile overlay. Final review found that an unregistered controller
could borrow the current controller perspective for a typed receipt. An explicit
receiver-ownership check and a regression test close that producer gap in a
separate commit. The final-producer repeat retains all 12 permitted requests,
1,630 control-matching engine facts, callback counts and zero recorded observation
failures. No remaining current-scope defect was established.

This is correctness evidence for the named sources/seeds, not a full-reactor,
deadline-neutrality, resource benchmark or playing-strength claim. Future
asynchronous model replies need their own live-request handling in F5; the
carrier is not a freshness token. Custom AI typed coverage remains unsupported.
The next bounded work is **F2-E1-T3 V31 hand-limit capture/reader**, followed by
**F2-E4-T3** scoped eligibility/export only after required inputs and tuple
validation. F2 as a whole remains In progress; no learner is activated.
