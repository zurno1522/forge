package forge.ai;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

/** Actual finite ledger, no Game or GUI setup: schema selection is separate from recording activation. */
public class AiSourceFreeAccountingTest {
    private static void complete(AiObservationAccounting ledger, String boundary) {
        final var scope = ledger.enter(); scope.classify(boundary); scope.prepared();
        scope.startAttempt(); scope.startReturned(); ledger.collectorWrite(true);
        scope.callbackStarted(); scope.callbackReturned();
        scope.terminalAttempt(); scope.terminalReturned(); ledger.collectorWrite(false); scope.exit();
    }
    private static Map<?, ?> cells(Map<String, Object> snapshot) { return (Map<?, ?>) snapshot.get("boundaries"); }

    @Test(groups = {"UnitTest", "fast"})
    public void mulliganCallbacksShareTheExistingFiniteV2CellsAndEvidenceReceiptsWithoutCountingProcedureFacts() {
        final var ledger = AiObservationAccounting.sourceFreeDiagnostics();
        complete(ledger, "MULLIGAN_KEEP_HAND"); complete(ledger, "MULLIGAN_BOTTOM_BATCH");
        complete(ledger, "COMBAT_ATTACK_DECLARATION"); complete(ledger, "CONTROLLER_NUMBER_RANGE");
        ledger.evidenceAttempt(); ledger.evidenceReturned(); ledger.collectorWriteEvidence();
        ledger.evidenceAttempt(); ledger.evidenceReturned(); ledger.collectorWriteEvidence();
        ledger.reconcileReceipts(); ledger.close(); final var snapshot = ledger.snapshot();
        Assert.assertTrue((Boolean) snapshot.get("scopeComplete")); Assert.assertFalse((Boolean) snapshot.get("overflowed"));
        Assert.assertEquals(snapshot.get("collectorStarts"), 4L); Assert.assertEquals(snapshot.get("collectorTerminals"), 4L);
        Assert.assertEquals(cells(snapshot).keySet(), java.util.Set.of("MULLIGAN_KEEP_HAND", "MULLIGAN_BOTTOM_BATCH", "COMBAT_ATTACK_DECLARATION", "CONTROLLER_NUMBER_RANGE"));
        for (Object value : cells(snapshot).values()) {
            final Map<?, ?> row = (Map<?, ?>) value;
            for (String key : List.of("entered", "prepared", "callbackStarted", "callbackReturned", "finished", "startReturned", "terminalReturned")) {
                Assert.assertEquals(row.get(key), 1L);
            }
            Assert.assertEquals(row.get("omitted"), 0L);
        }
        final var evidence = (Map<?, ?>) snapshot.get("choiceEvidence");
        for (String key : List.of("attempts", "returned", "collectorReceived")) { Assert.assertEquals(evidence.get(key), 2L); }
        Assert.assertTrue((Boolean) evidence.get("scopeComplete"));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void legacyV1RejectsTheNewCatalogWithoutGrowingAnUnknownBoundaryOrAcquiringV2Fields() {
        final var ledger = new AiObservationAccounting(); final var scope = ledger.enter();
        scope.classify("MULLIGAN_KEEP_HAND"); scope.unsupported(); scope.callbackStarted(); scope.callbackReturned(); scope.exit(); ledger.close();
        final var snapshot = ledger.snapshot();
        Assert.assertFalse((Boolean) snapshot.get("scopeComplete"));
        Assert.assertFalse(snapshot.containsKey("choiceEvidence"));
        Assert.assertEquals(cells(snapshot).keySet(), java.util.Set.of("UNCLASSIFIED"));
        Assert.assertEquals(((Map<?, ?>) cells(snapshot).get("UNCLASSIFIED")).get("omittedUnsupported"), 1L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void compatibilityFactoryKeepsTheSameOldRowsAndOmitsUnenteredCatalogCells() {
        final var oldApi = AiObservationAccounting.combatDiagnostics(); final var shared = AiObservationAccounting.sourceFreeDiagnostics();
        for (var ledger : List.of(oldApi, shared)) {
            complete(ledger, "CONTROLLER_NUMBER_RANGE"); complete(ledger, "COMBAT_ATTACK_DECLARATION");
            ledger.reconcileReceipts(); ledger.close();
        }
        Assert.assertEquals(shared.snapshot().toString(), oldApi.snapshot().toString());
        Assert.assertFalse(shared.snapshot().toString().contains("MULLIGAN"));
        Assert.assertEquals(new java.util.ArrayList<>(cells(shared.snapshot()).keySet()), List.of("CONTROLLER_NUMBER_RANGE", "COMBAT_ATTACK_DECLARATION"));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void closedNewFamilySourceAndAggregateStayFrozenAndUseExistingSaturatingCounters() throws Exception {
        final var source = AiObservationAccounting.sourceFreeDiagnostics(); complete(source, "MULLIGAN_KEEP_HAND"); source.close();
        final var aggregate = AiObservationAccounting.sourceFreeDiagnostics(); aggregate.merge(source.snapshot());
        aggregate.collectorWrite(true); aggregate.collectorWrite(false);
        final var field = AiObservationAccounting.class.getDeclaredField("cells"); field.setAccessible(true);
        final long[] row = ((Map<String, long[]>) field.get(aggregate)).get("MULLIGAN_KEEP_HAND");
        row[0] = Long.MAX_VALUE;
        final var scope = aggregate.enter(); scope.classify("MULLIGAN_KEEP_HAND"); scope.prepared(); scope.callbackStarted(); scope.callbackReturned(); scope.exit();
        aggregate.close(); final var snapshot = aggregate.snapshot();
        Assert.assertTrue((Boolean) snapshot.get("overflowed"));
        Assert.assertEquals(((Map<?, ?>) cells(snapshot).get("MULLIGAN_KEEP_HAND")).get("entered"), Long.MAX_VALUE);
        aggregate.collectorWrite(true); aggregate.evidenceAttempt(); aggregate.evidenceReturned(); aggregate.collectorWriteEvidence();
        Assert.assertNull(aggregate.enter()); Assert.assertEquals(aggregate.snapshot(), snapshot);
        Assert.assertEquals(((Map<?, ?>) cells(source.snapshot()).get("MULLIGAN_KEEP_HAND")).get("entered"), 1L);
    }
}
