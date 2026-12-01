package forge.ai;

import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.ability.AbilityFactory;
import forge.game.phase.PhaseType;
import forge.game.player.NumberChoiceContext;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class AiChooserHandLimitInputTest extends AITest {
    private record Fixture(Game game, Player ai, PlayerControllerAi controller, SpellAbility draw,
                           List<Map<String, Object>> events) { }

    private Fixture fixture(boolean sampled) {
        // Use the real constructor so zone owners refer to the registered instance.
        // Only getter observation/fault injection is mocked; game/controller/capture/selector code is real.
        final var lobby = new LobbyPlayerAi("chooser", null) {
            @Override public Player createIngamePlayer(Game game, long id) {
                final Player p = Mockito.mock(Player.class, Mockito.withSettings()
                        .useConstructor(getName(), game, id).defaultAnswer(Mockito.CALLS_REAL_METHODS));
                p.setFirstController(new PlayerControllerAi(game, p, this));
                return p;
            }
        };
        final var players = List.of(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("opponent", null)),
                new RegisteredPlayer(new Deck()).setPlayer(lobby));
        final var rules = new GameRules(GameType.Constructed);
        final var game = new Game(players, rules, new Match(rules, players, "hand-limit test"));
        final var ai = game.getPlayers().get(1);
        game.setAge(GameStage.Play); game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getPhaseHandler().onStackResolved();
        final var controller = (PlayerControllerAi) ai.getController();
        if (sampled) {
            long seed = 0;
            while (!"SAMPLED_OUT".equals(new AiInputAdmission(AiInputCaptureConfig.hashFour(seed), ai.getId()).next().get("status"))) { seed++; }
            controller.configureInputCapture(AiInputCaptureConfig.hashFour(seed));
        }
        final var host = addCardToZone("Indentured Djinn", ai, ZoneType.Battlefield);
        final var draw = AbilityFactory.getAbility("AB$ Draw | Cost$ 0 | Defined$ You | NumCards$ 3 | Upto$ True | AILogic$ OptionalDraw", host);
        draw.setActivatingPlayer(ai);
        for (int i = 0; i < 20; i++) { addCardToZone("Island", ai, ZoneType.Library); }
        final var events = new ArrayList<Map<String, Object>>();
        game.setRecordAiDecisions(true); game.getStack().setResolving(true);
        game.observeEventEmission(e -> { if (e instanceof AiChoiceEvent c) { events.add(c.data()); } });
        Mockito.clearInvocations(ai);
        return new Fixture(game, ai, controller, draw, events);
    }
    private NumberChoiceContext request(Fixture f) {
        return new NumberChoiceContext(NumberChoiceContext.Origin.DRAW_UPTO, f.draw, f.ai, 0, 3);
    }
    private int choose(Fixture f, Supplier<Integer> callback) {
        return AiNumberChoiceRecorder.controllerRangeWithContext(f.controller, f.ai, f.draw, 0, 3, request(f), callback);
    }
    private Map<?, ?> lastContext(Fixture f) {
        return (Map<?, ?>) f.events.stream().filter(e -> "STARTED".equals(e.get("status"))).reduce((a, b) -> b).orElseThrow().get("inputContext");
    }
    private Map<?, ?> limit(Map<?, ?> context) { return (Map<?, ?>) ((Map<?, ?>) context.get("policy")).get("chooserHandLimit"); }
    private AtomicLong remaining(Fixture f) throws Exception {
        final var field = AiInputContext.State.class.getDeclaredField("remaining"); field.setAccessible(true);
        return (AtomicLong) field.get(f.controller.inputContextState());
    }
    private Map<String, Object> capture(Fixture f, java.util.function.BooleanSupplier open) {
        final var received = AiReceivedParameters.drawCount(f.controller, f.ai, f.draw, 0, 3, request(f));
        return AiInputContext.capture(f.ai, f.draw, "BEFORE_SELECTOR", "RULES_STATE", open,
                () -> AiPromptInput.range(0, 3), null, new AiReceivedParameters.Carrier(new AtomicReference<>(received)), "RESOLUTION");
    }

    @DataProvider public Object[][] limits() {
        return new Object[][] {{false, 7}, {false, -2}, {false, Integer.MIN_VALUE}, {false, Integer.MAX_VALUE}, {true, 7}, {true, 19}};
    }
    @Test(dataProvider = "limits", groups = {"UnitTest", "fast"})
    public void nativeRecorderFreezesExactTaggedValueAndChargesOnlyActiveGetters(boolean unlimited, int maximum) {
        final var f = fixture(false); f.ai.setUnlimitedHandSize(unlimited); f.ai.setMaxHandSize(maximum);
        final var state = f.controller.inputContextState(); long before = state.remainingWork();
        AiNumberChoiceRecorder.controllerRange(f.ai, f.draw, 0, 3, () -> 3);
        final long genericCost = before - state.remainingWork(); before = state.remainingWork();
        Mockito.clearInvocations(f.ai);
        final var calls = new AtomicInteger();
        Assert.assertEquals(choose(f, () -> { calls.incrementAndGet(); return 3; }), 3);
        Assert.assertEquals(calls.get(), 1);
        Assert.assertEquals(before - state.remainingWork() - genericCost, unlimited ? 5L : 6L);
        Mockito.verify(f.ai, Mockito.times(1)).isUnlimitedHandSize();
        Mockito.verify(f.ai, Mockito.times(unlimited ? 0 : 1)).getMaxHandSize();
        final var context = lastContext(f); final var value = limit(context);
        Assert.assertEquals(context.get("schemaVersion"), 31);
        Assert.assertEquals(((Map<?, ?>) context.get("coverage")).get("chooserHandLimit"), "CURRENT_CHOOSER_HAND_LIMIT_V1");
        Assert.assertEquals(value.get("kind"), unlimited ? "UNLIMITED" : "LIMITED");
        Assert.assertEquals(value.get("maximum"), unlimited ? null : maximum);
        f.ai.setMaxHandSize(999); f.ai.setUnlimitedHandSize(!unlimited);
        Assert.assertEquals(value.get("maximum"), unlimited ? null : maximum);
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualDrawEffectPublishesTheChoosersLimitBeforeDrawing() {
        final var f = fixture(false); f.ai.setMaxHandSize(7); f.game.getStack().setResolving(false);
        f.game.getStack().addAndUnfreeze(f.draw); f.game.getStack().resolveStack();
        Assert.assertEquals(limit(lastContext(f)), Map.of("kind", "LIMITED", "maximum", 7));
        final var players = (List<?>) ((Map<?, ?>) lastContext(f).get("policy")).get("players");
        Assert.assertEquals(((Map<?, ?>) players.get(1)).get("handCount"), 0);
        Assert.assertEquals(f.ai.getCardsIn(ZoneType.Hand).size(), 3);
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @DataProvider public Object[][] bypasses() {
        return new Object[][] {{"OFF"}, {"COPY"}, {"HIDDEN"}, {"GENERIC"}, {"NONRESOLUTION"}, {"PLANNING"}, {"UNREGISTERED"}, {"BUDGET"}, {"SAMPLED"}};
    }
    @Test(dataProvider = "bypasses", groups = {"UnitTest", "fast"})
    public void unsupportedOrUnadmittedRequestsNeverReadTheHandLimit(String mode) throws Exception {
        final var f = fixture(mode.equals("SAMPLED"));
        if (mode.equals("OFF")) { f.game.setRecordAiDecisions(false); }
        if (mode.equals("COPY")) { f.game.markAsSimulationCopy(); }
        if (mode.equals("HIDDEN")) { f.draw.getHostCard().turnFaceDown(); }
        if (mode.equals("NONRESOLUTION")) { f.game.getStack().setResolving(false); }
        if (mode.equals("BUDGET")) { remaining(f).set(0); }
        final var calls = new AtomicInteger(); final Supplier<Integer> callback = () -> { calls.incrementAndGet(); return 4; };
        final int result;
        if (mode.equals("GENERIC")) { result = AiNumberChoiceRecorder.controllerRange(f.ai, f.draw, 0, 3, callback); }
        else if (mode.equals("PLANNING")) { result = AiChoiceRecorder.planning(f.ai, () -> choose(f, callback)); }
        else if (mode.equals("UNREGISTERED")) {
            final var unregistered = new PlayerControllerAi(f.game, f.ai, f.ai.getLobbyPlayer());
            result = AiNumberChoiceRecorder.controllerRangeWithContext(unregistered, f.ai, f.draw, 0, 3, request(f), callback);
        } else { result = choose(f, callback); }
        Assert.assertEquals(result, 4); Assert.assertEquals(calls.get(), 1);
        Mockito.verify(f.ai, Mockito.never()).isUnlimitedHandSize(); Mockito.verify(f.ai, Mockito.never()).getMaxHandSize();
        Assert.assertFalse(f.events.toString().contains("CURRENT_CHOOSER_HAND_LIMIT_V1"));
        Assert.assertNull(f.game.getEventObservationFailure());
    }

    @DataProvider public Object[][] failedGetters() { return new Object[][] {{true}, {false}}; }
    @Test(dataProvider = "failedGetters", groups = {"UnitTest", "fast"})
    public void getterFailureIsVisibleAndCannotReplaceTheOriginalCallbackException(boolean flag) {
        final var f = fixture(false); final var observation = new IllegalStateException("private hand-limit getter diagnostic");
        if (flag) { Mockito.doThrow(observation).when(f.ai).isUnlimitedHandSize(); }
        else { Mockito.doThrow(observation).when(f.ai).getMaxHandSize(); }
        final var original = new IllegalArgumentException("original selector"); final var calls = new AtomicInteger();
        Assert.assertSame(Assert.expectThrows(IllegalArgumentException.class, () -> choose(f, () -> { calls.incrementAndGet(); throw original; })), original);
        Assert.assertEquals(calls.get(), 1); Assert.assertSame(f.game.getEventObservationFailure(), observation);
        final var context = lastContext(f); Assert.assertNull(context.get("policy"));
        Assert.assertEquals(context.get("omissions"), List.of(Map.of("component", "CONTEXT", "reason", "CAPTURE_FAILED")));
        Assert.assertFalse(context.toString().contains(observation.getMessage()));
        Assert.assertEquals(f.events.get(f.events.size() - 1).get("status"), "ERROR");
    }

    @Test(groups = {"UnitTest", "fast"})
    public void budgetAndClosureBetweenFlagAndFiniteValueCannotPublishPartialTags() throws Exception {
        final var f = fixture(false); final var work = remaining(f); long before = work.get(); capture(f, () -> true);
        final long cost = before - work.get(); work.set(cost - 1); Mockito.clearInvocations(f.ai);
        final var calls = new AtomicInteger(); Assert.assertEquals(choose(f, () -> { calls.incrementAndGet(); return 2; }), 2);
        Assert.assertEquals(calls.get(), 1); Mockito.verify(f.ai).isUnlimitedHandSize(); Mockito.verify(f.ai, Mockito.never()).getMaxHandSize();
        Assert.assertNull(lastContext(f).get("policy")); Assert.assertTrue(lastContext(f).toString().contains("BUDGET_EXHAUSTED"));
        work.set(10_000); final var open = new AtomicBoolean(true);
        Mockito.doAnswer(invocation -> { open.set(false); return false; }).when(f.ai).isUnlimitedHandSize();
        final var context = capture(f, open::get); Assert.assertNull(context.get("policy"));
        Assert.assertTrue(context.toString().contains("INTERRUPTED")); Mockito.verify(f.ai, Mockito.never()).getMaxHandSize();
        Mockito.clearInvocations(f.ai); capture(f, () -> false);
        Mockito.verify(f.ai, Mockito.never()).isUnlimitedHandSize(); Mockito.verify(f.ai, Mockito.never()).getMaxHandSize();
    }
}
