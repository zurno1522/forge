package forge.gamesimulationtests.util;

import forge.ai.simulation.SimulationTest;
import forge.game.Game;
import forge.game.GameAction;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.staticability.StaticAbility;
import forge.game.staticability.StaticAbilityLayer;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Random;

public class StaticAbilityZoneTest extends SimulationTest {
    @Test
    public void lieutenantNeedsAnOwnedControlledCommanderInPhase() {
        Game game = initAndCreateGame(false, 4);
        Player player = game.getPlayers().get(0);
        Player opponent = game.getPlayers().get(1);
        Card baloth = addCard("Thunderfoot Baloth", player);
        Card atarka = addCard("Atarka, World Render", player);
        Card stolen = addCard("Isamaru, Hound of Konda", opponent);
        opponent.addCommander(stolen);
        stolen.addTempController(player, game.getNextTimestamp());
        GameAction action = game.getAction();
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));

        player.addCommander(atarka);
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));
        atarka.addTempController(opponent, game.getNextTimestamp());
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));
        atarka.removeTempController(opponent);
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));

        atarka.phase(false);
        Assert.assertFalse(atarka.hasProperty("IsCommander", player, baloth, null));
        Assert.assertTrue(atarka.hasProperty("phasedOutIsCommander", player, baloth, null));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));
        atarka.phase(false);
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.MODIFYPT));
    }

    @Test
    public void implicitBattlefieldTracksLiveCreatureThresholds() {
        Game game = initAndCreateGame(false, 4);
        GameAction action = game.getAction();
        Player player = game.getPlayers().get(0);
        addCard("Jetmir, Nexus of Revels", player);
        addCard("Grizzly Bears", player);
        addCard("Grizzly Bears", game.getPlayers().get(1));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, null));

        addCard("Grizzly Bears", player);
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, null));
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.ABILITIES));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, StaticAbilityLayer.COLOR));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.ABILITIES));
    }

    @Test
    public void explicitZonesRespectLayerAndSuppression() {
        Game game = initAndCreateGame();
        GameAction action = game.getAction();
        Card host = addCard("Grizzly Bears", game.getPlayers().get(0));
        StaticAbility grant = host.addStaticAbility("Mode$ Continuous | Affected$ Creature.YouCtrl"
                + " | AffectedZone$ Hand, Stack | AddKeyword$ Flash");
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Hand, null));
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.ABILITIES));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.MODIFYPT));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Battlefield, null));
        grant.setSuppressed(true);
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Stack, null));
        host.addStaticAbility("Mode$ Continuous | Affected$ Creature.YouCtrl | AffectedZone$ All | AddPower$ 1");
        Assert.assertTrue(action.hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.MODIFYPT));
        Assert.assertFalse(action.hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.ABILITIES));
    }

    @Test
    public void stackQueryEvaluatesConditionsInOrderUntilFirstMatch() {
        Game game = initAndCreateGame();
        Card host = addCard("Grizzly Bears", game.getPlayers().get(0));
        host.setSVar("X", "Count$Random.1.2");
        String condition = "Mode$ Continuous | Affected$ Creature.YouCtrl | CheckSVar$ X | SVarCompare$ GE1";
        host.addStaticAbility(condition + " | AddPower$ 1");
        host.addStaticAbility(condition + " | AddKeyword$ Flying");
        host.addStaticAbility("Mode$ Continuous | Affected$ Creature.YouCtrl | AffectedZone$ Stack | AddKeyword$ Flash");
        host.addStaticAbility(condition + " | AddKeyword$ Haste");

        Random original = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(73));
            Random expected = new Random(73);
            expected.nextInt(2);
            expected.nextInt(2);
            Assert.assertTrue(game.getAction().hasStaticAbilityAffectingZone(ZoneType.Stack, StaticAbilityLayer.ABILITIES));
            Assert.assertEquals(MyRandom.getRandom().nextLong(), expected.nextLong());
        } finally {
            MyRandom.setRandom(original);
        }
    }
}
