package forge.ai.simulation;

import org.testng.Assert;
import org.testng.annotations.Test;

import forge.card.CardStateName;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

public class GameCopierPrintedCardTest extends SimulationTest {
    @Test
    public void landEntryUsesTheBattlefieldOfEachRollout() {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        addCard("Plains", ai);
        final Card glade = addCardToZone("Cinder Glade", ai, ZoneType.Hand);
        final Card plains = addCardToZone("Plains", ai, ZoneType.Hand);

        final GameSimulator oneBasic = GameSimulator.forRollout(game, ai, false);
        final GameSimulator twoBasics = GameSimulator.forRollout(game, ai, false);
        final Card first = enter(oneBasic, glade);
        Assert.assertTrue(first.isTapped(), "Cinder Glade requires two basic lands to enter untapped");
        Assert.assertTrue(twoBasics.getGameCopier().find(glade).isInZone(ZoneType.Hand));

        enter(twoBasics, plains);
        final Card second = enter(twoBasics, glade);
        Assert.assertFalse(second.isTapped(), "Only this rollout controls two basics");
        Assert.assertTrue(first.isTapped());
        Assert.assertTrue(glade.isInZone(ZoneType.Hand));
        Assert.assertTrue(plains.isInZone(ZoneType.Hand));
        Assert.assertFalse(glade.isTapped());
    }

    private static Card enter(final GameSimulator sim, final Card original) {
        final Card copy = sim.getGameCopier().find(original);
        // Entry replacements consult the battlefield snapshot taken before each separate move.
        sim.getSimulatedGameState().copyLastState();
        final Card entered = sim.getSimulatedGameState().getAction().moveToPlay(copy, null, null);
        Assert.assertTrue(entered.isInZone(ZoneType.Battlefield));
        Assert.assertSame(entered.getController(), sim.getSimulatedAiPlayer());
        return entered;
    }

    @Test
    public void transformingACopyLeavesTheLiveCardAndSiblingOnTheirFrontFace() {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        final Card delver = addCard("Delver of Secrets", ai);
        final GameSimulator first = GameSimulator.forRollout(game, ai, false);
        final GameSimulator second = GameSimulator.forRollout(game, ai, false);
        final Card copy = first.getGameCopier().find(delver);
        final Card sibling = second.getGameCopier().find(delver);

        Assert.assertTrue(copy.hasState(CardStateName.Backside));
        Assert.assertTrue(copy.changeToState(CardStateName.Backside));
        Assert.assertEquals(copy.getName(), "Insectile Aberration");
        Assert.assertEquals(copy.getNetPower(), 3);
        Assert.assertTrue(copy.hasKeyword(Keyword.FLYING));
        Assert.assertEquals(sibling.getName(), "Delver of Secrets");
        Assert.assertEquals(delver.getName(), "Delver of Secrets");
        Assert.assertFalse(sibling.hasKeyword(Keyword.FLYING));
        Assert.assertFalse(delver.hasKeyword(Keyword.FLYING));
    }
}
