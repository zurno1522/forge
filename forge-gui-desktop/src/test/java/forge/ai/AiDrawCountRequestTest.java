package forge.ai;

import forge.game.Game;
import forge.game.ability.AbilityFactory;
import forge.game.player.NumberChoiceContext;
import forge.game.player.Player;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class AiDrawCountRequestTest extends AITest {
    private record Fixture(Game game, Player ai, SpellAbility draw, List<Map<String, Object>> events) { }

    private Fixture fixture() {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1);
        for (final Player p : game.getPlayers()) {
            for (int i = 0; i < 20; i++) { addCardToZone("Forest", p, ZoneType.Library); }
        }
        final var host = addCardToZone("Indentured Djinn", ai, ZoneType.Battlefield);
        final SpellAbility draw = AbilityFactory.getAbility(
                "AB$ Draw | Cost$ 0 | Defined$ You | NumCards$ 3 | Upto$ True | AILogic$ OptionalDraw", host);
        draw.setActivatingPlayer(ai);
        final var events = new ArrayList<Map<String, Object>>();
        game.setRecordAiDecisions(true);
        game.observeEventEmission(event -> { if (event instanceof AiChoiceEvent c) { events.add(c.data()); } });
        return new Fixture(game, ai, draw, events);
    }

    private List<Map<String, Object>> starts(Fixture f) {
        return f.events.stream().filter(e -> "NUMBER_SELECTION".equals(e.get("choiceType"))).toList();
    }
    private Map<?, ?> parameters(Map<String, Object> start) {
        return (Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) start.get("inputContext")).get("policy")).get("receivedParameters");
    }
    private Map<?, ?> receipt(Map<String, Object> start) {
        return (Map<?, ?>) ((Map<?, ?>) start.get("options")).get("callbackParameters");
    }
    private NumberChoiceContext request(Fixture f) {
        return new NumberChoiceContext(NumberChoiceContext.Origin.DRAW_UPTO, f.draw, f.ai, 0, 3);
    }

    @DataProvider public Object[][] dispatch() { return new Object[][] {{"DIRECT"}, {"WRAPPED"}, {"SUBABILITY"}, {"OTHER_DRAWER"}}; }
    @Test(dataProvider = "dispatch", groups = {"UnitTest", "fast"})
    public void actualResolutionBindsTheExecutingDrawAndFreezesInputBeforeDrawing(String mode) {
        final Fixture f = fixture();
        SpellAbility root = f.draw;
        if (mode.equals("WRAPPED")) {
            root = new WrappedAbility(f.draw.getHostCard().getTriggers().get(0), f.draw, null);
            root.setActivatingPlayer(f.ai);
        } else if (mode.equals("SUBABILITY")) {
            root = AbilityFactory.getAbility("AB$ GainLife | Cost$ 0 | Defined$ You | LifeAmount$ 1", f.draw.getHostCard());
            root.setActivatingPlayer(f.ai);
            final var sub = (AbilitySub) AbilityFactory.getAbility(
                    "DB$ Draw | Defined$ You | NumCards$ 3 | Upto$ True | AILogic$ OptionalDraw", f.draw.getHostCard());
            root.setSubAbility(sub);
        }
        if (mode.equals("OTHER_DRAWER")) {
            root = AbilityFactory.getAbility("AB$ Draw | Cost$ 0 | Defined$ Player.Opponent | NumCards$ 3 | Upto$ True | AILogic$ OptionalDraw", f.draw.getHostCard());
            root.setActivatingPlayer(f.ai);
        }
        final Player drawer = mode.equals("OTHER_DRAWER") ? f.game.getPlayers().get(0) : f.ai;
        final int drawerIndex = mode.equals("OTHER_DRAWER") ? 0 : 1;
        f.game.getStack().addAndUnfreeze(root);
        f.game.getStack().resolveStack();
        Assert.assertEquals(starts(f).size(), 1);
        final var start = starts(f).get(0);
        Assert.assertEquals(start.get("stage"), "RESOLUTION");
        Assert.assertEquals(parameters(start), Map.of("kind", "DRAW_COUNT_REQUEST", "drawer", "p" + drawerIndex, "minimum", 0, "maximum", 3));
        Assert.assertEquals(receipt(start).get("coverage"), "COMPLETE");
        final var context = (Map<?, ?>) start.get("inputContext");
        Assert.assertEquals(context.get("schemaVersion"), 31);
        final var players = (List<?>) ((Map<?, ?>) context.get("policy")).get("players");
        Assert.assertEquals(((Map<?, ?>) players.get(drawerIndex)).get("libraryCount"), 20);
        Assert.assertEquals(start.get("chooserPlayerId"), drawer.getId());
        Assert.assertEquals(drawer.getCardsIn(ZoneType.Hand).size(), 3);
        Assert.assertEquals(drawer.getCardsIn(ZoneType.Library).size(), 17);
        final var terminals = f.events.stream().filter(e -> start.get("choiceId").equals(e.get("choiceId")) && !"STARTED".equals(e.get("status"))).toList();
        Assert.assertEquals(terminals.size(), 1);
        Assert.assertEquals(((Map<?, ?>) terminals.get(0).get("selection")).get("value"), 3);
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void genericDrawLookingCallsAndMapOverloadsDoNotInventARequest() {
        final var f = fixture();
        f.ai.getController().chooseNumber(f.draw, "Draw up to three", 0, 3);
        f.ai.getController().chooseNumber(f.draw, "Draw up to three", 0, 3, Map.of());
        f.ai.getController().chooseNumberWithContext(f.draw, "draw", 0, 3, null);
        Assert.assertEquals(starts(f).size(), 3);
        for (var start : starts(f)) { Assert.assertEquals(receipt(start).get("kind"), "NONE"); }
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nonResolutionAndPlanningKeepDiagnosticsWithoutGrantingPolicyParameters() {
        final var f = fixture();
        f.ai.getController().chooseNumberWithContext(f.draw, "draw", 0, 3, request(f));
        f.game.getStack().setResolving(true);
        AiChoiceRecorder.planning(f.ai, () -> f.ai.getController().chooseNumberWithContext(f.draw, "draw", 0, 3, request(f)));
        for (var start : starts(f)) {
            Assert.assertEquals(receipt(start).get("kind"), "DRAW_COUNT_REQUEST");
            Assert.assertNull(parameters(start));
            Assert.assertTrue(start.get("inputContext").toString().contains("UNSUPPORTED"));
        }
        Assert.assertEquals(starts(f).size(), 2);
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void mismatchedMetadataIsUnsupportedAndDoesNotAlterTheOriginalResult() {
        final var f = fixture();
        final var foreign = initAndCreateGame().getPlayers().get(1);
        final List<NumberChoiceContext> invalid = List.of(
                new NumberChoiceContext(null, f.draw, f.ai, 0, 3),
                new NumberChoiceContext(NumberChoiceContext.Origin.DRAW_UPTO, f.draw, foreign, 0, 3),
                new NumberChoiceContext(NumberChoiceContext.Origin.DRAW_UPTO, f.draw, f.ai, 0, 4),
                new NumberChoiceContext(NumberChoiceContext.Origin.DRAW_UPTO, null, f.ai, 0, 3));
        for (var context : invalid) {
            Assert.assertEquals(f.ai.getController().chooseNumberWithContext(f.draw, "draw", 0, 3, context), 3);
        }
        Assert.assertEquals(starts(f).size(), invalid.size());
        for (var start : starts(f)) { Assert.assertEquals(receipt(start).get("coverage"), "UNSUPPORTED"); }
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void customAiAndOtherControllersKeepTheirOriginalVirtualOverrideAndException() {
        final var f = fixture(); final var calls = new AtomicInteger();
        final var error = new IllegalStateException("original selector");
        final var custom = new PlayerControllerAi(f.game, f.ai, f.ai.getLobbyPlayer()) {
            @Override public int chooseNumber(SpellAbility sa, String title, int min, int max) {
                calls.incrementAndGet(); throw error;
            }
        };
        Assert.assertSame(Assert.expectThrows(IllegalStateException.class,
                () -> custom.chooseNumberWithContext(f.draw, "draw", 0, 3, request(f))), error);
        final var other = new PlayerControllerForTests(f.game, f.ai, f.ai.getLobbyPlayer()) {
            @Override public int chooseNumber(SpellAbility sa, String title, int min, int max) { calls.incrementAndGet(); return 2; }
        };
        Assert.assertEquals(other.chooseNumberWithContext(f.draw, "draw", 0, 3, request(f)), 2);
        Assert.assertEquals(calls.get(), 2);
        Assert.assertTrue(f.events.isEmpty());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void recordingOffStillCallsTheNativeSelectorWithoutObservations() {
        final var f = fixture(); f.game.setRecordAiDecisions(false);
        Assert.assertEquals(f.ai.getController().chooseNumberWithContext(f.draw, "draw", 0, 3, request(f)), 3);
        Assert.assertTrue(f.events.isEmpty());
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unregisteredNativeControllerCannotBorrowTheCurrentControllersTypedPermission() {
        final var f = fixture();
        final var unregistered = new PlayerControllerAi(f.game, f.ai, f.ai.getLobbyPlayer());
        Assert.assertNotSame(f.ai.getController(), unregistered);
        Assert.assertEquals(unregistered.chooseNumberWithContext(f.draw, "draw", 0, 3, request(f)), 3);
        Assert.assertEquals(starts(f).size(), 1);
        Assert.assertEquals(receipt(starts(f).get(0)).get("coverage"), "UNSUPPORTED");
        Assert.assertNull(parameters(starts(f).get(0)));
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeDrawLimitAdjustsTheRequestAndAUsedLimitSkipsTheNextNumericChoice() {
        final var f = fixture();
        addCardToZone("Spirit of the Labyrinth", f.ai, ZoneType.Battlefield);
        f.game.getStack().addAndUnfreeze(f.draw); f.game.getStack().resolveStack();
        Assert.assertEquals(starts(f).size(), 1);
        Assert.assertEquals(parameters(starts(f).get(0)).get("maximum"), 1);
        Assert.assertEquals(f.ai.getCardsIn(ZoneType.Hand).size(), 1);
        f.game.getStack().addAndUnfreeze(f.draw); f.game.getStack().resolveStack();
        Assert.assertEquals(starts(f).size(), 1);
        Assert.assertEquals(f.ai.getCardsIn(ZoneType.Hand).size(), 1);
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void declinedConfirmationAndZeroAmountDoNotManufactureNumericZeroChoices() {
        final var f = fixture();
        for (int amount : new int[] {0, 20}) {
            final var draw = AbilityFactory.getAbility("AB$ Draw | Cost$ 0 | Defined$ You | NumCards$ " + amount
                    + " | Upto$ True | AILogic$ OptionalDraw", f.draw.getHostCard());
            draw.setActivatingPlayer(f.ai);
            f.game.getStack().addAndUnfreeze(draw); f.game.getStack().resolveStack();
        }
        Assert.assertTrue(starts(f).isEmpty());
        Assert.assertTrue(f.ai.getCardsIn(ZoneType.Hand).isEmpty());
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @DataProvider public Object[][] bypass() { return new Object[][] {{"OFF"}, {"COPY"}, {"HIDDEN"}}; }
    @Test(dataProvider = "bypass", groups = {"UnitTest", "fast"})
    public void bypassesSpendNoInputBudgetAndKeepTheOriginalCallback(String mode) {
        final var f = fixture();
        final var state = ((PlayerControllerAi) f.ai.getController()).inputContextState();
        final long before = state.remainingWork();
        if (mode.equals("OFF")) { f.game.setRecordAiDecisions(false); }
        if (mode.equals("COPY")) { f.game.markAsSimulationCopy(); }
        if (mode.equals("HIDDEN")) { f.draw.getHostCard().turnFaceDown(); }
        final var calls = new AtomicInteger();
        Assert.assertEquals(AiNumberChoiceRecorder.controllerRangeWithContext((PlayerControllerAi) f.ai.getController(), f.ai, f.draw, 0, 3, request(f),
                () -> { calls.incrementAndGet(); return 4; }), 4);
        Assert.assertEquals(calls.get(), 1);
        Assert.assertEquals(state.remainingWork(), before);
        Assert.assertFalse(f.events.toString().contains("DRAW_COUNT_REQUEST"));
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void typedProjectionChargesRequestAndHandLimitFieldsAndPreservesActualReturnsAndErrors() {
        final var f = fixture(); f.game.getStack().setResolving(true);
        final var state = ((PlayerControllerAi) f.ai.getController()).inputContextState();
        long before = state.remainingWork();
        AiNumberChoiceRecorder.controllerRange(f.ai, f.draw, 0, 3, () -> 0);
        final long genericWork = before - state.remainingWork(); before = state.remainingWork();
        final var calls = new AtomicInteger();
        Assert.assertEquals(AiNumberChoiceRecorder.controllerRangeWithContext((PlayerControllerAi) f.ai.getController(), f.ai, f.draw, 0, 3, request(f),
                () -> { calls.incrementAndGet(); return 4; }), 4);
        Assert.assertEquals(before - state.remainingWork() - genericWork, 6L);
        Assert.assertEquals(calls.get(), 1);
        Assert.assertEquals(((Map<?, ?>) f.events.get(3).get("selection")).get("domainMatch"), "OUTSIDE_OBSERVED_DOMAIN");
        final var failure = new IllegalStateException("original callback");
        Assert.assertSame(Assert.expectThrows(IllegalStateException.class,
                () -> AiNumberChoiceRecorder.controllerRangeWithContext((PlayerControllerAi) f.ai.getController(), f.ai, f.draw, 0, 3, request(f), () -> { throw failure; })), failure);
        Assert.assertEquals(f.events.get(5).get("status"), "ERROR");
        Assert.assertNull(f.game.getEventObservationFailure());
    }
}
