package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Actual counter loop, host cleanup and check helpers; controlled policy/cost collaborators, no mocked recorder output. */
public class AiPriorityHeuristicTest extends AITest {
    private record Fixture(Game game, Player player, PlayerControllerAi owner, AiController brain,
                           AiPriorityObservation observation, List<Map<String, Object>> parents) { }
    private Fixture fixture() throws Exception {
        final var game = initAndCreateGame(); final var p = game.getPlayers().get(1); final var other = game.getPlayers().get(0);
        final var owner = (PlayerControllerAi) p.getController(); owner.configurePriorityCapture(); owner.getAi().setFlatMonteCarloOverride(false);
        for (final var player : game.getPlayers()) { fillLibrary(player, 20); }
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(p);
        final var top = addCardToZone("Lightning Bolt", other, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(other); top.getTargets().add(p);
        top.setHostCard(game.getAction().moveToStack(top.getHostCard(), top)); game.getStack().add(top); game.getPhaseHandler().setPriority(p);
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } }); game.setRecordAiDecisions(true);
        return new Fixture(game, p, owner, Mockito.spy(owner.getAi()), (AiPriorityObservation) get(owner.getAi(), "priorityObservation"), parents);
    }
    private Object get(Object object, String name) throws Exception { final var f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
    private SpellAbility spell(Fixture f, String name) { final var sa = addCardToZone(name, f.player, ZoneType.Hand).getFirstSpellAbility(); sa.setActivatingPlayer(f.player); return sa; }
    private AiPriorityObservation.Invocation begin(Fixture f) {
        final var ph = f.game.getPhaseHandler(); return f.observation.begin(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY,
                f.game, ph, f.player, ph.getPlayerTurn(), ph.getPhase()), ph, true);
    }
    private SpellAbility choose(Fixture f, List<SpellAbility> abilities, AiPriorityObservation.Invocation source, boolean explicit) throws Throwable {
        final var method = explicit ? AiController.class.getDeclaredMethod("chooseCounterSpell", List.class, AiPriorityObservation.Invocation.class)
                : AiController.class.getDeclaredMethod("chooseCounterSpell", List.class); method.setAccessible(true);
        try { return (SpellAbility) method.invoke(f.brain, explicit ? new Object[] {abilities, source} : new Object[] {abilities}); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
    }
    private void publish(Fixture f, AiPriorityObservation.Invocation source, SpellAbility selected) { source.returned(selected == null ? null : List.of(selected), AiPriorityDecisionRecorder.Status.COMPLETED); f.observation.end(source); }
    private Map<?, ?> projection(Fixture f) { Assert.assertEquals(f.parents.size(), 1); return (Map<?, ?>) f.parents.get(0).get("candidates"); }
    private List<?> rows(Fixture f) { return (List<?>) projection(f).get("value"); }
    private void close(Fixture f) { f.game.closeEventObservations(); f.owner.getAi().retireRecordedActions(); }

    @DataProvider public Object[][] checks() { return new Object[][] {{"SPELL"}, {"CANT_PAY"}, {"POLICY_REFUSAL"}, {"PAY_THREW"}, {"MUTATED_HOST"}, {"CLEANUP_THREW"}, {"NON_SPELL"}, {"CANT_PLAY"}, {"PLAY_THREW"}}; }
    @Test(dataProvider = "checks", groups = {"UnitTest", "fast"})
    public void directNativeAssessmentCopiesOnlyReachedFactsAndPreservesIdentityCleanupAndErrors(String kind) throws Throwable {
        final var f = fixture(); final boolean nonSpell = kind.equals("NON_SPELL") || kind.equals("CANT_PLAY") || kind.equals("PLAY_THREW");
        final SpellAbility sa;
        if (nonSpell) { sa = Mockito.spy(addCardToZone("Archivist", f.player, ZoneType.Battlefield).getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow()); }
        else { sa = Mockito.spy(spell(f, "Counterspell")); }
        sa.setActivatingPlayer(f.player); final var host = sa.getHostCard(); final var source = begin(f);
        final var primary = new IllegalStateException("native check"); final var policyCalls = new AtomicInteger(); final var costCalls = new AtomicInteger(); final var rankCalls = new AtomicInteger();
        if (nonSpell) {
            if (kind.equals("PLAY_THREW")) { Mockito.doThrow(primary).when(sa).canPlay(); }
            else { Mockito.doReturn(!kind.equals("CANT_PLAY")).when(sa).canPlay(); }
        }
        if (kind.equals("CLEANUP_THREW")) { Mockito.doThrow(primary).when(sa).setHostCard(host); }
        Mockito.doAnswer(call -> { policyCalls.incrementAndGet(); if (kind.equals("MUTATED_HOST") || kind.equals("CLEANUP_THREW")) { sa.setHostCard(addCardToZone("Shock", f.player, ZoneType.Hand)); }
            return kind.equals("POLICY_REFUSAL") ? AiPlayDecision.CantPlayAi : AiPlayDecision.WillPlay; }).when(f.brain).canPlaySa(sa);
        SpellAbility selected = null;
        try (var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS);
             var costs = Mockito.mockStatic(ComputerUtilCost.class, Mockito.CALLS_REAL_METHODS);
             var util = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            abilities.when(() -> ComputerUtilAbility.getOriginalAndAltCostAbilities(Mockito.anyList(), Mockito.eq(f.player))).thenReturn(List.of(sa));
            costs.when(() -> ComputerUtilCost.canPayCost(sa, f.player, false)).thenAnswer(call -> { costCalls.incrementAndGet(); if (kind.equals("PAY_THREW")) { throw primary; } return !kind.equals("CANT_PAY"); });
            util.when(() -> ComputerUtil.counterSpellRestriction(f.player, sa)).thenAnswer(call -> { rankCalls.incrementAndGet(); return 4; });
            if (kind.endsWith("THREW")) { Assert.assertSame(Assert.expectThrows(RuntimeException.class, () -> choose(f, List.of(sa), source, true)), primary); source.threw(primary); f.observation.end(source); }
            else { selected = choose(f, List.of(sa), source, true); publish(f, source, selected); }
            abilities.verify(() -> ComputerUtilAbility.getOriginalAndAltCostAbilities(Mockito.anyList(), Mockito.eq(f.player)), Mockito.times(1));
        }
        final boolean playable = !kind.equals("CANT_PLAY") && !kind.equals("PLAY_THREW");
        final boolean reachedPay = playable && !kind.equals("POLICY_REFUSAL");
        Assert.assertEquals(policyCalls.get(), playable ? 1 : 0); Assert.assertEquals(costCalls.get(), reachedPay ? 1 : 0);
        final boolean willPlay = kind.equals("SPELL") || kind.equals("NON_SPELL") || kind.equals("MUTATED_HOST");
        Assert.assertEquals(rankCalls.get(), willPlay ? 1 : 0); if (willPlay) { Assert.assertSame(selected, sa); } else { Assert.assertNull(selected); }
        if (nonSpell) { Mockito.verify(sa, Mockito.times(1)).canPlay(); }
        if (kind.equals("CLEANUP_THREW")) {
            Assert.assertNotSame(sa.getHostCard(), host); Assert.assertSame(host.getCastSA(), sa, "Preserve native failed-cleanup state rather than repairing it from observation");
        } else { Assert.assertSame(sa.getHostCard(), host); if (!nonSpell) { Assert.assertNull(host.getCastSA()); } }
        Assert.assertEquals(rows(f).size(), 1); final var row = (Map<?, ?>) rows(f).get(0);
        Assert.assertEquals(row.get("abilityId"), sa.getId()); Assert.assertEquals(row.get("sourceId"), host.getId()); Assert.assertEquals(row.get("point"), "HEURISTIC");
        Assert.assertEquals(row.get("opinion"), kind.endsWith("THREW") ? null : willPlay ? "WillPlay" : kind.equals("CANT_PAY") ? "CantAfford" : kind.equals("CANT_PLAY") ? "CantPlaySa" : "CantPlayAi");
        Assert.assertEquals(row.get("checks"), Map.of("canPlay", nonSpell ? kind.equals("PLAY_THREW") ? "UNKNOWN" : kind.equals("CANT_PLAY") ? "FAIL" : "PASS" : "UNKNOWN",
                "canTarget", "UNKNOWN", "canPay", !reachedPay ? "NOT_REACHED" : kind.equals("PAY_THREW") ? "UNKNOWN" : kind.equals("CANT_PAY") ? "FAIL" : "PASS"));
        Assert.assertEquals(projection(f).get("coverage"), "PREFIX"); Assert.assertEquals(projection(f).get("reason"), "UNSUPPORTED");
        Assert.assertEquals(((Map<?, ?>) f.parents.get(0).get("workerProcedures")).get("coverage"), "UNAVAILABLE", "Direct counter loop creates no worker scope");
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualExpansionKeepsRepeatedAndAlternativeCostInstancesInNativeOrder() throws Throwable {
        final var f = fixture(); final var force = spell(f, "Force of Will"); spell(f, "Counterspell"); final var source = begin(f);
        final List<SpellAbility> evaluated = new ArrayList<>(); Mockito.doAnswer(call -> { evaluated.add(call.getArgument(0)); return AiPlayDecision.WillPlay; }).when(f.brain).canPlaySa(Mockito.any());
        try (var costs = Mockito.mockStatic(ComputerUtilCost.class, Mockito.CALLS_REAL_METHODS)) {
            costs.when(() -> ComputerUtilCost.canPayCost(Mockito.any(), Mockito.eq(f.player), Mockito.eq(false))).thenReturn(false);
            Assert.assertNull(choose(f, List.of(force, force), source, true)); publish(f, source, null);
        }
        Assert.assertTrue(evaluated.size() >= 4, "Actual Force of Will alternatives for both original occurrences");
        Assert.assertEquals(evaluated.stream().filter(sa -> sa == force).count(), 2L); Assert.assertTrue(evaluated.stream().anyMatch(sa -> sa != force));
        Assert.assertEquals(rows(f).size(), evaluated.size());
        for (int i = 0; i < evaluated.size(); i++) { final var row = (Map<?, ?>) rows(f).get(i); Assert.assertEquals(row.get("ordinal"), i + 1); Assert.assertEquals(row.get("abilityId"), evaluated.get(i).getId()); Assert.assertEquals(row.get("sourceId"), force.getHostCard().getId()); Assert.assertEquals(row.get("opinion"), "CantAfford"); }
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualHeldStifleHasNoInventedOpinionOrChecksAndDoesNotEnterTheHelper() throws Throwable {
        final var f = fixture(); final var stifle = spell(f, "Stifle"); spell(f, "Phyrexian Dreadnought"); final var source = begin(f);
        Assert.assertNull(choose(f, List.of(stifle), source, true)); publish(f, source, null); Mockito.verify(f.brain, Mockito.never()).canPlaySa(Mockito.any());
        Assert.assertEquals(rows(f).size(), 1); final var row = (Map<?, ?>) rows(f).get(0); Assert.assertNull(row.get("opinion"));
        Assert.assertEquals(row.get("checks"), Map.of("canPlay", "NOT_REACHED", "canTarget", "NOT_REACHED", "canPay", "NOT_REACHED")); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void unownedWrapperDoesNotBorrowAnActiveReactiveParent() throws Throwable {
        final var f = fixture(); final var counter = spell(f, "Counterspell"); final var source = begin(f); Mockito.doReturn(AiPlayDecision.CantPlayAi).when(f.brain).canPlaySa(counter);
        Assert.assertNull(choose(f, List.of(counter), source, false)); publish(f, source, null);
        Assert.assertEquals(projection(f).get("coverage"), "UNAVAILABLE"); Assert.assertEquals(projection(f).get("reason"), "UNSUPPORTED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] refusals() { return new Object[][] {{"BUDGET"}, {"GETTER_FAILURE"}}; }
    @Test(dataProvider = "refusals", groups = {"UnitTest", "fast"})
    public void optionalIdentityRefusalCannotChangeNativeChoiceOrReplayItsAssessment(String kind) throws Throwable {
        final var f = fixture(); final var counter = Mockito.spy(spell(f, "Counterspell")); final var source = begin(f); final var failure = new IllegalStateException("optional ID");
        if (kind.equals("BUDGET")) { ((AtomicLong) get(f.owner.inputContextState(), "remaining")).set(20); }
        else { Mockito.doThrow(failure).when(counter).getId(); }
        Mockito.doReturn(AiPlayDecision.WillPlay).when(f.brain).canPlaySa(counter);
        try (var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS);
             var costs = Mockito.mockStatic(ComputerUtilCost.class, Mockito.CALLS_REAL_METHODS);
             var util = Mockito.mockStatic(ComputerUtil.class, Mockito.CALLS_REAL_METHODS)) {
            abilities.when(() -> ComputerUtilAbility.getOriginalAndAltCostAbilities(Mockito.anyList(), Mockito.eq(f.player))).thenReturn(List.of(counter));
            costs.when(() -> ComputerUtilCost.canPayCost(counter, f.player, false)).thenReturn(true); util.when(() -> ComputerUtil.counterSpellRestriction(f.player, counter)).thenReturn(1);
            Assert.assertSame(choose(f, List.of(counter), source, true), counter); Mockito.verify(f.brain, Mockito.times(1)).canPlaySa(counter);
            if (kind.equals("BUDGET")) { Mockito.verify(counter, Mockito.never()).getId(); Assert.assertEquals(f.owner.inputContextState().remainingWork(), 18L); }
            else { Mockito.verify(counter, Mockito.times(1)).getId(); Assert.assertSame(f.game.getEventObservationFailure(), failure); }
        } finally { f.observation.end(source); close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void secondaryObservationErrorCannotReplaceANativeAffordabilityError() throws Throwable {
        final var f = fixture(); final var counter = spell(f, "Counterspell"); final var source = begin(f); final var primary = new AssertionError("native cost"); final var secondary = new AssertionError("observation commit");
        Mockito.doReturn(AiPlayDecision.WillPlay).when(f.brain).canPlaySa(counter); final var recorder = (AiPriorityDecisionRecorder) get(source, "recorder"); final var facts = Mockito.spy(recorder.beginCandidates());
        final var field = AiPriorityDecisionRecorder.class.getDeclaredField("candidates"); field.setAccessible(true); field.set(recorder, facts);
        Mockito.doThrow(secondary).when(facts).finish(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        try (var costs = Mockito.mockStatic(ComputerUtilCost.class, Mockito.CALLS_REAL_METHODS)) {
            costs.when(() -> ComputerUtilCost.canPayCost(counter, f.player, false)).thenThrow(primary);
            Assert.assertSame(Assert.expectThrows(Error.class, () -> choose(f, List.of(counter), source, true)), primary); Assert.assertEquals(primary.getSuppressed(), new Throwable[] {secondary});
            source.threw(primary); f.observation.end(source); Assert.assertEquals(f.parents.get(0).get("status"), "ERROR"); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { close(f); }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualPublicReactiveCallerSuppliesTheDirectCounterContext() throws Exception {
        final var f = fixture(); final var counter = spell(f, "Counterspell"); addCardToZone("Island", f.player, ZoneType.Battlefield); addCardToZone("Island", f.player, ZoneType.Battlefield);
        final var ph = f.game.getPhaseHandler(); f.owner.chooseSpellAbilityToPlayWithContext(new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, ph, f.player, ph.getPlayerTurn(), ph.getPhase()));
        Assert.assertTrue(rows(f).stream().map(r -> (Map<?, ?>) r).anyMatch(r -> r.get("point").equals("HEURISTIC") && r.get("abilityId").equals(counter.getId()) && r.get("opinion") != null));
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }
}
