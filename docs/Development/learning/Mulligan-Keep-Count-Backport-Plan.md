# F4-E1-T4: existing upstream keep-count fix

**Complete (scoped)**; [completion review](Mulligan-Keep-Count-Backport-Review.md).
Selected after F4-E1-T3. D1 stays open. Contribution:
repair and identify the native mulligan baseline without writing a competing
upstream fix or changing recording semantics.

## Source and intended backport

The local compatibility backport uses PR [#12713](https://github.com/Card-Forge/forge/pull/12713),
open at `02022a35170d0616261e12690e5915e080eef900`. Follow-up review found merged
[#13098](https://github.com/Card-Forge/forge/pull/13098), commit
`4d1c49dfb093f1924e2d5dd4f9319951af7085ab`, already fixes canonical upstream at
the rule boundary: cardsToBottomIfKept supplies pending zero rather than total
London tucks. Initial controller-only inspection missed that changed caller.
This branch still has the v1 raw-total callback/trace contract; preserve the
correct AI compatibility behavior locally, with canonical migration assigned to
F3-E4-T7. No new upstream bug/PR or full upstream merge is claimed.

Port its controller normalization and companion tutor-storm threshold/test
change. Normalize only the amount passed into actual OpeningHand.keep and
ComputerUtil.wantMulligan: zero for a hand already at/below the native starting
maximum, otherwise the bounded part still above it. Use wide subtraction to
avoid introducing overflow on signed native limits. Preserve the same normalized
value through actual smart Runtime fallback. Houston's hypothetical keep path
retains its still-in-hand count; actual Houston still has no keep question.
Original/Paris/Vancouver zero inputs stay zero.

The tutor-storm companion keeps playable six-card hands at its existing effective
London stopping point after correcting their size, instead of accidentally
judging the six as five. Record this deliberate upstream companion behavior and
its seven/six/five controls, not an independently chosen learning policy.

Keep current native method/frame/path hooks and error boundaries. Callback
arguments and captured RULE_TUCK_TOTAL remain the exact received raw count;
the internal scoring correction must not overwrite request/procedure data,
invent an extra choice/parent or widen a model input contract. No rule/card-script
or human/controller dispatch change. OpeningHand/ComputerUtil scoring stay intact.

## Meaningful acceptance

Port the upstream actual MulliganService seven-to-six-to-five-to-four landless
regression with explicit London setup/restoration. Exercise original controller
smart/standard/fallback dispatch with controlled helper arguments and native
outcomes. Cover post-tuck London and still-overfull Houston-like inputs,
zero/signed/oversized counts and modified/signed maximums. Verify exact failure
and result behavior, no extra brain policy query and same fallback count.

Extend an actual service/collector case to two rejected London hands: keep
scorers receive zero pending tucks while STARTED retains raw second tuck count
two, bottoming stays independent, and actual closes/moves/receipts remain exact.
Preserve pre-start shuffles, header versions and native ordering. Run relevant
mulligan/OpeningHand/storm/collector regressions, review introduced/current gaps
and commit the backport independently.

Initial limits: changed native policy is a new baseline identity, not a strength
result or a rewritten old artifact. F2-E1-T6 owns future model-facing effective
policy quantities; initial diagnostics retain raw callback semantics. Standard
bottom accounting remains F4-E1-T6, worker lifecycle F4-E1-T5; do not mix their
fixes into this backport.
