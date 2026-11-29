# Valid Unicode at the input-text limit

Memory-probe review found a prior branch-observation defect: AiInputContext's
256-UTF-16-unit text prefix could end on a high surrogate while its matching low
surrogate was just outside the bound. A valid engine name containing 255 ASCII
characters followed by a supplementary character became malformed projected
text. The actual UTF-8 writer then failed trace finalization.

The prefix now ends one unit earlier when the boundary splits a valid pair.
Complete pairs inside the bound, ordinary text, the bound itself and the existing
TEXT/OUTSIDE_CAPTURED_PREFIX omission retain their meanings. The engine value is
unchanged. The guard checks both halves; it is not a general sanitizer for
malformed source strings. No schema, permission, admission or budget changes.

Before the fix, actual capture tests at positions 254/255/256 give two passes and
one MalformedInputException. The real full/filtered stream test also fails during
finalization. Afterward all 75 selected Java cases pass, including those four
regressions, input projection, writer/collector failure handling, callback-once,
full/filtered choice equality, initial shuffles and timeout status. The before
run used the installed producer before rebuild; its class hash was not captured,
so the receipt records the source reference rather than claiming a class freeze.

This belongs to PR-003's branch recording feature, not an established upstream
card/rules defect. It was fixed separately before accepting memory measurements.
The memory prototype's JDK storage-sentinel adjustment is separate development
instrumentation work and is not credited to this production fix.

Evidence: [checks](assessments/input-text-unicode/checks.json),
[capture fail-before](assessments/input-text-unicode/unit-before.xml.gz),
[stream fail-before](assessments/input-text-unicode/stream-before.xml.gz) and
[focused pass-after](assessments/input-text-unicode/after.log.gz).
