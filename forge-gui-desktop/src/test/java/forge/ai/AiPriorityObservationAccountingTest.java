package forge.ai;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Set;

public class AiPriorityObservationAccountingTest {
    private long count(final AiPriorityObservationAccounting ledger, final String key) {
        return (Long) ledger.snapshot().counts().get(key);
    }

    private void returned(final AiPriorityObservationAccounting.Scope scope) {
        scope.callbackStarted(); scope.callbackReturned(); scope.prepared();
        scope.publicationAttempt(); scope.publicationReturned(); scope.exit();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void completedParentHasIndependentNativePublicationAndCollectorTransitions() {
        final var source = new AiPriorityObservationAccounting();
        final var scope = source.enter();
        scope.callbackStarted(); scope.callbackReturned(); scope.prepared(); scope.publicationAttempt();
        Assert.assertEquals(count(source, "publicationReturned"), 0);
        Assert.assertEquals(count(source, "collectorReceived"), 0);
        source.collectorWrite(); // A synchronous observer wrote before a later observer returned.
        Assert.assertEquals(count(source, "collectorReceived"), 1);
        Assert.assertEquals(count(source, "publicationReturned"), 0);
        scope.publicationReturned(); scope.exit(); source.close();
        for (final String key : Set.of("entered", "prepared", "callbackStarted", "callbackReturned", "finished",
                "publicationAttempts", "publicationReturned", "collectorReceived")) {
            Assert.assertEquals(count(source, key), 1, key);
        }
        Assert.assertEquals(source.snapshot().counts().get("scopeComplete"), true);
        Assert.assertTrue(source.snapshot().closed());
    }

    @DataProvider public Object[][] omissions() {
        return new Object[][] {{AiPriorityObservationAccounting.Omission.UNSUPPORTED, "omittedUnsupported"},
                {AiPriorityObservationAccounting.Omission.CLOSED, "omittedClosed"},
                {AiPriorityObservationAccounting.Omission.FAILURE, "omittedFailure"}};
    }

    @Test(dataProvider = "omissions", groups = {"UnitTest", "fast"})
    public void omittedRecordingStillAccountsTheOriginalCallbackExactlyOnce(
            final AiPriorityObservationAccounting.Omission reason, final String field) {
        final var ledger = new AiPriorityObservationAccounting(); final var scope = ledger.enter();
        scope.omission(reason); scope.callbackStarted(); scope.callbackThrew(); scope.exit();
        scope.exit(); scope.prepared(); scope.callbackReturned(); scope.publicationAttempt(); scope.failure();
        ledger.close();
        Assert.assertEquals(count(ledger, field), 1);
        Assert.assertEquals(count(ledger, "entered"), 1); Assert.assertEquals(count(ledger, "finished"), 1);
        Assert.assertEquals(count(ledger, "callbackThrew"), 1); Assert.assertEquals(count(ledger, "callbackReturned"), 0);
        Assert.assertEquals(count(ledger, "prepared"), 0); Assert.assertEquals(count(ledger, "publicationAttempts"), 0);
        Assert.assertEquals(count(ledger, "observationFailures"), 0);
        Assert.assertEquals(ledger.snapshot().counts().get("scopeComplete"), true);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void duplicateAndOutOfOrderNotificationsCannotInventCallbacksOrPublishedParents() {
        final var ledger = new AiPriorityObservationAccounting(); final var scope = ledger.enter();
        scope.callbackReturned(); scope.callbackThrew(); scope.publicationAttempt(); scope.publicationReturned();
        Assert.assertEquals(count(ledger, "callbackReturned"), 0); Assert.assertEquals(count(ledger, "callbackThrew"), 0);
        Assert.assertEquals(count(ledger, "publicationAttempts"), 0); Assert.assertEquals(count(ledger, "publicationReturned"), 0);
        returned(scope); returned(scope); scope.omission(AiPriorityObservationAccounting.Omission.UNSUPPORTED);
        ledger.close();
        for (final String field : Set.of("entered", "prepared", "callbackStarted", "callbackReturned", "finished", "publicationAttempts", "publicationReturned")) {
            Assert.assertEquals(count(ledger, field), 1, field);
        }
        Assert.assertEquals(count(ledger, "omittedUnsupported"), 0);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void publicationFailureDoesNotReclassifyAPreparedParentAsAnOmissionOrNativeError() {
        final var source = new AiPriorityObservationAccounting(); final var scope = source.enter();
        scope.callbackStarted(); scope.callbackReturned(); scope.prepared(); scope.publicationAttempt();
        scope.failure(); scope.omission(AiPriorityObservationAccounting.Omission.FAILURE); scope.exit(); source.close();
        Assert.assertEquals(count(source, "prepared"), 1); Assert.assertEquals(count(source, "omittedFailure"), 0);
        Assert.assertEquals(count(source, "callbackReturned"), 1); Assert.assertEquals(count(source, "callbackThrew"), 0);
        Assert.assertEquals(count(source, "observationFailures"), 1); Assert.assertEquals(count(source, "publicationReturned"), 0);
        Assert.assertEquals(source.snapshot().counts().get("scopeComplete"), true);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void cutoffFreezesInFlightCountsAndNeverAcceptsLateCallbackOrReceipt() {
        final var ledger = new AiPriorityObservationAccounting(); final var scope = ledger.enter();
        scope.callbackStarted(); ledger.close(); final var cutoff = ledger.snapshot();
        returned(scope); scope.failure(); ledger.collectorWrite(); ledger.incomplete(); ledger.close();
        Assert.assertNull(ledger.enter()); Assert.assertEquals(ledger.snapshot().counts(), cutoff.counts());
        Assert.assertEquals(count(ledger, "entered"), 1); Assert.assertEquals(count(ledger, "finished"), 0);
        Assert.assertEquals(count(ledger, "callbackStarted"), 1); Assert.assertEquals(count(ledger, "callbackReturned"), 0);
        Assert.assertEquals(cutoff.counts().get("scopeComplete"), false);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void scopeExitWithoutNativeCompletionAndControllerReplacementRemainIncomplete() {
        final var abandoned = new AiPriorityObservationAccounting(); final var scope = abandoned.enter();
        scope.callbackStarted(); scope.exit(); abandoned.close();
        Assert.assertEquals(count(abandoned, "finished"), 1);
        Assert.assertEquals(abandoned.snapshot().counts().get("scopeComplete"), false);
        final var replaced = new AiPriorityObservationAccounting(); returned(replaced.enter()); replaced.incomplete(); replaced.close();
        Assert.assertEquals(replaced.snapshot().counts().get("scopeComplete"), false);
        final var aggregate = new AiPriorityObservationAccounting(); aggregate.merge(replaced.snapshot()); aggregate.close();
        Assert.assertEquals(aggregate.snapshot().counts().get("scopeComplete"), false);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void sourceAndCollectorSnapshotsMergeWithoutConflatingDeliveryWithSourceReturn() {
        final var source = new AiPriorityObservationAccounting(); final var scope = source.enter();
        scope.callbackStarted(); scope.callbackReturned(); scope.prepared(); scope.publicationAttempt(); scope.failure(); scope.exit(); source.close();
        final var receipts = new AiPriorityObservationAccounting(); receipts.collectorWrite(); receipts.close();
        final var aggregate = new AiPriorityObservationAccounting(); aggregate.merge(source.snapshot()); aggregate.merge(receipts.snapshot()); aggregate.close();
        Assert.assertEquals(count(aggregate, "entered"), 1); Assert.assertEquals(count(aggregate, "collectorReceived"), 1);
        Assert.assertEquals(count(aggregate, "publicationReturned"), 0); Assert.assertEquals(count(aggregate, "observationFailures"), 1);
        Assert.assertEquals(aggregate.snapshot().counts().get("scopeComplete"), true);
        Assert.expectThrows(IllegalStateException.class, () -> aggregate.merge(source.snapshot()));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void openSnapshotCannotMakeAggregateCompleteAndSnapshotsAreDetached() {
        final var source = new AiPriorityObservationAccounting(); final var before = source.snapshot();
        returned(source.enter()); source.close();
        Assert.assertEquals(before.counts().get("entered"), 0L);
        Assert.expectThrows(UnsupportedOperationException.class, () -> before.counts().put("entered", 99L));
        final var aggregate = new AiPriorityObservationAccounting(); aggregate.merge(before); aggregate.merge(source.snapshot()); aggregate.close();
        Assert.assertEquals(count(aggregate, "entered"), 1);
        Assert.assertEquals(aggregate.snapshot().counts().get("scopeComplete"), false);
        final var empty = new AiPriorityObservationAccounting(); empty.close();
        Assert.assertEquals(empty.snapshot().counts().get("scopeComplete"), true);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void saturatingSourcesAndAggregationKeepLongCountsAndVisibleOverflow() throws Exception {
        final var source = new AiPriorityObservationAccounting();
        final var field = AiPriorityObservationAccounting.class.getDeclaredField("counts"); field.setAccessible(true);
        final long[] counts = (long[]) field.get(source);
        // Seed an already very long complete run, then exercise actual transitions at the boundary.
        for (final String name : Set.of("entered", "prepared", "callbackStarted", "callbackReturned", "finished", "publicationAttempts", "publicationReturned", "collectorReceived")) {
            counts[AiPriorityObservationAccounting.FIELDS.indexOf(name)] = Long.MAX_VALUE - 1;
        }
        returned(source.enter()); source.collectorWrite();
        Assert.assertEquals(source.snapshot().counts().get("overflowed"), false);
        returned(source.enter()); source.collectorWrite(); source.close();
        Assert.assertEquals(source.snapshot().counts().get("overflowed"), true);
        Assert.assertEquals(count(source, "entered"), Long.MAX_VALUE);
        final var additional = new AiPriorityObservationAccounting(); returned(additional.enter()); additional.close();
        final var aggregate = new AiPriorityObservationAccounting(); aggregate.merge(source.snapshot()); aggregate.merge(additional.snapshot()); aggregate.close();
        Assert.assertEquals(count(aggregate, "entered"), Long.MAX_VALUE);
        Assert.assertEquals(count(aggregate, "publicationReturned"), Long.MAX_VALUE);
        Assert.assertEquals(aggregate.snapshot().counts().get("overflowed"), true);
        final var fields = new java.util.HashSet<>(AiPriorityObservationAccounting.FIELDS);
        fields.add("overflowed"); fields.add("scopeComplete");
        Assert.assertEquals(aggregate.snapshot().counts().keySet(), fields);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void saturatedEqualTotalsCannotHideAnInvocationStillInFlightAtClosure() throws Exception {
        final var ledger = new AiPriorityObservationAccounting();
        final var field = AiPriorityObservationAccounting.class.getDeclaredField("counts"); field.setAccessible(true);
        final long[] counts = (long[]) field.get(ledger);
        for (final String key : Set.of("entered", "finished", "callbackStarted", "callbackReturned", "prepared", "publicationAttempts", "publicationReturned")) {
            counts[AiPriorityObservationAccounting.FIELDS.indexOf(key)] = Long.MAX_VALUE;
        }
        final var current = ledger.enter(); current.callbackStarted(); ledger.close();
        final var cutoff = ledger.snapshot();
        Assert.assertEquals(cutoff.counts().get("overflowed"), true);
        Assert.assertEquals(cutoff.counts().get("scopeComplete"), false, "Saturated equality does not prove that this callback finished");
        current.callbackReturned(); current.exit();
        Assert.assertEquals(ledger.snapshot().counts(), cutoff.counts());
    }
}
