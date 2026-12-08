package forge.ai;

import forge.game.Game;
import forge.game.GameStage;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.event.MulliganObservationContext;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Real original controller/capture/continuation units; collector integration is tested separately. */
public class AiMulliganContinuationTest extends AITest {
    private final AiMulliganNativePolicyTest setup = new AiMulliganNativePolicyTest();
    private Map<?, ?> body(AiChoiceEvent event) { return (Map<?, ?>) event.data().get("body"); }
    private AiChoiceEvent capture(AiMulliganNativePolicyTest.Fixture f, MulliganObservationContext context) { return f.ai().captureMulliganEvidence(context); }
    private void retired(Object core) throws Exception {
        for (String name : List.of("owner", "brain", "game", "request", "requestIdentity", "state", "frozenHand", "entryBindings")) { Assert.assertNull(setup.field(core, name), name); }
    }
    @DataProvider public Object[][] keepOutcomes() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "keepOutcomes", groups = {"UnitTest", "fast"})
    public void actualMatchingKeepCloseReleasesNativeRootsAndPreservesNextSharedAdmission(boolean kept) throws Exception {
        final var f = setup.fixture(false); final var request = setup.request(f, false, null);
        try (final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            standard.when(() -> ComputerUtil.wantMulligan(f.player(), 0)).thenReturn(!kept);
            Assert.assertEquals(f.ai().mulliganKeepHandWithContext(f.first(), 0, request), kept);
            final var frame = setup.field(f.source(), "pending"); final var core = (AiMulliganCapture) setup.field(frame, "capture"); final var state = f.ai().inputContextState(); final long remaining = state.remainingWork();
            final var event = capture(f, kept ? new MulliganObservationContext.KeepApplied(request) : new MulliganObservationContext.MulliganSelected(request));
            Assert.assertNotNull(event); Assert.assertEquals(event.data().get("ordinal"), 2); Assert.assertEquals(event.data().get("tag"), "ENGINE_CLOSE"); Assert.assertEquals(body(event), Map.of("outcome", kept ? "KEEP_APPLIED" : "MULLIGAN_SELECTED", "omittedEvidence", 0L));
            Assert.assertNull(setup.field(f.source(), "pending")); retired(core); Assert.assertFalse(f.source().matchesPending(request)); Assert.assertEquals(state.remainingWork(), remaining);
            Assert.assertNull(capture(f, new MulliganObservationContext.Close(request, MulliganObservationContext.CloseOutcome.ERROR)));
            f.ai().mulliganEvidencePublicationReturned();
            final var evidence = (Map<?, ?>) f.ledger().snapshot().get("choiceEvidence"); Assert.assertEquals(evidence.get("attempts"), 2L); Assert.assertEquals(evidence.get("returned"), 2L); Assert.assertEquals(evidence.get("collectorReceived"), 0L);
            final var next = setup.request(f, false, null); f.ai().mulliganKeepHandWithContext(f.first(), 0, next);
            final var start = f.events().stream().filter(r -> r.get("status").equals("STARTED")).toList().get(1); Assert.assertEquals(((Map<?, ?>) start.get("admission")).get("ordinal"), 2L); Assert.assertSame(f.ai().inputContextState(), state);
        } finally { setup.close(f); }
    }

    @Test(dataProvider = "keepOutcomes", groups = {"UnitTest", "fast"})
    public void moveFactsKeepActualNullableOrAlternativeRoutineReturnWithoutReopeningEntry(boolean nullReturn) throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand);
        try {
            final var selected = f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); final Card original = selected.getFirst(); final Card returned = nullReturn ? null : addCardToZone("Island", f.player(), ZoneType.Battlefield);
            final var core = (AiMulliganCapture) setup.field(setup.field(f.source(), "pending"), "capture"); Assert.assertNull(setup.field(core, "request")); Assert.assertNull(setup.field(core, "entryBindings"));
            final var event = capture(f, new MulliganObservationContext.MoveReturned(request, original, returned)); Assert.assertNotNull(event); Assert.assertEquals(event.data().get("tag"), "MOVE_ROUTINE_RETURNED"); Assert.assertEquals(event.data().get("ordinal"), 2);
            final var asked = (Map<?, ?>) body(event).get("requested"); final var got = (Map<?, ?>) body(event).get("returned");
            Assert.assertEquals(asked.get("coverage"), "COMPLETE"); Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) asked.get("value")).get("card")).get("id"), original.getId());
            Assert.assertEquals(((Map<?, ?>) got.get("value")).get("kind"), nullReturn ? "NULL_CARD" : "CARD");
            if (returned != null) { Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) got.get("value")).get("card")).get("id"), returned.getId()); Assert.assertEquals(returned.getZone().getZoneType(), ZoneType.Battlefield); }
            final long remaining = f.ai().inputContextState().remainingWork(); Assert.assertEquals(core.hand().get("reason"), "CLOSED"); Assert.assertEquals(core.entry().get("reason"), "CLOSED"); Assert.assertEquals(f.ai().inputContextState().remainingWork(), remaining);
            final var closed = capture(f, new MulliganObservationContext.BatchIterated(request)); Assert.assertEquals(closed.data().get("ordinal"), 3); Assert.assertEquals(body(closed).get("outcome"), "BATCH_ITERATED"); retired(core);
        } finally { setup.close(f); }
    }

    @DataProvider public Object[][] unsupported() { return new Object[][] {{"OTHER_REQUEST"}, {"WRONG_FAMILY"}, {"WRONG_RESULT"}, {"FORCED"}, {"FOREIGN_THREAD"}}; }
    @Test(dataProvider = "unsupported", groups = {"UnitTest", "fast"})
    public void unsupportedOrContradictoryContextCannotConsumePendingIdentityOrWork(String kind) throws Exception {
        final var f = setup.fixture(false); final var request = setup.request(f, false, null);
        try (final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            standard.when(() -> ComputerUtil.wantMulligan(f.player(), 0)).thenReturn(false); Assert.assertTrue(f.ai().mulliganKeepHandWithContext(f.first(), 0, request));
            final long remaining = f.ai().inputContextState().remainingWork(); final var frame = setup.field(f.source(), "pending");
            if (kind.equals("OTHER_REQUEST")) { Assert.assertNull(capture(f, new MulliganObservationContext.KeepApplied(setup.request(f, false, null)))); }
            if (kind.equals("WRONG_FAMILY")) { Assert.assertNull(capture(f, new MulliganObservationContext.BatchIterated(request))); }
            if (kind.equals("WRONG_RESULT")) { Assert.assertNull(capture(f, new MulliganObservationContext.MulliganSelected(request))); }
            if (kind.equals("FORCED")) { Assert.assertNull(capture(f, new MulliganObservationContext.ForcedKeep(f.procedure()))); }
            if (kind.equals("FOREIGN_THREAD")) {
                final var executor = Executors.newSingleThreadExecutor(); try { Assert.assertNull(executor.submit(() -> capture(f, new MulliganObservationContext.KeepApplied(request))).get(5, TimeUnit.SECONDS)); } finally { executor.shutdownNow(); }
            }
            Assert.assertSame(setup.field(f.source(), "pending"), frame); Assert.assertEquals(f.ai().inputContextState().remainingWork(), remaining); Assert.assertNotNull(capture(f, new MulliganObservationContext.KeepApplied(request))); Assert.assertNull(f.game().getEventObservationFailure());
        } finally { setup.close(f); }
    }

    @DataProvider public Object[][] nonSuccess() { return new Object[][] {{"CANCELLED"}, {"LATER_ERROR"}, {"NATIVE_ERROR"}}; }
    @Test(dataProvider = "nonSuccess", groups = {"UnitTest", "fast"})
    public void actualCancellationOrErrorClosesOriginalQuestionWithoutChangingNativeTerminal(String kind) throws Exception {
        final var f = setup.fixture(false); final var request = setup.request(f, false, null); final var nativeFailure = new IllegalStateException("native");
        try (final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            if (kind.equals("NATIVE_ERROR")) { standard.when(() -> ComputerUtil.wantMulligan(f.player(), 0)).thenThrow(nativeFailure); Assert.assertSame(Assert.expectThrows(IllegalStateException.class, () -> f.ai().mulliganKeepHandWithContext(f.first(), 0, request)), nativeFailure); }
            else { standard.when(() -> ComputerUtil.wantMulligan(f.player(), 0)).thenReturn(false); f.ai().mulliganKeepHandWithContext(f.first(), 0, request); }
            final var terminal = f.events().get(f.events().size() - 1); final String status = (String) terminal.get("status");
            final var outcome = kind.equals("CANCELLED") ? MulliganObservationContext.CloseOutcome.CANCELLED : MulliganObservationContext.CloseOutcome.ERROR;
            final var close = capture(f, new MulliganObservationContext.Close(request, outcome)); Assert.assertNotNull(close); Assert.assertEquals(body(close).get("outcome"), outcome.name()); Assert.assertEquals(terminal.get("status"), status); Assert.assertNull(setup.field(f.source(), "pending"));
        } finally { setup.close(f); }
    }

    @DataProvider public Object[][] missingPublication() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "missingPublication", groups = {"UnitTest", "fast"})
    public void matchingActualCloseReleasesRootsEvenWhenTerminalOrOldPermissionCannotPublish(boolean permission) throws Exception {
        final var f = setup.fixture(false); final var request = setup.request(f, false, null);
        try {
            f.ai().mulliganKeepHandWithContext(f.first(), 0, request); final var frame = setup.field(f.source(), "pending"); final var core = setup.field(frame, "capture");
            if (permission) { f.game().setRecordAiDecisions(false); f.game().setRecordAiDecisions(true); } else { setup.set(frame, "terminalReturned", false); }
            Assert.assertNull(capture(f, new MulliganObservationContext.Close(request, MulliganObservationContext.CloseOutcome.ERROR))); Assert.assertNull(setup.field(f.source(), "pending")); retired(core);
        } finally { setup.close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void exhaustedOptionalAllowanceStillPublishesReservedActualCloseAndCountsOmittedMoveFacts() throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand);
        try {
            final var selected = f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); final var state = f.ai().inputContextState(); ((AtomicLong) setup.field(state, "remaining")).set(0);
            for (int i = 0; i < 20; i++) { Assert.assertNull(capture(f, new MulliganObservationContext.MoveReturned(request, selected.getFirst(), selected.getFirst()))); }
            final var close = capture(f, new MulliganObservationContext.BatchIterated(request)); Assert.assertEquals(close.data().get("ordinal"), 2); Assert.assertEquals(body(close).get("omittedEvidence"), 20L); Assert.assertEquals(state.remainingWork(), 0L); Assert.assertNull(f.game().getEventObservationFailure());
        } finally { setup.close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalFactCapLeavesOneActualCloseAndCannotResetAfterCallback() throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand);
        try {
            f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); final var emitted = new ArrayList<AiChoiceEvent>();
            for (int i = 0; i < 20; i++) { final var value = capture(f, new MulliganObservationContext.MoveReturned(request, null, null)); if (value != null) { emitted.add(value); } }
            Assert.assertEquals(emitted.size(), 15); final var close = capture(f, new MulliganObservationContext.BatchIterated(request)); Assert.assertEquals(close.data().get("ordinal"), 17); Assert.assertEquals(body(close).get("omittedEvidence"), 5L); Assert.assertNull(setup.field(f.source(), "pending"));
        } finally { setup.close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void postCallbackProjectionFailureIsVisibleAsEvidenceFailureWithoutInventingAnotherCallback() throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand); final var armed = new AtomicBoolean(); final var failure = new IllegalStateException("continuation reference");
        final Card card = new Card(900015L, f.game()) { @Override public Game getGame() { if (armed.get()) { throw failure; } return super.getGame(); } };
        card.setOwner(f.player()); card.setController(f.player(), 0);
        try {
            final var selected = f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); armed.set(true);
            final var event = capture(f, new MulliganObservationContext.MoveReturned(request, selected.getFirst(), card)); Assert.assertNotNull(event);
            Assert.assertEquals(((Map<?, ?>) body(event).get("returned")).get("reason"), "CAPTURE_FAILED"); Assert.assertSame(f.game().getEventObservationFailure(), failure);
            final var counts = f.ledger().snapshot(); Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) counts.get("boundaries")).get("MULLIGAN_BOTTOM_BATCH")).get("observationFailures"), 0L);
            Assert.assertFalse((Boolean) ((Map<?, ?>) counts.get("choiceEvidence")).get("scopeComplete")); Assert.assertNotNull(capture(f, new MulliganObservationContext.BatchIterated(request)));
        } finally { armed.set(false); setup.close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualFixedCancellationCloseSurvivesStageExitWithoutAnyNewGraphWork() throws Exception {
        final var f = setup.fixture(false); final var request = setup.request(f, false, null);
        try {
            f.ai().mulliganKeepHandWithContext(f.first(), 0, request); final var state = f.ai().inputContextState(); final long remaining = state.remainingWork();
            f.game().setAge(GameStage.GameOver); final var close = capture(f, new MulliganObservationContext.Close(request, MulliganObservationContext.CloseOutcome.CANCELLED));
            Assert.assertNotNull(close); Assert.assertEquals(body(close).get("outcome"), "CANCELLED"); Assert.assertEquals(state.remainingWork(), remaining); Assert.assertNull(setup.field(f.source(), "pending"));
        } finally { setup.close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void projectionReentrancyCannotCloseOrReplaceTheObservedQuestion() throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand); final var armed = new AtomicBoolean();
        final Card card = new Card(900011L, f.game()) {
            @Override public Game getGame() {
                if (armed.getAndSet(false)) {
                    Assert.assertNull(capture(f, new MulliganObservationContext.Close(request, MulliganObservationContext.CloseOutcome.ERROR)));
                    f.ai().mulliganKeepHandWithContext(f.first(), 0, setup.request(f, false, null));
                }
                return super.getGame();
            }
        };
        card.setOwner(f.player()); card.setController(f.player(), 0);
        try {
            f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); final var before = setup.field(f.source(), "pending"); armed.set(true);
            final var event = capture(f, new MulliganObservationContext.MoveReturned(request, card, null)); Assert.assertNotNull(event); Assert.assertSame(setup.field(f.source(), "pending"), before); Assert.assertEquals(f.events().stream().filter(r -> r.get("status").equals("STARTED")).count(), 1L);
            Assert.assertNotNull(capture(f, new MulliganObservationContext.BatchIterated(request))); Assert.assertNull(f.game().getEventObservationFailure());
        } finally { setup.close(f); }
    }

    @DataProvider public Object[][] late() { return new Object[][] {{false, false}, {false, true}, {true, false}, {true, true}}; }
    @Test(dataProvider = "late", groups = {"UnitTest", "fast"}, timeOut = 10000)
    public void blockedContinuationReturnOrThrowCannotPublishWorkOrHealthAfterCutoffAndMatchingCloseStillReleases(boolean restore, boolean fail) throws Exception {
        final var f = setup.fixture(false); final var hand = new CardCollection(f.player().getCardsIn(ZoneType.Hand)); final var request = setup.request(f, true, hand); final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1); final var armed = new AtomicBoolean();
        final Card card = new Card(900013L, f.game()) {
            @Override public Game getGame() {
                if (armed.get()) { entered.countDown(); try { Assert.assertTrue(release.await(5, TimeUnit.SECONDS)); } catch (InterruptedException e) { throw new IllegalStateException(e); } if (fail) { throw new IllegalStateException("late continuation"); } }
                return super.getGame();
            }
        };
        card.setOwner(f.player()); card.setController(f.player(), 0); final var executor = Executors.newSingleThreadExecutor();
        try {
            final var future = executor.submit(() -> {
                f.ai().tuckCardsViaMulliganWithContext(hand, 2, request); armed.set(true);
                final var event = capture(f, new MulliganObservationContext.MoveReturned(request, card, null));
                Assert.assertNull(capture(f, new MulliganObservationContext.BatchIterated(request))); return event;
            });
            Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); final var state = f.ai().inputContextState();
            if (restore) { f.game().setRecordAiDecisions(false); f.game().setRecordAiDecisions(true); } else { f.source().retire(); }
            final long remaining = state.remainingWork(); release.countDown(); Assert.assertNull(future.get(5, TimeUnit.SECONDS)); Assert.assertEquals(state.remainingWork(), remaining); Assert.assertNull(f.game().getEventObservationFailure()); Assert.assertNull(setup.field(f.source(), "pending"));
        } finally { release.countDown(); armed.set(false); executor.shutdownNow(); setup.close(f); }
    }
}
