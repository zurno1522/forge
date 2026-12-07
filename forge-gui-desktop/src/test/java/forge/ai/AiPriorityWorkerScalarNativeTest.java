package forge.ai;

import forge.ai.simulation.ComboPlan;
import forge.ai.simulation.DeckPlan;
import forge.game.Game;
import forge.game.cost.Cost;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual native helper/FutureTask and scalar source; policy collaborators are controlled, recorder output is real. */
public class AiPriorityWorkerScalarNativeTest extends AITest {
    private record Fixture(Game game, Player player, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservation observation, SpellAbility ability, List<Map<String, Object>> parents) { }
    private Fixture fixture() throws Exception {
        final var game = initAndCreateGame(); final var player = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) player.getController(); owner.configurePriorityCapture(); owner.getAi().setFlatMonteCarloOverride(false);
        for (var p : game.getPlayers()) { fillLibrary(p, 20); }
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(player);
        final var card = addCardToZone("Archivist", player, ZoneType.Battlefield); card.setSickness(false);
        final var sa = Mockito.spy(card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow()); sa.setActivatingPlayer(player);
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } }); game.setRecordAiDecisions(true);
        final var field = AiController.class.getDeclaredField("priorityObservation"); field.setAccessible(true);
        return new Fixture(game, player, owner, Mockito.spy(owner.getAi()), (AiPriorityObservation) field.get(owner.getAi()), sa, parents);
    }
    private AiPriorityObservation.Invocation begin(Fixture f) {
        final var ph = f.game.getPhaseHandler(); final var source = f.observation.begin(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, ph, f.player, ph.getPlayerTurn(), ph.getPhase()), ph, true);
        source.beginStages(); source.beginWorkers(); return source;
    }
    @SuppressWarnings("unchecked")
    private List<SpellAbility> run(Fixture f, AiPriorityObservation.Invocation source, List<SpellAbility> all, boolean skipCounter) throws Throwable {
        final var method = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList", List.class, boolean.class, int.class, List.class, AiPriorityObservation.Invocation.class); method.setAccessible(true);
        final boolean previous = AiPlanningSuppression.enter(true);
        try { return (List<SpellAbility>) method.invoke(f.brain, new ArrayList<>(all), skipCounter, 64, null, source); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
        finally { AiPlanningSuppression.restore(previous); }
    }
    private void publish(Fixture f, AiPriorityObservation.Invocation source, List<SpellAbility> result) { source.returned(result.isEmpty() ? null : result, AiPriorityDecisionRecorder.Status.COMPLETED); f.observation.end(source); }
    private Map<?, ?> candidates(Fixture f) { Assert.assertEquals(f.parents.size(), 1); return (Map<?, ?>) f.parents.get(0).get("candidates"); }
    private List<?> rows(Fixture f) { return (List<?>) candidates(f).get("value"); }
    private Map<?, ?> receipt(Fixture f) { final var projection = (Map<?, ?>) f.parents.get(0).get("workerProcedures"); Assert.assertEquals(projection.get("coverage"), "COMPLETE"); final var rows = (List<?>) projection.get("value"); Assert.assertEquals(rows.size(), 1); return (Map<?, ?>) rows.get(0); }
    private void close(Fixture f) { f.game.closeEventObservations(); f.owner.getAi().retireRecordedActions(); }
    private AITimeoutTracker.Expired expired() {
        final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
        try { return Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(token); }
    }
    private SpellAbility spell(Fixture f, String name) { final var sa = addCardToZone(name, f.player, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(f.player); return sa; }

    @DataProvider public Object[][] repetitions() { return new Object[][] {{3}, {20}}; }
    @Test(dataProvider = "repetitions", groups = {"UnitTest", "fast"})
    public void repeatedNativeAttemptsKeepTheirOwnPreboundRowsWithoutReplayingPolicyOrChecks(int count) throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(true).when(f.ability).canPlay(); Mockito.doReturn(AiPlayDecision.CantPlayAi).when(f.brain).canPlaySa(f.ability);
        final var result = run(f, source, java.util.Collections.nCopies(count, f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Assert.assertEquals(rows(f).size(), Math.min(count, 16));
        for (int i = 0; i < rows(f).size(); i++) { final var row = (Map<?, ?>) rows(f).get(i); Assert.assertEquals(row.get("ordinal"), i + 1); Assert.assertEquals(row.get("abilityId"), f.ability.getId());
            Assert.assertEquals(row.get("opinion"), "CantPlayAi"); Assert.assertEquals(row.get("checks"), Map.of("canPlay", "PASS", "canTarget", "UNKNOWN", "canPay", "NOT_REACHED")); }
        Mockito.verify(f.ability, Mockito.times(count)).canPlay(); Mockito.verify(f.brain, Mockito.times(count)).canPlaySa(f.ability); Mockito.verify(f.ability, Mockito.times(count)).clearLastState();
        Assert.assertEquals(receipt(f).get("workerOutcome"), "RETURNED"); Assert.assertEquals(candidates(f).get("reason"), count > 16 ? "PREFIX_LIMIT" : "UNSUPPORTED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualAlternativeCostExpansionBindsTheInstancesThatReachTheWorkerPolicy() throws Throwable {
        final var f = fixture(); final var source = begin(f); final var force = spell(f, "Force of Will"); spell(f, "Counterspell"); final List<SpellAbility> evaluated = new ArrayList<>();
        Mockito.doAnswer(call -> { evaluated.add(call.getArgument(0)); return AiPlayDecision.CantPlayAi; }).when(f.brain).canPlaySa(Mockito.any());
        final var result = run(f, source, List.of(force), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Assert.assertTrue(evaluated.size() >= 2); Assert.assertTrue(evaluated.contains(force)); Assert.assertTrue(evaluated.stream().anyMatch(sa -> sa != force)); Assert.assertEquals(rows(f).size(), evaluated.size());
        for (int i = 0; i < evaluated.size(); i++) { final var row = (Map<?, ?>) rows(f).get(i); Assert.assertEquals(row.get("abilityId"), evaluated.get(i).getId()); Assert.assertEquals(row.get("sourceId"), force.getHostCard().getId()); Assert.assertEquals(row.get("opinion"), "CantPlayAi"); Assert.assertEquals(row.get("checks"), Map.of("canPlay", "UNKNOWN", "canTarget", "UNKNOWN", "canPay", "NOT_REACHED")); }
        Assert.assertNull(force.getHostCard().getCastSA()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] skips() { return new Object[][] {{"COUNTER_SKIP"}, {"STORM_HELD"}, {"COMBO_SKIP"}, {"FORCED_PLAY"}}; }
    @Test(dataProvider = "skips", groups = {"UnitTest", "fast"})
    public void nativeSkipOrForcedOpinionDoesNotInventGenericHelperChecks(String kind) throws Throwable {
        final var f = fixture(); final var source = begin(f); final SpellAbility ability;
        if (kind.equals("COUNTER_SKIP")) { ability = spell(f, "Counterspell"); }
        else if (kind.equals("STORM_HELD")) { ability = spell(f, "Grapeshot"); spell(f, "Ponder"); Mockito.doReturn(2).when(f.brain).getIntProperty(AiProps.MIN_COUNT_FOR_STORM_SPELLS); }
        else {
            ability = f.ability; final var combos = Mockito.mock(ComboPlan.class); Mockito.when(combos.isMassReanimationDeck(f.player)).thenReturn(true);
            Mockito.when(combos.massReanimationRuling(Mockito.eq(f.player), Mockito.eq(ability), Mockito.anyBoolean())).thenReturn(kind.equals("FORCED_PLAY") ? ComboPlan.Ruling.PLAY : ComboPlan.Ruling.SKIP);
            final var method = DeckPlan.class.getDeclaredMethod("withScan", ComboPlan.class); method.setAccessible(true); Mockito.doReturn(method.invoke(DeckPlan.NONE, combos)).when(f.brain).deckPlan(f.player);
        }
        final var result = run(f, source, List.of(ability), kind.equals("COUNTER_SKIP")); Assert.assertEquals(result.size(), kind.equals("FORCED_PLAY") ? 1 : 0); if (!result.isEmpty()) { Assert.assertSame(result.get(0), ability); }
        publish(f, source, result); Assert.assertEquals(rows(f).size(), 1); final var row = (Map<?, ?>) rows(f).get(0);
        Assert.assertEquals(row.get("abilityId"), ability.getId()); Assert.assertEquals(row.get("opinion"), kind.equals("FORCED_PLAY") ? "WillPlay" : null);
        Assert.assertEquals(row.get("checks"), Map.of("canPlay", "NOT_REACHED", "canTarget", "NOT_REACHED", "canPay", "NOT_REACHED")); Mockito.verify(f.brain, Mockito.never()).canPlaySa(Mockito.any());
        Assert.assertEquals(receipt(f).get("getOutcome"), "RETURNED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] failures() { return new Object[][] {{"EXPIRED"}, {"RUNTIME"}, {"ERROR"}}; }
    @Test(dataProvider = "failures", groups = {"UnitTest", "fast"})
    public void nativePartialExpiryRetainsApprovalButFailedGetDiscardsItWhileDiagnosticRowsStaySeparate(String kind) throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(true).when(f.ability).canPlay(); final var calls = new AtomicInteger();
        final Throwable failure = kind.equals("EXPIRED") ? expired() : kind.equals("ERROR") ? new AssertionError("native policy") : new IllegalStateException("native policy");
        Mockito.doAnswer(call -> { if (calls.incrementAndGet() == 2) { throw failure; } return AiPlayDecision.WillPlay; }).when(f.brain).canPlaySa(f.ability);
        final var result = run(f, source, List.of(f.ability, f.ability), false); Assert.assertEquals(result.size(), kind.equals("EXPIRED") ? 1 : 0); if (!result.isEmpty()) { Assert.assertSame(result.get(0), f.ability); }
        publish(f, source, result); Assert.assertEquals(calls.get(), 2); Assert.assertEquals(rows(f).size(), 2);
        Assert.assertEquals(((Map<?, ?>) rows(f).get(0)).get("opinion"), "WillPlay"); Assert.assertEquals(((Map<?, ?>) rows(f).get(0)).get("checks"), Map.of("canPlay", "PASS", "canTarget", "UNKNOWN", "canPay", "PASS"));
        Assert.assertNull(((Map<?, ?>) rows(f).get(1)).get("opinion")); Assert.assertEquals(((Map<?, ?>) rows(f).get(1)).get("checks"), Map.of("canPlay", "PASS", "canTarget", "UNKNOWN", "canPay", "NOT_REACHED"));
        Assert.assertEquals(receipt(f).get("getOutcome"), kind.equals("EXPIRED") ? "RETURNED" : "ERROR"); Assert.assertEquals(receipt(f).get("workerOutcome"), kind.equals("EXPIRED") ? "EXPIRED" : "THREW");
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertEquals(f.parents.get(0).get("selectedActions") instanceof List<?> list ? list.size() : -1, result.size());
        Mockito.verify(f.ability, Mockito.times(2)).canPlay(); Mockito.verify(f.ability, Mockito.times(2)).clearLastState(); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void optionalWorkerIdentityFailureReportsHealthWithoutChangingNativeEvaluationOrRetainingItsThrowable() throws Throwable {
        final var f = fixture(); final var source = begin(f); final var failure = new IllegalStateException("optional worker ID"); Mockito.doThrow(failure).doCallRealMethod().when(f.ability).getId();
        Mockito.doReturn(false).when(f.ability).canPlay(); final var result = run(f, source, List.of(f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Mockito.verify(f.ability, Mockito.times(1)).canPlay(); Mockito.verify(f.ability, Mockito.times(1)).getId(); Assert.assertTrue(rows(f).isEmpty()); Assert.assertEquals(candidates(f).get("reason"), "CAPTURE_FAILED");
        Assert.assertNotNull(f.game.getEventObservationFailure()); Assert.assertNotSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(receipt(f).get("getOutcome"), "RETURNED"); Assert.assertEquals(receipt(f).get("workerOutcome"), "RETURNED"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeLastStateCleanupFailurePreservesTheComputedOpinionButCannotCreateANativeApproval() throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(true).when(f.ability).canPlay(); Mockito.doReturn(AiPlayDecision.WillPlay).when(f.brain).canPlaySa(f.ability);
        Mockito.doThrow(new IllegalStateException("native last-state cleanup")).when(f.ability).clearLastState(); final var result = run(f, source, List.of(f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Assert.assertEquals(rows(f).size(), 1); Assert.assertEquals(((Map<?, ?>) rows(f).get(0)).get("opinion"), "WillPlay"); Assert.assertEquals(receipt(f).get("getOutcome"), "ERROR"); Assert.assertEquals(receipt(f).get("workerOutcome"), "THREW");
        Mockito.verify(f.ability, Mockito.times(1)).clearLastState(); Assert.assertTrue(((List<?>) f.parents.get(0).get("selectedActions")).isEmpty()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualLateCostRefusalIsDistinctFromTheSuccessfulNonspellPlayCheck() throws Throwable {
        final var f = fixture(); final var source = begin(f); f.ability.setPayCosts(new Cost("R", true)); Mockito.doReturn(true).when(f.ability).canPlay(); Mockito.doReturn(AiPlayDecision.WillPlay).when(f.brain).canPlaySa(f.ability);
        final var result = run(f, source, List.of(f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Assert.assertEquals(rows(f).size(), 1); final var row = (Map<?, ?>) rows(f).get(0); Assert.assertEquals(row.get("opinion"), "CantAfford");
        Assert.assertEquals(row.get("checks"), Map.of("canPlay", "PASS", "canTarget", "UNKNOWN", "canPay", "FAIL")); Mockito.verify(f.ability, Mockito.times(1)).canPlay(); Mockito.verify(f.brain, Mockito.times(1)).canPlaySa(f.ability); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unownedNativeWorkerCannotBorrowAnActiveReactiveFrame() throws Throwable {
        final var f = fixture(); final var source = begin(f); Mockito.doReturn(false).when(f.ability).canPlay(); final var result = run(f, null, List.of(f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
        Mockito.verify(f.ability, Mockito.times(1)).canPlay(); Mockito.verify(f.ability, Mockito.never()).getId(); Assert.assertEquals(candidates(f).get("coverage"), "UNAVAILABLE");
        Assert.assertEquals(((Map<?, ?>) f.parents.get(0).get("workerProcedures")).get("value"), List.of()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void candidateFactoryExpiryStaysObservationHealthAndDoesNotPreventTheNativeProcedure() throws Throwable {
        final var f = fixture(); final var source = begin(f); final var failure = expired(); Mockito.doReturn(false).when(f.ability).canPlay();
        try (var candidates = Mockito.mockStatic(AiPriorityCandidates.class, Mockito.CALLS_REAL_METHODS)) {
            candidates.when(() -> AiPriorityCandidates.begin(Mockito.any(), Mockito.eq(false))).thenThrow(failure);
            final var result = run(f, source, List.of(f.ability), false); Assert.assertTrue(result.isEmpty()); publish(f, source, result);
            candidates.verify(() -> AiPriorityCandidates.begin(Mockito.any(), Mockito.eq(false)), Mockito.times(1));
        }
        Assert.assertEquals(candidates(f).get("reason"), "CAPTURE_FAILED"); Assert.assertSame(f.game.getEventObservationFailure(), failure); Mockito.verify(f.ability, Mockito.times(1)).canPlay();
        Assert.assertEquals(receipt(f).get("getOutcome"), "RETURNED"); Assert.assertEquals(receipt(f).get("workerOutcome"), "RETURNED"); Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); close(f);
    }
}
