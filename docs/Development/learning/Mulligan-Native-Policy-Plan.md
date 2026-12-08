# F3-E4-T4-ST2: native policy-stage boundary and implementation plan

Selected baseline `391295bb48b`. This item implements only actual policy paths;
engine close/movement/forced/final-hand facts remain later T4 work. The existing
[wire contract](Mulligan-Wire-Implementation-Contract.md) already supports these
events. No header, public ID, input profile, policy or budget changes.

## Native source inventory

| Source | Existing behavior | Observation point |
| --- | --- | --- |
| PlayerControllerAi.mulliganKeepHand | One useSmartMulligan query; smart keep/hand/deckPlan/threshold inside a RuntimeException catch; standard wantMulligan after it. | SMART after the true query and before its try; SMART_FALLBACK after that catch; STANDARD on the false query branch. |
| PlayerControllerAi.tuckCardsViaMulligan | One useSmartMulligan query; smart toBottom/getView in the catch; standard loop mutates its received view. | Same three actual branch points; do not change the loop, count, on-play computation or null/view behavior. |
| Contextual controller entries | Existing virtual native method called once by the original-owner adapter. | Keep that dispatch; open a callback-only binding immediately around the adapter's native callback. |
| Source Frame | STARTED before callback, terminal afterward; one pending question remains for engine continuation. | Only an active original callback may claim one matching native method; a pending completed frame is insufficient. |
| Collector / reader | Shared evidence receipts and POLICY_STAGE/terminal path already supported. | Reuse existing serialization/receipt code; verify ordered preterminal facts and matching final path. |

Native query failures before a path is entered retain UNKNOWN. Errors still
escape; a genuine smart RuntimeException still triggers the original standard
fallback. Observation RuntimeException/Expired must be contained outside that
native catch and must never replay native work.

## Binding, lifetime and failure design

Each prepared frame owns one private empty static NativeCall permit: no outward
engine/provider/frame reference and no public identifier. Open its eligibility
only around the actual adapter callback, on its original native thread. The
public native keep/bottom method claims the matching family once and keeps the
permit locally until finally cleanup. A second/plain/nested method cannot claim
it again. STARTED subscriber calls precede eligibility; EVIDENCE subscriber calls
occur after the claim; terminal subscriber calls follow callback closure.
Foreign-thread, wrong-family, retired and old pending frames cannot claim it.
This uses the existing bounded frame, no registry or new ThreadLocal.

The source owns callback accounting already; retain only that root-free ledger
scope for hook failure reporting. Hooks recheck the current frame, native permit,
thread and monotonic permissions before work/publication. Factories, native
getters, publication and callbacks remain outside lifetime locks. Finally closes
native eligibility before terminal projection; callback close still releases
the native request/bindings. Retirement bypasses blocked optional work.

Retain a fixed actual path even when optional evidence is unavailable. Emit
POLICY_STAGE only from the original allowance: eight prepaid work units cover
its bounded optional row/body/scalars/copies/publication. No new admission,
refund or budget increase; at most 16 optional facts, with the existing last slot
reserved for actual engine close. A failed optional preparation disables further
stage projections and increments omissions while preserving native execution.
A publication Runtime reports health and retires the uncertain association,
preventing ordinal gaps or a fabricated successful close. Source event return
and actual writer receipt remain distinct. No engine close is invented here.

## Meaningful acceptance and review

Exercise actual original controllers and service-initialized requests, including
both native families: standard, smart, real native catch/fallback, query failure,
smart Error and standard failure, exact booleans/views/mutation/Throwable identity,
single queries and unchanged native collaborators. Check actual ordered stage
events, terminal path and shared source/writer evidence receipts.

Test metadata Runtime/Expired before a stage versus a native smart Runtime,
missing start, failed stage publication/writer, sampled/exhausted allowance,
retirement/restoration during optional work, and native-versus-observer failure
precedence. Test STARTED/EVIDENCE/terminal reentrancy, wrong-family/foreign-thread
and repeated/plain native calls against the actual controller binding. Verify
post-cleanup ordinary choice capture and original virtual subclass dispatch.
Run relevant legacy/capture/controller/collector/reader regressions and actual
paired exports. Review bugs and owned gaps before committing implementation;
natural all-rule/deadline/final manifest acceptance remains T5.
