package forge.ai.simulation;

import forge.ai.AiController;
import forge.ai.AiProps;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

public class SearchAvailabilityTest extends FlatMcTestBase {
    private AiController.BenchmarkSearchActivity landChoice() {
        setUpGame();
        at(PhaseType.MAIN1, ai);
        brain().setFlatMonteCarloOverride(true);
        put("Forest", ai, ZoneType.Hand);
        put("Island", ai, ZoneType.Hand);
        final var activity = brain().observeBenchmarkSearch();
        activity.enableAvailability(false);
        return activity;
    }

    private void setCounter(String name, Object value) throws ReflectiveOperationException {
        final var field = AiController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(brain(), value);
    }

    @Test
    public void trialRegistrationAndGuardedLandPickerShareTheEffectiveRequest() throws Exception {
        final var activity = landChoice();
        activity.measureOperations();
        activity.enableAvailability(true);
        final var key = AiProps.FLAT_MC_DECISION_BUDGET_MS;
        Assert.assertEquals(brain().getIntProperty(key), 450);
        Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialDecisionBudget("751", null));
        activity.trialDecisionBudget("750", null);
        Assert.assertEquals(brain().getProperty(key), "750");
        final var config = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        Assert.assertEquals(config.budgetNanos, 750_000_000L);
        Assert.assertEquals(config.turnBudgetNanos, 2_000_000_000L);
        Assert.assertEquals(config.hardLimit(config.softBudget(Long.MAX_VALUE)), 1_500_000_000L);
        setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
        setCounter("flatMcTurnSpentNanos", 1_000_000_000L);
        Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        final var call = activity.drainTimings().get(0);
        Assert.assertEquals(call.get("requestedNanos"), 750_000_000L);
        Assert.assertEquals(call.get("limitNanos"), 1_000_000_000L);
        setUpGame();
        Assert.assertEquals(brain().getIntProperty(key), 450);
    }

    @Test
    public void turnTrialClipsLaterLandSearchWithoutScalingDecisionTime() throws Exception {
        for (int seconds = 2; seconds <= 5; seconds++) {
            final var activity = landChoice();
            activity.measureOperations();
            activity.enableAvailability(true);
            Assert.assertEquals(brain().getIntProperty(AiProps.FLAT_MC_TURN_BUDGET_MS), 2000);
            final String millis = Integer.toString(seconds * 1000);
            activity.trialDecisionBudget("750", millis);
            Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialDecisionBudget("450", millis));
            Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialDecisionBudget("750", "3500"));
            setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
            setCounter("flatMcTurnSpentNanos", 1_000_000_000L);
            Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
            final var call = activity.drainTimings().get(0);
            Assert.assertEquals(call.get("requestedNanos"), 750_000_000L);
            Assert.assertEquals(call.get("limitNanos"), seconds == 2 ? 1_000_000_000L : 1_500_000_000L);
            final var clock = (Map<?, ?>) call.get("turnClock");
            Assert.assertEquals(clock.get("turnBudgetNanos"), seconds * 1_000_000_000L);
            Assert.assertEquals(clock.get("remainingNanos"), (seconds - 1) * 1_000_000_000L);
        }
    }

    @Test
    public void longerRequestUsesThreeSecondsOnlyWhenTurnBalanceAllowsIt() throws Exception {
        for (long spent : new long[]{0, 2_000_000_000L, 3_000_000_000L}) {
            final var activity = landChoice();
            activity.measureOperations();
            activity.enableAvailability(true);
            activity.trialDecisionBudget("1500", "4000");
            Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialDecisionBudget("1500", null));
            Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialDecisionBudget("1500", "5000"));
            setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
            setCounter("flatMcTurnSpentNanos", spent);
            Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
            final var call = activity.drainTimings().get(0);
            final long left = 4_000_000_000L - spent;
            Assert.assertEquals(call.get("requestedNanos"), Math.min(left, 1_500_000_000L));
            Assert.assertEquals(call.get("budgetNanos"), Math.min(left, 1_500_000_000L));
            Assert.assertEquals(call.get("limitNanos"), Math.min(left, 3_000_000_000L));
        }
    }

    @Test
    public void pruningTrialDisablesPruningAndOptionallySetsSixRounds() {
        final var activity = landChoice();
        Assert.assertTrue(brain().getBoolProperty(AiProps.FLAT_MC_PRUNING));
        Assert.assertEquals(brain().getIntProperty(AiProps.FLAT_MC_ROLLOUTS_PER_CANDIDATE), 4);
        Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialPruning(true, null));
        Assert.expectThrows(IllegalArgumentException.class, () -> activity.trialPruning(false, "5"));
        activity.trialPruning(false, null);
        Assert.assertEquals(brain().getProperty(AiProps.FLAT_MC_PRUNING), "false");
        Assert.assertFalse(brain().getBoolProperty(AiProps.FLAT_MC_PRUNING));
        Assert.assertEquals(brain().getIntProperty(AiProps.FLAT_MC_ROLLOUTS_PER_CANDIDATE), 4);
        final var fourRounds = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        Assert.assertFalse(fourRounds.pruning);
        Assert.assertEquals(fourRounds.rolloutsPerCandidate, 4);
        activity.trialPruning(false, "6");
        final var sixRounds = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        Assert.assertFalse(sixRounds.pruning);
        Assert.assertEquals(sixRounds.rolloutsPerCandidate, 6);
        Assert.assertEquals(brain().getProperty(AiProps.FLAT_MC_ROLLOUTS_PER_CANDIDATE), "6");
    }

    @Test
    public void minimumKeepsAPlayableMainChoiceWithoutStartingSearch() throws Exception {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        brain().setFlatMonteCarloOverride(true);
        put("Forest", 4, ai, ZoneType.Battlefield);
        put("Grizzly Bears", ai, ZoneType.Hand);
        put("Runeclaw Bear", ai, ZoneType.Hand);
        final var activity = brain().observeBenchmarkSearch();
        activity.trialMinimum200();
        activity.enableAvailability(true);
        final long allowance = FlatMonteCarloPicker.Config.fromProfile(brain(), ai).turnBudgetNanos;
        setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
        setCounter("flatMcTurnSpentNanos", allowance - 100_000_000L);
        setCounter("flatMcSlowStreak", 3);
        final var chosen = brain().chooseSpellAbilityToPlay().get(0);
        Assert.assertTrue(chosen.canPlay());
        Assert.assertTrue(ai.getController().playChosenSpellAbility(chosen));
        Assert.assertEquals(activity.drainAvailability().get("prioritySkips"), Map.of("MAIN_MINIMUM", 1L));
        Assert.assertEquals(activity.snapshot().get("started"), 0L);
        Assert.assertTrue(activity.drainTimings().isEmpty());
    }

    @Test
    public void trialDeclinesOnlyBelowMinimumAndPreservesTheNextTurn() throws Exception {
        final var activity = landChoice();
        activity.enableAvailability(true);
        activity.trialMinimum200();
        final long allowance = FlatMonteCarloPicker.Config.fromProfile(brain(), ai).turnBudgetNanos;
        final int turn = game.getPhaseHandler().getTurn();
        setCounter("flatMcTurn", turn);
        setCounter("flatMcTurnSpentNanos", allowance - 199_999_999L);
        setCounter("flatMcSlowStreak", 3);
        for (int i = 0; i < 2; i++) {
            Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        }
        Assert.assertTrue(activity.drainTimings().isEmpty());
        Assert.assertEquals(activity.drainAvailability().get("prioritySkips"), Map.of("LAND_MINIMUM", 2L));
        setCounter("flatMcSlowStreak", 0);
        setCounter("flatMcTurnSpentNanos", allowance - 200_000_000L);
        brain().chooseSpellAbilityToPlay();
        final var clock = (Map<?, ?>) activity.drainTimings().get(0).get("turnClock");
        Assert.assertEquals(clock.get("remainingNanos"), 200_000_000L);
        setTurn(turn + 1);
        setCounter("flatMcTurnSpentNanos", allowance - 1);
        brain().chooseSpellAbilityToPlay();
        final var fresh = (Map<?, ?>) activity.drainTimings().get(0).get("turnClock");
        Assert.assertEquals(fresh.get("remainingNanos"), allowance);
    }

    @Test
    public void workloadMeasuresAnotherLandDecisionAfterTheNominalTurnIsSpent() throws Exception {
        final var activity = landChoice();
        activity.measureWorkload(false);
        final var profile = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
        setCounter("flatMcTurnSpentNanos", profile.turnBudgetNanos + 1);
        brain().chooseSpellAbilityToPlay();
        final var call = activity.drainTimings().get(0);
        final var clock = (Map<?, ?>) call.get("turnClock");
        Assert.assertEquals(clock.get("remainingNanos"), 0L);
        Assert.assertEquals(call.get("requestedNanos"), profile.budgetNanos);
        Assert.assertNull(call.get("budgetNanos"));
        Assert.assertNull(call.get("limitNanos"));
        Assert.assertNotNull(call.get("firstNanos"));
        Assert.assertEquals(clock.get("chargedNanos"), clock.get("elapsedNanos"));
    }

    @Test
    public void landSetupCanExhaustTheTurnWithoutStartingARollout() throws Exception {
        final var activity = landChoice();
        activity.enableTurnClock(true);
        final long allowance = FlatMonteCarloPicker.Config.fromProfile(brain(), ai).turnBudgetNanos;
        final int turn = game.getPhaseHandler().getTurn();
        setCounter("flatMcTurn", turn);
        setCounter("flatMcTurnSpentNanos", allowance - 1);
        Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        final var call = activity.drainTimings().get(0);
        final var clock = (Map<?, ?>) call.get("turnClock");
        Assert.assertEquals(call.get("limitNanos"), 1L);
        Assert.assertEquals(call.get("reason"), "no-time");
        Assert.assertEquals(call.get("rollouts"), 0);
        Assert.assertEquals(clock.get("chargedNanos"), clock.get("elapsedNanos"));
        Assert.assertTrue((long) clock.get("chargedNanos") >= (long) call.get("buildNanos"));
        brain().chooseSpellAbilityToPlay();
        Assert.assertTrue(activity.drainTimings().isEmpty());
        Assert.assertEquals(activity.drainAvailability().get("prioritySkips"), Map.of("LAND_BUDGET", 1L));

        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai, turn + 1);
        brain().chooseSpellAbilityToPlay();
        final var next = (Map<?, ?>) activity.drainTimings().get(0).get("turnClock");
        Assert.assertEquals(next.get("remainingNanos"), allowance);
    }

    @Test
    public void pausedAndExhaustedLandWindowsDoNotCountAsPickerReturns() throws Exception {
        final var activity = landChoice();
        final int turn = game.getPhaseHandler().getTurn();
        setCounter("flatMcPausedUntilTurn", turn + 1);
        Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        setCounter("flatMcPausedUntilTurn", turn);
        setCounter("flatMcTurn", turn);
        setCounter("flatMcTurnSpentNanos", Long.MAX_VALUE);
        Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        Assert.assertEquals(activity.priorityCalls(), 2L);
        Assert.assertEquals(activity.drainAvailability().get("prioritySkips"),
                Map.of("LAND_PAUSED", 1L, "LAND_BUDGET", 1L));
        Assert.assertTrue(activity.drainTimings().isEmpty());
    }

    private Map<String, String> landReturn(String play) {
        return Map.of("route", "LAND", "selection", "SAME_ABILITY", "play", play);
    }

    @Test
    public void actualLandPlayAndRefusalBothContinueThePriorityLoop() {
        final var activity = landChoice();
        final SpellAbility chosen = brain().chooseSpellAbilityToPlay().get(0);
        Assert.assertTrue(ai.getController().playChosenSpellAbility(chosen));
        Assert.assertEquals(ai.getLandsPlayedThisTurn(), 1);
        Assert.assertEquals(activity.drainAvailability().get("returns"), List.of(landReturn("SUCCEEDED")));

        final var refused = landChoice();
        final SpellAbility blocked = brain().chooseSpellAbilityToPlay().get(0);
        ai.setLandsPlayedThisTurn(1);
        Assert.assertTrue(ai.getController().playChosenSpellAbility(blocked));
        Assert.assertEquals(ai.getLandsPlayedThisTurn(), 1);
        Assert.assertEquals(refused.drainAvailability().get("returns"), List.of(landReturn("FAILED")));
    }

    @Test
    public void aSupersededSelectionCannotReceiveCreditForTheNextPlay() {
        final var activity = landChoice();
        brain().chooseSpellAbilityToPlay();
        final var next = brain().chooseSpellAbilityToPlay().get(0);
        ai.getController().playChosenSpellAbility(next);
        Assert.assertEquals(activity.drainAvailability().get("returns"),
                List.of(landReturn("UNOBSERVED"), landReturn("SUCCEEDED")));
        Assert.assertEquals(activity.drainTimings().size(), 2);
        Assert.assertEquals(activity.drainAvailability().get("returns"), List.of());
    }

    @Test
    public void researchTimesTheWholePriorityAndStillSearchesAfterNominalExhaustion() throws Exception {
        final var activity = landChoice();
        activity.measureResearchSessions();
        activity.enableAvailability(true);
        setCounter("flatMcTurn", game.getPhaseHandler().getTurn());
        setCounter("flatMcTurnSpentNanos", 5_000_000_000L);
        Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
        final var call = activity.drainTimings().get(0);
        Assert.assertNull(call.get("limitNanos"));
        Assert.assertNull(call.get("budgetNanos"));
        final var session = activity.drainPriorityTimings().get(0);
        final var clock = (Map<?, ?>) call.get("turnClock");
        Assert.assertEquals(clock.get("remainingNanos"), 0L);
        Assert.assertTrue((long) session.get("elapsedNanos") >= (long) clock.get("elapsedNanos"));
        Assert.assertEquals(session.get("timeoutSeconds"), 90);
        Assert.assertTrue(activity.drainPriorityTimings().isEmpty());
        brain().setFlatMonteCarloOverride(false);
        brain().chooseSpellAbilityToPlay();
        Assert.assertEquals(activity.drainPriorityTimings().get(0).get("timeoutSeconds"), game.getAITimeout());
    }

    @Test
    public void matchedPriorityFollowsTheSeatWithoutEnablingSearchInTheControl() {
        for (boolean focal : new boolean[]{true, false}) {
            final var activity = landChoice();
            brain().setFlatMonteCarloOverride(false);
            int expected = focal ? 90 : game.getAITimeout();
            Assert.assertEquals(brain().measureMatchedBenchmarkSessions(focal), expected);
            Assert.assertTrue(brain().chooseSpellAbilityToPlay().get(0).isLandAbility());
            Assert.assertEquals(activity.drainPriorityTimings().get(0).get("timeoutSeconds"), expected);
            Assert.assertFalse(brain().flatMonteCarloActive());
            Assert.assertNull(brain().getLastFlatMonteCarloResult());
            Assert.expectThrows(IllegalStateException.class, () -> brain().measureMatchedBenchmarkSessions(!focal));
        }
    }
}
