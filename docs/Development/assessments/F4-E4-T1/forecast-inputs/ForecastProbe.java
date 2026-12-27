package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.deck.Deck;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class ForecastProbe extends FlatMcTestBase {
    private void pod() {
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        brain().setUseSimulation(null);
        setTurn(5);
        at(PhaseType.MAIN1, ai);
        for (var player : game.getPlayers()) {
            put("Forest", 12, player, ZoneType.Library);
        }
        put("Grizzly Bears", opp, ZoneType.Battlefield).setSickness(false);
    }

    private int forecast(CardCollection excluded) {
        return ComputerUtil.predictNextCombatsRemainingLife(ai, true, true, 0, excluded);
    }

    @Test
    public void membershipFollowsSwapsAndRollbackEvenWhenTheListIsReused() {
        pod();
        Card a = put("Rumbling Baloth", ai, ZoneType.Battlefield);
        Card b = put("Centaur Courser", ai, ZoneType.Battlefield);
        Card irrelevant = put("Forest", ai, ZoneType.Battlefield);
        CardCollection excluded = collection(a);
        int reference = forecast(excluded);
        try (var scope = new ForecastStudy(game)) {
            Assert.assertEquals(forecast(excluded), reference);
            excluded.remove(a);
            excluded.add(b);
            forecast(excluded);
            excluded.remove(b);
            excluded.add(a);
            Assert.assertEquals(forecast(excluded), reference);
            excluded.add(irrelevant);
            forecast(excluded);
            var rows = scope.requests();
            Assert.assertEquals(rows.get(0), rows.get(2));
            Assert.assertNotEquals(rows.get(0).question(), rows.get(1).question());
            Assert.assertNotEquals(rows.get(0).visits(), rows.get(1).visits());
            Assert.assertEquals(rows.get(2).visits(), rows.get(3).visits());
            Assert.assertEquals(scope.counts(), new ForecastStudy.Counts(4, 3, 12, 0, 8, 0, 4, 2, 0));
        }
    }

    @Test
    public void lethalOpponentStopsForecastBeforeRemainingSeats() {
        pod();
        ai.setLife(1, null);
        try (var scope = new ForecastStudy(game)) {
            Assert.assertEquals(ComputerUtil.predictNextCombatsDanger(ai,
                    List.of(game.getPlayers().get(2), opp, game.getPlayers().get(3))), 2);
            var visits = scope.requests().get(0).visits();
            Assert.assertEquals(visits.get(0).outcome(), ForecastStudy.Outcome.EMPTY);
            Assert.assertEquals(visits.get(1).opponent(), opp.getId());
            Assert.assertEquals(scope.counts(), new ForecastStudy.Counts(1, 1, 2, 1, 1, 0, 1, 1, 0));
        }
    }

    @Test
    public void attackerSelectionSeparatesBaselineAndRejectedTrial() {
        pod();
        ai.setLife(1, null);
        var blocker = put("Rumbling Baloth", ai, ZoneType.Battlefield);
        blocker.setSickness(false);
        ((PlayerControllerAi) ai.getController()).setupAutoProfile(new Deck("Control"));
        var controller = new AiAttackController(ai);
        try (var scope = new ForecastStudy(game)) {
            var chosen = controller.notNeededAsBlockers(List.of(), new ArrayList<>(List.of(blocker)));
            Assert.assertFalse(chosen.contains(blocker), "Only blocker must stay back against lethal damage");
            var rows = scope.requests();
            Assert.assertEquals(rows.stream().map(row -> row.question().kind()).toList(),
                    List.of(ForecastStudy.Kind.BASELINE, ForecastStudy.Kind.TRIAL));
            Assert.assertTrue(rows.get(0).question().excluded().isEmpty());
            Assert.assertEquals(rows.get(1).question().excluded().size(), 1);
            Assert.assertEquals(scope.counts().distinctPools(), 2);
        }
    }

    @Test
    public void interruptedNestedForecastRestoresTheOuterVisitAndThenClearsTheScope() {
        pod();
        var failure = new IllegalStateException("abort forecast");
        try (var scope = new ForecastStudy(game)) {
            var thrown = Assert.expectThrows(IllegalStateException.class, () ->
                    ForecastStudy.request(ForecastStudy.Kind.LIFE, ai, true, true, 0, null, List.of(opp), () -> {
                        ForecastStudy.visit(opp, () -> {
                            forecast(null);
                            throw failure;
                        });
                        return 0;
                    }));
            Assert.assertSame(thrown, failure);
            Assert.assertEquals(scope.counts(), new ForecastStudy.Counts(1, 0, 1, 0, 0, 1, 0, 0, 1));
            forecast(null);
            Assert.assertEquals(scope.counts().visits(), 4);
        }
        try (var fresh = new ForecastStudy(game)) {
            Assert.assertEquals(fresh.counts().requests(), 0);
        }
    }

    @Test
    public void aSecondForecastAfterTheVisitHasItsOwnTimerEvenInsideTheSameRequest() {
        pod();
        try (var scope = new ForecastStudy(game)) {
            ForecastStudy.request(ForecastStudy.Kind.LIFE, ai, true, true, 0, null, List.of(), () -> forecast(null));
            Assert.assertEquals(scope.counts().nestedRequests(), 1);
            Assert.assertEquals(scope.counts().visits(), 3);
            Assert.assertEquals(scope.counts().empty(), 2);
        }
    }

    @Test
    public void identicalSeatsInSeparateGamesCannotShareAScope() {
        pod();
        try (var scope = new ForecastStudy(game)) {
            pod();
            Assert.expectThrows(IllegalStateException.class, () -> forecast(null));
            Assert.assertEquals(scope.counts().requests(), 0);
        }
    }

    @DataProvider
    public Object[][] games() { return new Object[][] {{false}, {true}}; }

    @Test(dataProvider = "games")
    public void nativeEvaluationHasItsOwnCountersAndLeavesTheControllerUntouched(boolean copy) throws Exception {
        pod();
        if (copy) { game.markAsSimulationCopy(); }
        BenchmarkEvaluationBoundary.enableForDedicatedProcess();
        var card = put("Archivist", ai, ZoneType.Battlefield);
        card.setSickness(false);
        var ability = Mockito.spy(card.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        ability.setActivatingPlayer(ai);
        var observed = new AtomicReference<ForecastStudy>();
        // Inject the fixed question at the native worker's legality callback.
        Mockito.doAnswer(invocation -> {
            try (var worker = new ForecastStudy(game)) {
                forecast(null);
                observed.set(worker);
            }
            return false;
        }).when(ability).canPlay();
        var choose = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList",
                List.class, boolean.class, int.class);
        choose.setAccessible(true);
        try (var controller = new ForecastStudy(game)) {
            forecast(null);
            Assert.assertEquals(choose.invoke(brain(), new ArrayList<>(List.of(ability)), false, 1), List.of());
            Assert.assertNotNull(observed.get());
            Assert.assertTrue(observed.get().worker);
            Assert.assertEquals(observed.get().copy, copy);
            var counts = observed.get().counts();
            System.out.printf("FORECAST_WINDOW %s %d %d %d %d%n", copy ? "COPY" : "MAIN",
                    counts.visits(), counts.empty(), counts.aborted(), observed.get().predictionNanos());
            Assert.assertFalse(controller.worker);
            Assert.assertEquals(observed.get().requests(), controller.requests());
            Assert.assertEquals(controller.counts(), new ForecastStudy.Counts(1, 1, 3, 0, 2, 0, 1, 1, 0));
        }
    }

    @Test
    public void repeatedDefenderRatingsOnlyForecastOnActualComputations() {
        pod();
        AiCache.clear();
        try (var scope = new ForecastStudy(game)) {
            AiAttackController.choosePreferredDefenderPlayer(ai, true);
            var cold = scope.counts();
            Assert.assertEquals(scope.lookups().size(), 3);
            Assert.assertEquals(scope.computations(), scope.lookups());
            Assert.assertEquals(cold, new ForecastStudy.Counts(3, 3, 3, 0, 2, 0, 1, 1, 0));
            AiAttackController.choosePreferredDefenderPlayer(ai, true);
            Assert.assertEquals(scope.counts(), cold);
            for (var opponent : ai.getOpponents()) {
                Assert.assertEquals(scope.lookups().get(opponent.getId()).intValue(), 2);
                Assert.assertEquals(scope.computations().get(opponent.getId()).intValue(), 1);
            }
            AiCache.clear();
            AiAttackController.choosePreferredDefenderPlayer(ai, true);
            Assert.assertEquals(scope.counts(), new ForecastStudy.Counts(6, 3, 6, 0, 4, 0, 2, 1, 0));
        } finally {
            AiCache.clear();
        }
    }

    @Test
    public void copyWithTheSamePlayerIdsStillComputesItsOwnRating() {
        pod();
        var copy = new GameSimulator(game, ai).getSimulatedGameState();
        var copiedAi = copy.getPlayer(ai.getId());
        var copiedOpponent = copy.getPlayer(opp.getId());
        Assert.assertNotSame(copiedAi, ai);
        Assert.assertNotSame(copiedOpponent, opp);
        AiCache.clear();
        try {
            int original = ComputerUtil.evaluateBoardPosition(ai, opp);
            try (var scope = new ForecastStudy(copy)) {
                Assert.assertTrue(scope.copy);
                Assert.assertEquals(ComputerUtil.evaluateBoardPosition(copiedAi, copiedOpponent), original);
                Assert.assertEquals(scope.counts().blockerTrials(), 1);
                Assert.assertEquals(scope.computations(), scope.lookups());
            }
        } finally {
            AiCache.clear();
            copy.closeEventObservations();
        }
    }

    @Test
    public void clearingTheCacheReflectsAHandChangeWithTheSamePlayerIdentities() {
        pod();
        AiCache.clear();
        try (var scope = new ForecastStudy(game)) {
            int before = ComputerUtil.evaluateBoardPosition(ai, opp);
            put("Forest", opp, ZoneType.Hand);
            int beforeClear = ComputerUtil.evaluateBoardPosition(ai, opp);
            AiCache.clear();
            int afterClear = ComputerUtil.evaluateBoardPosition(ai, opp);
            Assert.assertEquals(afterClear - before, 15);
            Assert.assertEquals(scope.lookups().get(opp.getId()).intValue(), 3);
            System.out.printf("RATING_CHANGE %d %d %d %d%n", before, beforeClear, afterClear,
                    scope.computations().get(opp.getId()));
        } finally {
            AiCache.clear();
        }
    }
}
