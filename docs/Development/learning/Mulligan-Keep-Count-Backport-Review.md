# F4-E1-T4: upstream keep-count backport source/module review

**Source/module Complete (scoped); T4 pending clean-source export gate.**
[Plan](Mulligan-Keep-Count-Backport-Plan.md),
[receipt](../assessments/F4-E1-T4/source-validation.json). Baseline `182a111e854`.

Backported PR [#12713](https://github.com/Card-Forge/forge/pull/12713), head
`02022a35170d0616261e12690e5915e080eef900`, into the existing observed native
controller method. Upstream master `7940c81b91f53c965dad5bc7a26bdf43a6ffa72e`
retains the raw keep-helper call; the reviewed proposal remains open. No competing
PR or upstream merge is created.

## Behavior and adaptations

Only OpeningHand.keep/ComputerUtil.wantMulligan receive the still-pending count.
London has already tucked while drawing, so its five after two redraws is scored
as five, not three. The hypothetical overfull Houston keep input retains the
pending three; actual Houston still bypasses keep questions. Smart Runtime
fallback reuses the same computed count. Original/Paris/Vancouver zero inputs
remain zero; raw callback and observation metadata are untouched.

The upstream tutor-storm companion now keeps playable six-card hands at the
profile's previous effective London stopping point with the corrected size.
Seven-card disruption-only and five-card controls remain, and the actual native
service regression visits seven, six, five, four instead of stopping early at
five after subtracting already tucked cards. This is deliberate upstream native
behavior, a new baseline identity, not a learning gain.

Local adaptations retain source/frame/native-path/finally hooks, use long
subtraction before clamping the pending count, and explicitly set/restore London
in the upstream engine regression. No rule, human/controller dispatch, scoring
helper, public key/schema, allowance or new policy query is introduced.

## Evidence and review

The upstream engine/companion regressions plus real controller smart/standard/
fallback argument tests show **20 failures in 55 cases** before backport.
Afterward all **369 Java cases** pass (11 engine / 358 desktop), including the
27 new controller cases, upstream actual service case and one additional real
service/collector two-redraw case. This also checks signed/raw/oversized counts,
modified maxima, one smart query, same fallback count and unchanged native hand.

The two-redraw collector case proves the distinction directly: STARTED retains
raw rule tuck count two, native counter two and a five-card hand, while each
keep scorer receives zero pending returns. Bottom choices remain independent;
actual close/move/write receipts and root retirement pass. Fifteen precommit
streams export with seven matching five-artifact full/filtered pairs. These
fixtures retain their controlled-smart/administrative-timeout qualifications.

Review found no demonstrated current defect. Prior artifacts retain their
producer pins; the internal pending count is not retroactively added to old
records or inferred as a model input. F2-E1-T6 owns any later permitted learning
need for effective scoring quantities. F4-E1-T5/T6 keep worker/standard-bottom
audits, and D1 remains open.

Commit this increment separately, then rerun committed clean-source module
artifacts through strict export/old-header refusal and paired receipt checks
before closing T4. No benchmark campaign or model is activated by this backport.
