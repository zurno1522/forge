package forge.ai;

import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Set;

public class AiAvailableManaColorsTest extends AITest {
    @Test
    public void conditionalManaUsesPayerWithoutChangingPriorActivator() {
        var game = initAndCreateGame();
        Player payer = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card river = addCard("River of Tears", payer);
        SpellAbility mana = river.getManaAbilities().getFirst();
        mana.setActivatingPlayer(opponent);
        payer.addLandPlayedThisTurn();

        Assert.assertEquals(ComputerUtilCost.getAvailableManaColors(payer, List.of()), Set.of(MagicColor.Constant.BLACK));
        Assert.assertSame(mana.getActivatingPlayer(), opponent);
        Assert.assertSame(mana.getSubAbility().getActivatingPlayer(), opponent);
        payer.resetLandsPlayedThisTurn();
        Assert.assertEquals(ComputerUtilCost.getAvailableManaColors(payer, List.of()), Set.of(MagicColor.Constant.BLUE));
    }

    @Test
    public void reflectedManaLeavesBothPlayersAbilitiesAlone() {
        var game = initAndCreateGame();
        Player payer = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        Card orchard = addCard("Exotic Orchard", payer);
        Card river = addCard("River of Tears", opponent);
        opponent.addLandPlayedThisTurn();
        SpellAbility reflect = orchard.getManaAbilities().getFirst();
        SpellAbility riverMana = river.getManaAbilities().getFirst();
        reflect.setActivatingPlayer(null);
        riverMana.setActivatingPlayer(payer);

        Assert.assertEquals(ComputerUtilCost.getAvailableManaColors(payer, List.of()), Set.of(MagicColor.Constant.BLACK));
        Assert.assertNull(reflect.getActivatingPlayer());
        Assert.assertSame(riverMana.getActivatingPlayer(), payer);
        Assert.assertSame(riverMana.getSubAbility().getActivatingPlayer(), payer);
    }

    @Test
    public void includesProspectiveShockLandAndExcludesTappedSources() {
        var game = initAndCreateGame();
        Player payer = game.getPlayers().get(1);
        addCard("Forest", payer).setTapped(true);
        Card vents = addCardToZone("Steam Vents", payer, ZoneType.Hand);
        for (SpellAbility mana : vents.getManaAbilities()) {
            mana.setActivatingPlayer(null);
        }

        Assert.assertEquals(ComputerUtilCost.getAvailableManaColors(payer, vents),
                Set.of(MagicColor.Constant.BLUE, MagicColor.Constant.RED));
        for (SpellAbility mana : vents.getManaAbilities()) {
            Assert.assertNull(mana.getActivatingPlayer());
        }
    }
}
