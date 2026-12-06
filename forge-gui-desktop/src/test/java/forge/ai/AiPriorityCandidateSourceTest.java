package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.Game;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual coordinator filter/check/refinement paths; worker assessments remain explicitly unsupported. */
public class AiPriorityCandidateSourceTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservation observation, List<Map<String, Object>> parents) { }
    private Fixture fixture() throws Exception {
        final Game game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture();
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        for (Player player : game.getPlayers()) { fillLibrary(player, 20); }
        final List<Map<String, Object>> parents = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent d) { parents.add(d.data()); } }); game.setRecordAiDecisions(true);
        final var field = AiController.class.getDeclaredField("priorityObservation"); field.setAccessible(true);
        return new Fixture(game, p, other, owner, owner.getAi(), (AiPriorityObservation) field.get(owner.getAi()), parents);
    }
    private PriorityDecisionRequest request(Fixture f) {
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, f.game.getPhaseHandler(), f.p,
                f.game.getPhaseHandler().getPlayerTurn(), f.game.getPhaseHandler().getPhase());
    }
    private Object call(Fixture f, String method, Class<?>[] types, Object... args) throws Throwable {
        final var fn = AiController.class.getDeclaredMethod(method, types); fn.setAccessible(true);
        try { return fn.invoke(f.brain, args); } catch (InvocationTargetException e) { throw e.getCause(); }
    }
    private Map<?, ?> projection(Fixture f) { Assert.assertEquals(f.parents.size(), 1); return (Map<?, ?>) f.parents.get(0).get("candidates"); }
    private List<?> rows(Fixture f) { return (List<?>) projection(f).get("value"); }
    private SpellAbility ability(Fixture f, String name, Player player) {
        final var sa = addCardToZone(name, player, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(player); return sa;
    }
    private void close(Fixture f) { f.game.closeEventObservations(); f.brain.retireRecordedActions(); }

    @DataProvider public Object[][] filters() { return new Object[][] {{"POLICY"}, {"SKIPPED"}}; }
    @Test(dataProvider = "filters", groups = {"UnitTest", "fast"})
    public void actualNativeExclusionIsAnObservedPolicyPointWithoutInventedOpinionOrChecks(String kind) throws Exception {
        final var f = fixture(); f.brain.setFlatMonteCarloOverride(false);
        final var sa = ability(f, kind.equals("POLICY") ? "Orzhov Charm" : "Lightning Bolt", f.p);
        if (kind.equals("SKIPPED")) { sa.setSkip(true); }
        Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertEquals(projection(f).get("coverage"), "PREFIX"); Assert.assertEquals(projection(f).get("reason"), "UNSUPPORTED");
        final var row = rows(f).stream().map(r -> (Map<?, ?>) r).filter(r -> r.get("sourceId").equals(sa.getHostCard().getId())).findFirst().orElseThrow();
        Assert.assertEquals(row.get("point"), "PRE_FILTER"); Assert.assertNull(row.get("opinion"));
        Assert.assertEquals(row.get("checks"), Map.of("canPlay", "UNKNOWN", "canTarget", "UNKNOWN", "canPay", "UNKNOWN"));
        Assert.assertEquals(f.parents.get(0).get("nativeReturn"), "NULL_LIST"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] checks() { return new Object[][] {{"CANT_PLAY"}, {"CANT_TARGET"}, {"CANT_PAY"}, {"TARGET_THREW"}, {"PASS"}, {"MUTATED_HOST"}}; }
    @Test(dataProvider = "checks", groups = {"UnitTest", "fast"})
    public void actualCounterExtraChecksRetainShortCircuitOrderCleanupAndScopedFacts(String kind) throws Throwable {
        final var f = fixture(); final var top = ability(f, "Lightning Bolt", f.other); top.getTargets().add(f.p);
        top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.p);
        final var counter = Mockito.spy(ability(f, "Counterspell", f.p)); final long originalHost = counter.getHostCard().getId();
        Mockito.doReturn(!kind.equals("CANT_PLAY")).when(counter).canPlay();
        if (kind.equals("TARGET_THREW")) { Mockito.doThrow(new IllegalStateException("native target check")).when(counter).canTargetSpellAbility(top); }
        else { Mockito.doReturn(!kind.equals("CANT_TARGET")).when(counter).canTargetSpellAbility(top); }
        final var source = f.observation.begin(request(f), f.game.getPhaseHandler(), true); source.beginStages();
        final var cfg = new FlatMonteCarloPicker.Config(); cfg.discovery = true; cfg.extraCandidates = 1;
        final var hold = FlatMonteCarloPicker.Result.keepHeuristic(null, "controlled-hold"); final var costCalls = new AtomicInteger();
        try (var config = Mockito.mockStatic(FlatMonteCarloPicker.Config.class, Mockito.CALLS_REAL_METHODS);
             var costs = Mockito.mockStatic(ComputerUtilCost.class, Mockito.CALLS_REAL_METHODS);
             var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS);
             var picker = Mockito.mockStatic(FlatMonteCarloPicker.class, invocation -> invocation.getMethod().getName().equals("choose") ? hold : invocation.callRealMethod())) {
            config.when(() -> FlatMonteCarloPicker.Config.fromProfile(f.brain, f.p)).thenReturn(cfg);
            abilities.when(() -> ComputerUtilAbility.getOriginalAndAltCostAbilities(Mockito.anyList(), Mockito.eq(f.p))).thenReturn(List.of(counter));
            costs.when(() -> ComputerUtilCost.canPayCost(counter, f.p, false)).thenAnswer(invocation -> {
                costCalls.incrementAndGet(); Assert.assertSame(counter.getTargets().getFirstTargetedSpell(), top, "Aim before target-dependent cost");
                if (kind.equals("MUTATED_HOST")) { counter.setHostCard(addCardToZone("Shock", f.p, ZoneType.Hand)); }
                return !kind.equals("CANT_PAY");
            });
            final var chosen = call(f, "chooseReactively", new Class<?>[] {FlatMonteCarloPicker.Mode.class, List.class, SpellAbility.class,
                    CardCollection.class, SpellAbility.class, AiPriorityObservation.Invocation.class},
                    FlatMonteCarloPicker.Mode.RESPOND, new ArrayList<>(List.of(counter)), null, new CardCollection(), top, source);
            Assert.assertNull(chosen); source.returned(null, AiPriorityDecisionRecorder.Status.COMPLETED); f.observation.end(source);
        }
        final var row = rows(f).stream().map(r -> (Map<?, ?>) r).filter(r -> r.get("point").equals("COUNTER_EXTRA")).findFirst().orElseThrow();
        Assert.assertEquals(row.get("abilityId"), counter.getId()); Assert.assertEquals(row.get("sourceId"), originalHost); Assert.assertNull(row.get("opinion"));
        if (kind.equals("MUTATED_HOST")) { Assert.assertNotEquals(counter.getHostCard().getId(), originalHost); }
        Assert.assertEquals(row.get("checks"), switch (kind) {
            case "CANT_PLAY" -> Map.of("canPlay", "FAIL", "canTarget", "NOT_REACHED", "canPay", "NOT_REACHED");
            case "CANT_TARGET" -> Map.of("canPlay", "PASS", "canTarget", "FAIL", "canPay", "NOT_REACHED");
            case "TARGET_THREW" -> Map.of("canPlay", "PASS", "canTarget", "UNKNOWN", "canPay", "NOT_REACHED");
            default -> Map.of("canPlay", "PASS", "canTarget", "PASS", "canPay", kind.equals("CANT_PAY") ? "FAIL" : "PASS");
        });
        Mockito.verify(counter, Mockito.times(1)).canPlay(); Mockito.verify(counter, Mockito.times(kind.equals("CANT_PLAY") ? 0 : 1)).canTargetSpellAbility(top);
        Assert.assertEquals(costCalls.get(), kind.equals("PASS") || kind.equals("CANT_PAY") || kind.equals("MUTATED_HOST") ? 1 : 0);
        Assert.assertTrue(counter.getTargets().isEmpty(), "Native refusal/extra cleanup must remain intact");
        Assert.assertEquals(projection(f).get("coverage"), "PREFIX"); Assert.assertEquals(projection(f).get("reason"), "UNSUPPORTED");
        Assert.assertNull(f.game.getEventObservationFailure(), "Native caught target failure is not an observer failure"); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void candidateSetupExpiryIsHealthRatherThanNativeFallbackAndCannotRetry() throws Exception {
        final var f = fixture(); f.brain.setFlatMonteCarloOverride(false); ability(f, "Orzhov Charm", f.p); ability(f, "Lightning Bolt", f.p).setSkip(true);
        final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false); final RuntimeException failure;
        try { failure = Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(token); }
        try (var capture = Mockito.mockStatic(AiPriorityCandidates.class, Mockito.CALLS_REAL_METHODS)) {
            capture.when(() -> AiPriorityCandidates.begin(Mockito.any(), Mockito.eq(false))).thenThrow(failure);
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
            capture.verify(() -> AiPriorityCandidates.begin(Mockito.any(), Mockito.eq(false)), Mockito.times(1));
        }
        Assert.assertEquals(projection(f).get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection(f).get("reason"), "CAPTURE_FAILED");
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertSame(f.game.getEventObservationFailure(), failure); close(f);
    }
}
