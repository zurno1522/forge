package forge.ai;

import forge.ai.ability.DrawAi;
import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Native DrawAi amounts/targets, with real card abilities and no fabricated policy result packets. */
public class DrawAiHandLimitTest extends AITest {
    private record Fixture(Game game, Player ai, Player opp, SpellAbility ability, List<Map<String, Object>> events) { }
    private Fixture fixture(String card, int hand, int library, int mana, boolean recording) {
        final Game game = initAndCreateGame(); final Player ai = game.getPlayers().get(1), opp = game.getPlayers().get(0);
        for (int i = 0; i < hand; i++) { addCardToZone("Forest", ai, ZoneType.Hand); }
        for (int i = 0; i < library; i++) { addCardToZone("Island", ai, ZoneType.Library); }
        for (int i = 0; i < 40; i++) { addCardToZone("Mountain", opp, ZoneType.Library); }
        for (int i = 0; i < mana; i++) { addCardToZone(card.equals("Damnable Pact") ? "Swamp" : "Island", ai, ZoneType.Battlefield); }
        final var ability = addCardToZone(card, ai, ZoneType.Hand).getFirstSpellAbility(); ability.setActivatingPlayer(ai);
        final var events = new ArrayList<Map<String, Object>>(); game.setRecordAiDecisions(recording);
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent c) { events.add(c.data()); } });
        return new Fixture(game, ai, opp, ability, events);
    }
    @DataProvider public Object[][] fixedCards() { return new Object[][] {{"Divination", false}, {"Divination", true}, {"Inspiration", false}, {"Inspiration", true}, {"Risk Factor", false}, {"Risk Factor", true}}; }
    @Test(dataProvider = "fixedCards", groups = {"UnitTest", "fast"})
    public void unlimitedFixedDrawAndCurseIgnoreInactiveMaximumAndKeepActualTargetsAndRecordedResult(String card, boolean recording) {
        final var f = fixture(card, 10, 30, 4, recording); f.ai.setUnlimitedHandSize(true);
        for (int inactive : new int[] {7, -2, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            f.ai.setMaxHandSize(inactive); Assert.assertTrue(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay(), card + ": " + inactive);
            if (f.ability.usesTargeting()) { Assert.assertSame(f.ability.getTargets().getFirstTargetedPlayer(), card.equals("Risk Factor") ? f.opp : f.ai); }
        }
        if (recording) {
            final var parents = f.events.stream().filter(e -> "DRAW_POLICY_RESULT".equals(e.get("choiceType"))).map(e -> e.get("choiceId")).collect(java.util.stream.Collectors.toSet());
            Assert.assertEquals(parents.size(), 4); final var completed = f.events.stream().filter(e -> "COMPLETED".equals(e.get("status")) && parents.contains(e.get("choiceId"))).toList(); Assert.assertEquals(completed.size(), 4);
            Assert.assertTrue(completed.stream().allMatch(e -> Boolean.TRUE.equals(((Map<?, ?>) e.get("selection")).get("result"))));
        } else { Assert.assertTrue(f.events.isEmpty()); }
        Assert.assertNull(f.game.getEventObservationFailure()); Assert.assertEquals(f.ai.getCardsIn(ZoneType.Hand).size(), 11);
    }
    @DataProvider public Object[][] finite() { return new Object[][] {{"Divination", 10, true, false}, {"Divination", 7, false, true}, {"Inspiration", 10, true, false}, {"Inspiration", 10, false, true}, {"Risk Factor", 0, true, true}, {"Risk Factor", 10, true, false}}; }
    @Test(dataProvider = "finite", groups = {"UnitTest", "fast"})
    public void ordinaryFiniteHandAndTurnPreferencesRemainUnchanged(String card, int hand, boolean ownTurn, boolean expected) {
        final var f = fixture(card, hand, 30, 4, false); f.ai.setMaxHandSize(7);
        f.game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ownTurn ? f.ai : f.opp);
        Assert.assertEquals(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay(), expected);
    }
    @DataProvider public Object[][] unlimitedX() { return new Object[][] {{7}, {-2}, {Integer.MIN_VALUE}, {Integer.MAX_VALUE}}; }
    @Test(dataProvider = "unlimitedX", groups = {"UnitTest", "fast"})
    public void unlimitedXIsLimitedByRealAvailableManaRatherThanInactiveHandHeadroom(int inactive) {
        final var f = fixture("Blue Sun's Zenith", 10, 30, 12, false); f.ai.setUnlimitedHandSize(true); f.ai.setMaxHandSize(inactive);
        Assert.assertTrue(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay()); Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(9)); Assert.assertSame(f.ability.getTargets().getFirstTargetedPlayer(), f.ai);
    }
    @DataProvider public Object[][] exhaustedX() { return new Object[][] {{7}, {-2}, {Integer.MIN_VALUE}}; }
    @Test(dataProvider = "exhaustedX", groups = {"UnitTest", "fast"})
    public void overfullFiniteHandCannotProduceNegativeUnaffordableXFromAbsOrOverflow(int maximum) {
        final var f = fixture("Blue Sun's Zenith", 10, 30, 12, false); f.ai.setMaxHandSize(maximum);
        Assert.assertFalse(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay()); Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(0)); Assert.assertTrue(f.ability.getTargets().isEmpty());
    }
    @DataProvider public Object[][] cached() { return new Object[][] {{false, 0}, {true, 10}}; }
    @Test(dataProvider = "cached", groups = {"UnitTest", "fast"})
    public void cachedDrawbackRetainsOriginalXWhenUnlimitedAndClampsFiniteRefinementWithoutNegativeAmounts(boolean unlimited, int expected) {
        final var f = fixture("Blue Sun's Zenith", 10, 30, 15, false); f.ai.setUnlimitedHandSize(unlimited); f.ai.setMaxHandSize(-2);
        final var sub = (AbilitySub) AbilityFactory.getAbility("DB$ Draw | NumCards$ X | ValidTgts$ Player", f.ability.getHostCard()); f.ability.setSubAbility(sub); sub.setActivatingPlayer(f.ai); f.ability.setXManaCostPaid(10);
        Assert.assertTrue(new DrawAi().chkDrawback(f.ai, sub).willingToPlay()); Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(expected)); Assert.assertSame(sub.getTargets().getFirstTargetedPlayer(), f.ai);
    }
    @DataProvider public Object[][] safety() { return new Object[][] {{"Divination", 1, false}, {"Inspiration", 1, false}, {"Divination", 3, false}, {"Inspiration", 3, false}, {"Divination", 5, false}, {"Inspiration", 5, false}, {"Divination", 6, true}, {"Inspiration", 6, true}}; }
    @Test(dataProvider = "safety", groups = {"UnitTest", "fast"})
    public void unlimitedHandDoesNotBypassNativeLibrarySafety(String card, int library, boolean expected) {
        final var f = fixture(card, 10, library, 4, false); f.ai.setUnlimitedHandSize(true); f.ai.setMaxHandSize(-2);
        Assert.assertEquals(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay(), expected);
    }
    @DataProvider public Object[][] mandatory() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "mandatory", groups = {"UnitTest", "fast"})
    public void mandatoryNativeDrawStillProceedsDespiteHandOrLibraryPreference(boolean unlimited) {
        final var f = fixture("Divination", 10, 1, 4, false); f.ai.setUnlimitedHandSize(unlimited); f.ai.setMaxHandSize(-2);
        Assert.assertTrue(new DrawAi().doTriggerNoCostWithSubs(f.ai, f.ability, true).willingToPlay());
    }
    @Test(groups = {"UnitTest", "fast"})
    public void unlimitedHandDoesNotBypassTargetedLifeLossSafety() {
        final var f = fixture("Damnable Pact", 10, 100, 40, false); f.ai.setUnlimitedHandSize(true); f.ai.setMaxHandSize(-2); f.opp.setLife(100, null);
        Assert.assertTrue(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay());
        Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(15)); Assert.assertSame(f.ability.getTargets().getFirstTargetedPlayer(), f.ai);
    }

    @DataProvider public Object[][] affordable() { return new Object[][] {{false, 4, 1}, {false, 5, 2}, {false, 6, 2}, {true, 4, 1}, {true, 5, 2}, {true, 6, 2}}; }
    @Test(dataProvider = "affordable", groups = {"UnitTest", "fast"})
    public void laterLibraryRefinementCannotIncreaseTheAlreadyAffordableX(boolean unlimited, int mana, int expected) {
        final var f = fixture("Blue Sun's Zenith", 0, 4, mana, false); f.ai.setUnlimitedHandSize(unlimited);
        Assert.assertTrue(new DrawAi().chkDrawback(f.ai, f.ability).willingToPlay());
        Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(expected));
        Assert.assertTrue(ComputerUtilCost.canPayCost(f.ability, f.ai, false), "Library safety increased X beyond real available mana");
    }
    @Test(dataProvider = "mandatory", groups = {"UnitTest", "fast"})
    public void mandatoryCachedDrawbackWithEmptyLibraryCannotRefineXBelowZero(boolean unlimited) {
        final var f = fixture("Blue Sun's Zenith", 0, 0, 15, false); f.ai.setUnlimitedHandSize(unlimited);
        final var sub = (AbilitySub) AbilityFactory.getAbility("DB$ Draw | NumCards$ X | ValidTgts$ Player", f.ability.getHostCard());
        f.ability.setSubAbility(sub); sub.setActivatingPlayer(f.ai); f.ability.setXManaCostPaid(10);
        Assert.assertTrue(new DrawAi().doTriggerNoCostWithSubs(f.ai, sub, true).willingToPlay());
        Assert.assertEquals(f.ability.getXManaCostPaid(), Integer.valueOf(0)); Assert.assertSame(sub.getTargets().getFirstTargetedPlayer(), f.ai);
    }
}
