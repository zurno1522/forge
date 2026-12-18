package forge.ai;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.cost.Cost;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Random;

public class AiConvokeTest extends AITest {

    private SpellAbility inHand(String name, Player ai) {
        SpellAbility sa = addCardToZone(name, ai, ZoneType.Hand).getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    private boolean aiCasts(Player ai, SpellAbility sa) {
        MyRandom.setRandom(new Random(0));
        List<SpellAbility> plays = ((PlayerControllerAi) ai.getController()).getAi().chooseSpellAbilityToPlay();
        return plays != null && plays.stream().anyMatch(p -> p.getHostCard() == sa.getHostCard());
    }

    @Test
    public void convokingCannotAlsoSupplyJasperaSentinelsSecondTap() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_END, game.getPlayers().get(0));
        Card sentinel = addCard("Jaspera Sentinel", ai);
        sentinel.setSickness(false);
        addCards("Savannah Lions", 2, ai);
        addCards("Grizzly Bears", 2, ai);
        SpellAbility march = inHand("March of the Multitudes", ai);

        // Four convokers cover {1}{G}{W}{W}. No other creature can help the Sentinel.
        AssertJUnit.assertEquals(1, ComputerUtilMana.determineLeftoverMana(march, ai, false));
        AssertJUnit.assertFalse(ComputerUtilMana.canPayManaCost(march, ai, 2, false));
        for (Card card : ai.getCardsIn(ZoneType.Battlefield)) {
            AssertJUnit.assertFalse(card.isTapped());
        }

        Card forest = addCard("Forest", ai);
        AssertJUnit.assertEquals(2, ComputerUtilMana.determineLeftoverMana(march, ai, false));
        march.setXManaCostPaid(2);
        AssertJUnit.assertTrue(ComputerUtilMana.payManaCost(march.getPayCosts(), ai, march, false));
        AssertJUnit.assertEquals(4, march.getTappedForConvoke().size());
        AssertJUnit.assertTrue(forest.isTapped());
        AssertJUnit.assertFalse(sentinel.isTapped());
    }

    @Test
    public void aConvokeForecastDoesNotReserveTapsForAnIndependentEffectPayment() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_END, game.getPlayers().get(0));
        Card sentinel = addCard("Jaspera Sentinel", ai);
        sentinel.setSickness(false);
        Card emmara = addCard("Emmara, Soul of the Accord", ai);
        SpellAbility march = inHand("March of the Multitudes", ai);

        AssertJUnit.assertFalse(ComputerUtilMana.canPayManaCost(march, ai, 1, false));
        AssertJUnit.assertTrue(march.getTappedForConvoke().contains(emmara));
        // The Sentinel can tap Emmara when paying a separate cost without convoke.
        AssertJUnit.assertTrue(ComputerUtilMana.canPayManaCost(new Cost("1", true), march, ai, 0, true));

        addCards("Forest", 3, ai);
        addCards("Plains", 3, ai);
        AssertJUnit.assertEquals(4, ComputerUtilMana.determineLeftoverMana(march, ai, false));
        march.setXManaCostPaid(4);
        AssertJUnit.assertTrue(ComputerUtilMana.payManaCost(march.getPayCosts(), ai, march, false));
        AssertJUnit.assertTrue(emmara.isTapped());
        AssertJUnit.assertFalse(sentinel.isTapped());
    }

    @Test
    public void scanSeesConvokeOnlySpellInMainOne() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Raging Goblin", 4, ai);
        SpellAbility stoke = inHand("Stoke the Flames", ai); // {2}{R}{R}

        AssertJUnit.assertTrue(AvailableActions.collectActionable(ai, 5000).contains(stoke.getHostCard().getView()));
    }

    @Test
    public void landsPayBeforeCreatures() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Mountain", 4, ai);
        addCards("Hill Giant", 4, ai);
        SpellAbility stoke = inHand("Stoke the Flames", ai);

        AssertJUnit.assertTrue(ComputerUtilMana.canPayManaCost(stoke, ai, 0, false));
        AssertJUnit.assertTrue(stoke.getTappedForConvoke().isEmpty());
    }

    @Test
    public void aiConvokesWithCreaturesThatCannotAttack() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Savannah Lions", 3, ai); // summoning sick
        SpellAbility soul = inHand("Martyr's Soul", ai); // {2}{W}, PlayMain1

        AssertJUnit.assertTrue(aiCasts(ai, soul));
    }

    @Test
    public void aiRatherAttacksThanConvokesWithItsAttackers() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        for (Card c : addCards("Savannah Lions", 3, ai)) {
            c.setSickness(false);
        }
        SpellAbility soul = inHand("Martyr's Soul", ai);
        AssertJUnit.assertTrue(ComputerUtilMana.canPayManaCost(soul, ai, 0, false));

        AssertJUnit.assertFalse(aiCasts(ai, soul));
    }

    @Test
    public void aiKeepsNextTurnsBlockersInMainOne() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCard("Grizzly Bears", game.getPlayers().get(0));
        addCards("Hill Giant", 2, ai); // summoning sick, one of them blocks the bears
        addCard("Savannah Lions", ai);
        SpellAbility soul = inHand("Martyr's Soul", ai);
        AssertJUnit.assertTrue(ComputerUtilMana.canPayManaCost(soul, ai, 0, false));

        AssertJUnit.assertFalse(aiCasts(ai, soul));
    }
}
