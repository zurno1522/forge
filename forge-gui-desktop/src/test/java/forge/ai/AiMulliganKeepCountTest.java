package forge.ai;

import forge.ai.simulation.DeckPlan;
import forge.ai.simulation.OpeningHand;
import forge.game.GameStage;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** Original controller policy dispatch: raw rule count and scoring pending-count are distinct quantities. */
public class AiMulliganKeepCountTest extends AITest {
    @DataProvider public Object[][] cases() {
        final var result = new ArrayList<Object[]>();
        final int[][] inputs = {{6,7,1,0}, {5,7,2,0}, {7,7,0,0}, {10,7,3,3}, {9,7,3,2}, {10,7,99,3}, {7,7,-2,0}, {7,Integer.MIN_VALUE,3,3}, {7,Integer.MAX_VALUE,3,0}};
        for (String mode : List.of("SMART", "STANDARD", "FALLBACK")) { for (int[] c : inputs) { result.add(new Object[] {mode, c[0], c[1], c[2], c[3]}); } }
        return result.toArray(Object[][]::new);
    }
    @Test(dataProvider = "cases", groups = {"UnitTest", "fast"})
    public void nativeSmartStandardAndFallbackUseOnlyCardsStillPendingReturn(String mode, int hand, int maximum, int raw, int expected) throws Exception {
        final var game = initAndCreateGame(); game.setAge(GameStage.Mulligan); final var player = game.getPlayers().get(1); final var first = game.getPlayers().get(0);
        for (int i = 0; i < hand; i++) { addCardToZone("Forest", player, ZoneType.Hand); } player.setMaxHandSize(maximum);
        final var ai = (PlayerControllerAi) player.getController(); final var brain = Mockito.spy(ai.getAi());
        final var brains = PlayerControllerAi.class.getDeclaredField("brains"); brains.setAccessible(true); brains.set(ai, brain);
        Mockito.doReturn(!mode.equals("STANDARD")).when(brain).useSmartMulligan(); Mockito.doReturn(DeckPlan.NONE).when(brain).deckPlan(player);
        final var smartCounts = new ArrayList<Integer>(); final var standardCounts = new ArrayList<Integer>();
        try (final var smart = Mockito.mockStatic(OpeningHand.class); final var standard = Mockito.mockStatic(ComputerUtil.class)) {
            smart.when(() -> OpeningHand.keep(Mockito.eq(player), Mockito.any(), Mockito.anyInt(), Mockito.eq(false), Mockito.eq(DeckPlan.NONE), Mockito.anyInt())).thenAnswer(call -> {
                smartCounts.add(call.getArgument(2)); if (mode.equals("FALLBACK")) { throw new IllegalStateException("native smart fallback"); } return false;
            });
            standard.when(() -> ComputerUtil.wantMulligan(Mockito.eq(player), Mockito.anyInt())).thenAnswer(call -> { standardCounts.add(call.getArgument(1)); return false; });
            Assert.assertEquals(ai.mulliganKeepHand(first, raw), !mode.equals("SMART"));
            Assert.assertEquals(smartCounts, mode.equals("STANDARD") ? List.of() : List.of(expected));
            Assert.assertEquals(standardCounts, mode.equals("SMART") ? List.of() : List.of(expected));
            Mockito.verify(brain, Mockito.times(1)).useSmartMulligan(); Mockito.verify(brain, Mockito.times(mode.equals("STANDARD") ? 0 : 1)).deckPlan(player);
            Assert.assertEquals(player.getCardsIn(ZoneType.Hand).size(), hand); Assert.assertFalse(game.isRecordingAiDecisions()); Assert.assertNull(game.getEventObservationFailure());
        }
    }
}
