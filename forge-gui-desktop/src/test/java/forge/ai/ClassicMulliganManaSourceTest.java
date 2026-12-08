package forge.ai;

import forge.game.Game;
import forge.game.GameStage;
import forge.game.card.CardCollection;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Real classic opening-hand scorer using printed cards, not mocked mana/source scores. */
public class ClassicMulliganManaSourceTest extends AITest {
    private Player fixture(boolean landsInLibrary) {
        final Game game = initAndCreateGame();
        game.setAge(GameStage.Mulligan);
        final Player player = game.getPlayers().get(1);
        if (landsInLibrary) {
            for (int i = 0; i < 9; i++) { addCardToZone("Island", player, ZoneType.Library); }
            for (int i = 0; i < 8; i++) { addCardToZone("Mountain", player, ZoneType.Library); }
        }
        for (int i = 0; i < 20; i++) { addCardToZone("Grizzly Bears", player, ZoneType.Library); }
        return player;
    }

    private void hand(Player player, String source, int spells) {
        addCardToZone(source, player, ZoneType.Hand);
        addCardToZone(source, player, ZoneType.Hand);
        final String[] names = {"Grizzly Bears", "Hill Giant", "Shock", "Air Elemental", "Grizzly Bears"};
        for (int i = 0; i < spells; i++) { addCardToZone(names[i], player, ZoneType.Hand); }
    }

    @DataProvider
    public Object[][] sources() {
        return new Object[][] {
                {"Memnite", true}, {"Ornithopter", true},
                {"Mox Diamond", true}, {"Mox Opal", true}, {"Mox Amber", true},
                {"Chrome Mox", true}, {"Lion's Eye Diamond", true},
                {"Everflowing Chalice", true}, {"Mox Tantalite", true}, {"Lotus Bloom", true},
                {"Mutagenic Growth", true}, {"Leyline of Sanctity", true}, {"Sol Ring", true},
                {"Mox Emerald", false}, {"Lotus Petal", false}, {"Mana Crypt", false}, {"Island", false}
        };
    }

    @Test(dataProvider = "sources", groups = {"UnitTest", "fast"})
    public void classicKeepCountsOnlyUnconditionalUsableFreeArtifactMana(String source, boolean mulligan) {
        final Player player = fixture(true);
        hand(player, source, 5);
        final var original = new CardCollection(player.getCardsIn(ZoneType.Hand));
        try {
            Assert.assertEquals(ComputerUtil.wantMulligan(player, 0), mulligan, source);
            Assert.assertEquals(ComputerUtil.scoreHand(player.getCardsIn(ZoneType.Hand), player, 0) <= 0,
                    mulligan, "The actual scorer and classic caller agree");
            Assert.assertEquals(player.getCardsIn(ZoneType.Hand).size(), 7);
            for (int i = 0; i < original.size(); i++) {
                Assert.assertSame(player.getCardsIn(ZoneType.Hand).get(i), original.get(i));
            }
            Assert.assertFalse(player.getGame().isRecordingAiDecisions());
        } finally { player.getGame().closeEventObservations(); }
    }

    @DataProvider
    public Object[][] stopping() { return new Object[][] {{true, 2}, {false, 5}}; }

    @Test(dataProvider = "stopping", groups = {"UnitTest", "fast"})
    public void preservesExistingLowHandAndLandlessLibraryStopping(boolean landsInLibrary, int spells) {
        final Player player = fixture(landsInLibrary);
        hand(player, "Memnite", spells);
        try { Assert.assertFalse(ComputerUtil.wantMulligan(player, 0)); }
        finally { player.getGame().closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void conditionalArtifactsDoNotRescueASingleLandHand() {
        final Player player = fixture(true);
        hand(player, "Mox Opal", 4);
        addCardToZone("Island", player, ZoneType.Hand);
        try { Assert.assertTrue(ComputerUtil.wantMulligan(player, 0)); }
        finally { player.getGame().closeEventObservations(); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualStandardControllerUsesTheCorrectedNativeScore() throws Exception {
        final Player player = fixture(true);
        hand(player, "Memnite", 5);
        final PlayerControllerAi ai = (PlayerControllerAi) player.getController();
        final AiController brain = Mockito.spy(ai.getAi());
        final var brains = PlayerControllerAi.class.getDeclaredField("brains");
        brains.setAccessible(true);
        brains.set(ai, brain);
        Mockito.doReturn(false).when(brain).useSmartMulligan();
        try {
            Assert.assertFalse(ai.mulliganKeepHand(player.getGame().getPlayers().get(0), 0));
            Mockito.verify(brain, Mockito.times(1)).useSmartMulligan();
            Assert.assertEquals(player.getCardsIn(ZoneType.Hand).size(), 7);
            Assert.assertNull(player.getGame().getEventObservationFailure());
        } finally { player.getGame().closeEventObservations(); }
    }
}
