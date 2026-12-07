package forge.ai;

import forge.ai.simulation.ComboGuard;
import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.Game;
import forge.game.GameObject;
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

/** Actual coordinator branches and helper computations, with controlled search/observation collaborators. */
public class AiPriorityCoordinatorTest extends AITest {
    private record Fixture(Game game, Player p, Player other, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservation observation, List<Map<String, Object>> parents) { }
    private Fixture fixture() throws Exception {
        final Game game = initAndCreateGame(); final Player p = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture();
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        for (Player player : game.getPlayers()) { fillLibrary(player, 20); }
        final List<Map<String, Object>> parents = new ArrayList<>();
        game.observeEventEmission(event -> { if (event instanceof AiDecisionEvent d) { parents.add(d.data()); } });
        game.setRecordAiDecisions(true);
        return new Fixture(game, p, other, owner, owner.getAi(), (AiPriorityObservation) get(owner.getAi(), "priorityObservation"), parents);
    }
    private Object get(Object object, String name) throws Exception {
        final var field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }
    private void set(Object object, String name, Object value) throws Exception {
        final var field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }
    private Object call(Fixture f, String name, Class<?>[] types, Object... args) throws Throwable {
        final var method = AiController.class.getDeclaredMethod(name, types); method.setAccessible(true);
        try { return method.invoke(f.brain, args); } catch (InvocationTargetException e) { throw e.getCause(); }
    }
    private PriorityDecisionRequest request(Fixture f) {
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, f.game.getPhaseHandler(),
                f.p, f.game.getPhaseHandler().getPlayerTurn(), f.game.getPhaseHandler().getPhase());
    }
    private SpellAbility ability(Fixture f, String name) {
        final var sa = addCardToZone(name, f.p, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(f.p); return sa;
    }
    private Map<?, ?> stages(Fixture f) { return (Map<?, ?>) f.parents.get(0).get("stages"); }
    private List<?> rows(Fixture f) { return (List<?>) stages(f).get("value"); }
    private List<?> points(Fixture f) { return rows(f).stream().map(row -> ((Map<?, ?>) row).get("point")).toList(); }
    private void close(Fixture f) { f.game.closeEventObservations(); f.brain.retireRecordedActions(); }
    private AiPriorityObservation.Invocation begin(Fixture f) {
        final var source = f.observation.begin(request(f), f.game.getPhaseHandler(), true); source.beginStages(); return source;
    }
    private void finish(Fixture f, AiPriorityObservation.Invocation source, SpellAbility sa) {
        source.returned(sa == null ? null : List.of(sa), AiPriorityDecisionRecorder.Status.COMPLETED); f.observation.end(source);
        Assert.assertEquals(f.parents.size(), 1);
    }

    @DataProvider public Object[][] branches() { return new Object[][] {{"WAIT"}, {"OWN_STACK"}, {"HEURISTIC"}, {"SEARCH_EMPTY"}}; }
    @Test(dataProvider = "branches", groups = {"UnitTest", "fast"})
    public void actualNativePassBranchesHaveHonestDistinctCausesAndOrderedStages(String branch) throws Exception {
        final var f = fixture(); f.brain.setFlatMonteCarloOverride(branch.equals("WAIT") || branch.equals("SEARCH_EMPTY"));
        if (branch.equals("WAIT")) { f.game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, f.p); }
        if (branch.equals("OWN_STACK")) {
            final var sa = ability(f, "Lightning Bolt"); sa.getTargets().add(f.other);
            sa.setHostCard(f.game.getAction().moveToStack(sa.getHostCard(), sa)); f.game.getStack().add(sa);
        }
        Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(stages(f).get("coverage"), "COMPLETE");
        Assert.assertEquals(f.parents.get(0).get("passCause"), switch (branch) {
            case "WAIT" -> "WAIT_FOR_MAIN"; case "OWN_STACK" -> "OWN_STACK_NO_RESPONSE"; default -> "NO_APPROVED_CANDIDATES";
        });
        Assert.assertEquals(points(f), switch (branch) {
            case "WAIT" -> List.of("POLICY_BRANCH"); case "OWN_STACK" -> List.of("MUST_RESPOND");
            case "HEURISTIC" -> List.of("MUST_RESPOND", "POLICY_BRANCH", "FALLBACK");
            default -> List.of("MUST_RESPOND", "SEARCH_MODE", "POLICY_BRANCH");
        });
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualFinalCopyVetoSuppliesTheNullCauseAfterTheHeuristicBranch() throws Exception {
        final var f = fixture(); f.brain.setFlatMonteCarloOverride(false);
        final var top = ability(f, "Lightning Bolt"); top.getTargets().add(f.other);
        top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top);
        final var copy = ability(f, "Fork");
        try (var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS)) {
            abilities.when(() -> ComputerUtilAbility.getFirstCopySASpell(Mockito.anyList())).thenReturn(copy);
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
            abilities.verify(() -> ComputerUtilAbility.getFirstCopySASpell(Mockito.anyList()), Mockito.times(2));
        }
        Assert.assertEquals(f.parents.size(), 1); Assert.assertEquals(f.parents.get(0).get("passCause"), "OWN_STACK_VETO");
        Assert.assertEquals(points(f), List.of("MUST_RESPOND", "POLICY_BRANCH", "FALLBACK", "OWN_STACK_VETO"));
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void discoveredTargetRefusalRecordsTheActualFailedAttemptAndNullFallback() throws Throwable {
        final var f = fixture(); final var sa = ability(f, "Lightning Bolt");
        final var target = addCardToZone("Forest", f.other, ZoneType.Battlefield);
        final var ctor = FlatMonteCarloPicker.Result.class.getDeclaredConstructor(SpellAbility.class, boolean.class, boolean.class,
                int.class, int.class, long.class, String.class, int.class, GameObject.class); ctor.setAccessible(true);
        final var result = ctor.newInstance(sa, false, true, 1, 1, 0L, "controlled-target", 0, target);
        final var source = begin(f);
        try (var guard = Mockito.mockStatic(ComboGuard.class); var picker = Mockito.mockStatic(FlatMonteCarloPicker.class, invocation -> {
            return invocation.getMethod().getName().equals("choose") ? result : invocation.callRealMethod();
        })) {
            final var chosen = (SpellAbility) call(f, "refineWithFlatMonteCarlo", new Class<?>[] {List.class, List.class,
                    FlatMonteCarloPicker.Config.class, FlatMonteCarloPicker.Mode.class, AiPriorityObservation.Invocation.class},
                    List.of(), new ArrayList<>(List.of(sa)), new FlatMonteCarloPicker.Config(), FlatMonteCarloPicker.Mode.END_STEP, source);
            Assert.assertNull(chosen); finish(f, source, chosen);
        }
        Assert.assertEquals(points(f), List.of("SEARCH_RESULT", "TARGET_APPLICATION", "FALLBACK"));
        Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) rows(f).get(1)).get("body")).get("outcome"), "REFUSED");
        Assert.assertEquals(f.parents.get(0).get("passCause"), "FALLBACK_NO_PLAY"); Assert.assertTrue(sa.getTargets().isEmpty()); close(f);
    }

    @DataProvider public Object[][] observationFailures() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "observationFailures", groups = {"UnitTest", "fast"})
    public void stageSetupFailureIsVisibleOnceWithoutRetryOrChangingNativeWait(boolean expiry) throws Exception {
        final var f = fixture(); f.brain.setFlatMonteCarloOverride(true); f.game.getPhaseHandler().devModeSet(PhaseType.UPKEEP, f.p);
        final RuntimeException failure;
        if (expiry) {
            final var token = AITimeoutTracker.arm(System.nanoTime() - 1, false);
            try { failure = Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); }
            finally { AITimeoutTracker.disarm(token); }
        } else { failure = new IllegalStateException("optional stage setup"); }
        try (var storage = Mockito.mockStatic(AiPriorityStages.class, Mockito.CALLS_REAL_METHODS)) {
            storage.when(() -> AiPriorityStages.begin(Mockito.any(), Mockito.eq(true))).thenThrow(failure);
            Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
            storage.verify(() -> AiPriorityStages.begin(Mockito.any(), Mockito.eq(true)), Mockito.times(1));
        }
        Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(f.parents.size(), 1);
        Assert.assertEquals(f.parents.get(0).get("status"), "COMPLETED"); Assert.assertEquals(f.parents.get(0).get("passCause"), "WAIT_FOR_MAIN");
        Assert.assertEquals(stages(f).get("coverage"), "UNAVAILABLE"); Assert.assertEquals(stages(f).get("reason"), "CAPTURE_FAILED");
        Assert.assertEquals(f.observation.accounting().snapshot().counts().get("observationFailures"), 1L); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void failureAfterAStagePrefixStopsFurtherRowsButRetainsKnownNativeCause() throws Exception {
        final var f = fixture(); final var source = begin(f); source.mustRespond(false);
        final var recorder = (AiPriorityDecisionRecorder) get(source, "recorder");
        final var facts = Mockito.spy((AiPriorityStages) get(recorder, "stages")); set(recorder, "stages", facts);
        final var failure = new IllegalStateException("stage row"); Mockito.doThrow(failure).when(facts).branch(AiPriorityStages.Branch.WAIT);
        source.branch(AiPriorityStages.Branch.WAIT); source.mustRespond(true); source.cause(AiPriorityStages.Cause.WAIT_FOR_MAIN); finish(f, source, null);
        Assert.assertEquals(points(f), List.of("MUST_RESPOND")); Assert.assertEquals(stages(f).get("reason"), "CAPTURE_FAILED");
        Assert.assertSame(f.game.getEventObservationFailure(), failure); Assert.assertEquals(f.parents.get(0).get("passCause"), "WAIT_FOR_MAIN"); close(f);
    }

    @DataProvider public Object[][] refinements() { return new Object[][] {{"HOLD"}, {"RESTORE"}, {"GUARD"}, {"NO_BUDGET"}}; }
    @Test(dataProvider = "refinements", groups = {"UnitTest", "fast"})
    public void actualRefinementRecordsCurrentSearchResultOrReachedFallback(String kind) throws Throwable {
        final var f = fixture(); addCardToZone("Mountain", f.p, ZoneType.Battlefield); final var sa = ability(f, "Lightning Bolt"); sa.getTargets().add(f.other);
        final var source = begin(f); final var cfg = kind.equals("NO_BUDGET") ? null : new FlatMonteCarloPicker.Config();
        final var current = FlatMonteCarloPicker.Result.keepHeuristic(kind.equals("HOLD") ? null : sa, "current-result");
        set(f.brain, "lastFlatMcResult", FlatMonteCarloPicker.Result.keepHeuristic(null, "stale-result"));
        final AtomicInteger searches = new AtomicInteger();
        try (var guard = Mockito.mockStatic(ComboGuard.class); var picker = Mockito.mockStatic(FlatMonteCarloPicker.class, invocation -> {
            if (invocation.getMethod().getName().equals("choose")) { searches.incrementAndGet(); return current; }
            return invocation.callRealMethod();
        })) {
            if (kind.equals("GUARD")) { guard.when(() -> ComboGuard.problem(Mockito.eq(f.p), Mockito.eq(sa), Mockito.any(), Mockito.any())).thenReturn("controlled guard"); }
            final var chosen = (SpellAbility) call(f, "refineWithFlatMonteCarlo", new Class<?>[] {List.class, List.class, FlatMonteCarloPicker.Config.class, FlatMonteCarloPicker.Mode.class, AiPriorityObservation.Invocation.class},
                    List.of(sa), new ArrayList<SpellAbility>(), cfg, FlatMonteCarloPicker.Mode.END_STEP, source);
            Assert.assertSame(chosen, kind.equals("HOLD") || kind.equals("GUARD") ? null : sa); finish(f, source, chosen);
        }
        if (kind.equals("HOLD") || kind.equals("RESTORE")) {
            Assert.assertEquals(searches.get(), 1); Assert.assertSame(f.brain.getLastFlatMonteCarloResult(), current);
            Assert.assertEquals(((Map<?, ?>) ((Map<?, ?>) rows(f).get(0)).get("body")).get("reason"), "current-result");
            Assert.assertEquals(points(f), kind.equals("HOLD") ? List.of("SEARCH_RESULT") : List.of("SEARCH_RESULT", "FINAL_RECHECK", "TARGET_APPLICATION"));
            final var candidates = (Map<?, ?>) f.parents.get(0).get("candidates");
            Assert.assertEquals(candidates.get("coverage"), "PREFIX"); Assert.assertEquals(candidates.get("reason"), "UNSUPPORTED");
            final var candidateRows = (List<?>) candidates.get("value");
            Assert.assertEquals(candidateRows.stream().map(r -> ((Map<?, ?>) r).get("point")).toList(),
                    kind.equals("HOLD") ? List.of("SEARCH_OFFERED") : List.of("SEARCH_OFFERED", "FINAL_RECHECK"));
            if (kind.equals("RESTORE")) {
                final var recheck = (Map<?, ?>) candidateRows.get(1);
                Assert.assertTrue(java.util.Arrays.stream(AiPlayDecision.values()).anyMatch(v -> v.name().equals(recheck.get("opinion"))));
                Assert.assertEquals(recheck.get("checks"), Map.of("canPlay", "UNKNOWN", "canTarget", "UNKNOWN", "canPay", "UNKNOWN"));
            }
            Assert.assertEquals(f.parents.get(0).get("passCause"), kind.equals("HOLD") ? "SEARCH_HOLD" : null);
        } else {
            Assert.assertEquals(searches.get(), 0); Assert.assertEquals(points(f), List.of("FALLBACK"));
            Assert.assertEquals(f.parents.get(0).get("passCause"), kind.equals("GUARD") ? "FALLBACK_NO_PLAY" : null);
        }
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void legacyHelperWrapperDoesNotAppendToAnAmbientOuterParent() throws Throwable {
        final var f = fixture(); final var source = begin(f); final var sa = ability(f, "Lightning Bolt");
        final Class<?>[] legacy = {SpellAbility.class, GameObject.class, AiDecisionRecorder.SearchTargetOperation.class};
        final Class<?>[] owned = {SpellAbility.class, GameObject.class, AiDecisionRecorder.SearchTargetOperation.class, AiPriorityObservation.Invocation.class};
        Assert.assertEquals(call(f, "applySearchTarget", legacy, sa, f.other, AiDecisionRecorder.SearchTargetOperation.DISCOVERED_TARGET), true);
        Assert.assertEquals(call(f, "applySearchTarget", owned, sa, f.other, AiDecisionRecorder.SearchTargetOperation.DISCOVERED_TARGET, source), true);
        finish(f, source, sa); Assert.assertEquals(points(f), List.of("TARGET_APPLICATION"));
        Assert.assertEquals(sa.getTargets().getTargetPlayers(), List.of(f.other)); close(f);
    }
}
