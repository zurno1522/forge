package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Actual configured native caller/FutureTask; controlled policy/search faults, real recorder output. */
public class AiPriorityCausalNativeTest extends AITest {
    private record Fixture(Game game, Player player, Player other, PlayerControllerAi owner, AiController brain,
                           Card card, SpellAbility ability, List<Map<String, Object>> parents) { }
    private Fixture fixture(String name, boolean activated) throws Exception {
        final var game = initAndCreateGame(); final var player = game.getPlayers().get(1); final var other = game.getPlayers().get(0); final var owner = (PlayerControllerAi) player.getController();
        final var brain = Mockito.spy(owner.getAi()); Assert.assertEquals(brain.getClass(), AiController.class);
        final var field = PlayerControllerAi.class.getDeclaredField("brains"); field.setAccessible(true); field.set(owner, brain); owner.configurePriorityCapture(); brain.setFlatMonteCarloOverride(false);
        for (var p : game.getPlayers()) { fillLibrary(p, 20); }
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, other); game.getPhaseHandler().setPriority(player);
        final var card = addCardToZone(name, player, activated ? ZoneType.Battlefield : ZoneType.Hand); card.setSickness(false);
        final var ability = activated ? card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow() : card.getFirstSpellAbility(); ability.setActivatingPlayer(player);
        final List<Map<String, Object>> parents = new ArrayList<>(); game.observeEventEmission(e -> { if (e instanceof AiDecisionEvent d) { parents.add(d.data()); } }); game.setRecordAiDecisions(true);
        return new Fixture(game, player, other, owner, brain, card, ability, parents);
    }
    private PriorityDecisionRequest request(Fixture f) { final var ph = f.game.getPhaseHandler(); return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY, f.game, ph, f.player, ph.getPlayerTurn(), ph.getPhase()); }
    private Map<String, Object> parent(Fixture f) { Assert.assertEquals(f.parents.size(), 1); return f.parents.get(0); }
    private List<?> procedures(Fixture f) { return (List<?>) ((Map<?, ?>) parent(f).get("workerProcedures")).get("value"); }
    private void close(Fixture f) { f.game.closeEventObservations(); f.brain.retireRecordedActions(); }
    private AITimeoutTracker.Expired expired() { final var t = AITimeoutTracker.arm(System.nanoTime() - 1, false); try { return Assert.expectThrows(AITimeoutTracker.Expired.class, AITimeoutTracker::check); } finally { AITimeoutTracker.disarm(t); } }
    private AiPriorityObservation observation(Fixture f) throws Exception { final var field = AiController.class.getDeclaredField("priorityObservation"); field.setAccessible(true); return (AiPriorityObservation) field.get(f.brain); }
    private AiPriorityObservation.Invocation begin(Fixture f) throws Exception { final var source = observation(f).begin(request(f), f.game.getPhaseHandler(), true); source.beginStages(); source.beginWorkers(); return source; }
    private SpellAbility reactive(Fixture f, AiPriorityObservation.Invocation source, FlatMonteCarloPicker.Mode mode, List<SpellAbility> all, SpellAbility counter, CardCollection cards, SpellAbility top) throws Throwable {
        final var method = AiController.class.getDeclaredMethod("chooseReactively", FlatMonteCarloPicker.Mode.class, List.class, SpellAbility.class, CardCollection.class, SpellAbility.class, AiPriorityObservation.Invocation.class); method.setAccessible(true);
        try { return (SpellAbility) method.invoke(f.brain, mode, new ArrayList<>(all), counter, cards, top, source); } catch (InvocationTargetException failure) { throw failure.getCause(); }
    }
    private FlatMonteCarloPicker.Config config(boolean discovery) { final var cfg = new FlatMonteCarloPicker.Config(); cfg.reactive = true; cfg.discovery = discovery; cfg.extraCandidates = 4; cfg.maxCandidates = 4; cfg.budgetNanos = TimeUnit.SECONDS.toNanos(1); cfg.turnBudgetNanos = TimeUnit.SECONDS.toNanos(10); return cfg; }
    private void finish(Fixture f, AiPriorityObservation.Invocation source, SpellAbility result) throws Exception { source.returned(result == null ? null : List.of(result), AiPriorityDecisionRecorder.Status.COMPLETED); observation(f).end(source); }

    @DataProvider public Object[][] ordinary() { return new Object[][] {{"NORMAL", "NO_APPROVED_CANDIDATES"}, {"EXPIRED", "EVALUATION_TIMEOUT"}, {"RUNTIME", "EVALUATION_ERROR"}, {"ERROR", "EVALUATION_ERROR"}, {"SUCCESS", null}}; }
    @Test(dataProvider = "ordinary", groups = {"UnitTest", "fast"})
    public void actualFinalCallerRelatesItsOwnNativeResultWithoutRewritingOuterStatus(String kind, String cause) throws Exception {
        final var f = fixture("Archivist", true); final Throwable failure = kind.equals("EXPIRED") ? expired() : kind.equals("ERROR") ? new AssertionError("native evaluator") : new IllegalStateException("native evaluator"); final var calls = new AtomicInteger(); final var selected = new AtomicReference<SpellAbility>();
        Mockito.doAnswer(call -> { calls.incrementAndGet(); selected.set(call.getArgument(0)); if (!kind.equals("NORMAL") && !kind.equals("SUCCESS")) { throw failure; } return kind.equals("SUCCESS") ? AiPlayDecision.WillPlay : AiPlayDecision.CantPlayAi; }).when(f.brain).canPlaySa(Mockito.any());
        final var result = f.owner.chooseSpellAbilityToPlayWithContext(request(f)); Assert.assertEquals(calls.get(), 1);
        if (kind.equals("SUCCESS")) { Assert.assertNotNull(result); Assert.assertEquals(result.size(), 1); Assert.assertSame(result.get(0), selected.get()); } else { Assert.assertNull(result); }
        Assert.assertEquals(parent(f).get("status"), "COMPLETED"); Assert.assertEquals(parent(f).get("passCause"), cause); Assert.assertEquals(procedures(f).size(), 1);
        Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), kind.equals("RUNTIME") || kind.equals("ERROR") ? "ERROR" : "RETURNED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] prior() { return new Object[][] {{"BEFORE_LAND", false}, {"BEFORE_LAND", true}, {"ETB", false}}; }
    @Test(dataProvider = "prior", groups = {"UnitTest", "fast"})
    public void earlierFailedHelperCannotExplainALaterNormalPassOrHideALaterSuccessfulNativeReturn(String role, boolean success) throws Exception {
        final var f = fixture(role.equals("ETB") ? "Frilled Mystic" : "Opt", false); addCardToZone("Island", f.player, ZoneType.Battlefield);
        if (role.equals("BEFORE_LAND")) { f.card.setSVar("PlayBeforeLandDrop", "True"); }
        else {
            final var top = addCardToZone("Lightning Bolt", f.other, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(f.other); top.getTargets().add(f.player); top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.player);
            Mockito.doReturn(true).when(f.brain).checkETBEffects(Mockito.eq(f.card), Mockito.any(), Mockito.eq(ApiType.Counter));
        }
        final var calls = new AtomicInteger(); final var selected = new AtomicReference<SpellAbility>(); Mockito.doAnswer(call -> {
            final SpellAbility assessed = call.getArgument(0);
            if (assessed.getHostCard() != f.card) { return AiPlayDecision.CantPlayAi; } // other cards have independent native assessments
            if (calls.incrementAndGet() == 1) { throw new IllegalStateException("preliminary native get failure"); }
            selected.set(assessed); return success ? AiPlayDecision.WillPlay : AiPlayDecision.CantPlayAi;
        }).when(f.brain).canPlaySa(Mockito.any());
        final var result = f.owner.chooseSpellAbilityToPlayWithContext(request(f)); Assert.assertEquals(calls.get(), 2); Assert.assertEquals(procedures(f).size(), 2);
        Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), "ERROR"); Assert.assertEquals(((Map<?, ?>) procedures(f).get(1)).get("getOutcome"), "RETURNED");
        if (success) { Assert.assertNotNull(result); Assert.assertSame(result.get(0), selected.get()); Assert.assertSame(result.get(0).getHostCard(), f.card); } else { Assert.assertNull(result); }
        Assert.assertEquals(parent(f).get("passCause"), success ? null : "UNKNOWN"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] shortcuts() { return new Object[][] {{"BEFORE_LAND"}, {"ETB_COUNTER_RETURN"}}; }
    @Test(dataProvider = "shortcuts", groups = {"UnitTest", "fast"})
    public void successfulPreliminaryShortcutReturnsItsActualInstanceWithoutContinuingToAnotherHelper(String branch) throws Exception {
        final var f = fixture(branch.equals("BEFORE_LAND") ? "Opt" : "Frilled Mystic", false);
        addCardToZone("Island", f.player, ZoneType.Battlefield);
        if (branch.equals("BEFORE_LAND")) { f.card.setSVar("PlayBeforeLandDrop", "True"); }
        else {
            addCardToZone("Island", f.player, ZoneType.Battlefield); addCardToZone("Forest", f.player, ZoneType.Battlefield); addCardToZone("Forest", f.player, ZoneType.Battlefield);
            final var top = addCardToZone("Lightning Bolt", f.other, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(f.other); top.getTargets().add(f.player); top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.player);
            Mockito.doReturn(true).when(f.brain).checkETBEffects(Mockito.eq(f.card), Mockito.any(), Mockito.eq(ApiType.Counter));
        }
        final var calls = new AtomicInteger(); final var selected = new AtomicReference<SpellAbility>();
        Mockito.doAnswer(call -> { final SpellAbility assessed = call.getArgument(0); if (assessed.getHostCard() != f.card) { return AiPlayDecision.CantPlayAi; }
            calls.incrementAndGet(); selected.set(assessed); return AiPlayDecision.WillPlay;
        }).when(f.brain).canPlaySa(Mockito.any());
        final var result = f.owner.chooseSpellAbilityToPlayWithContext(request(f)); Assert.assertNotNull(result); Assert.assertEquals(result.size(), 1); Assert.assertSame(result.get(0), selected.get()); Assert.assertSame(result.get(0).getHostCard(), f.card);
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(procedures(f).size(), 1); Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), "RETURNED");
        final var stages = (List<?>) ((Map<?, ?>) parent(f).get("stages")).get("value");
        final var branches = stages.stream().map(r -> (Map<?, ?>) r).filter(r -> r.get("point").equals("POLICY_BRANCH")).map(r -> ((Map<?, ?>) r.get("body")).get("branch")).toList();
        Assert.assertEquals(branches, List.of(branch), "No subsequent ordinary/reactive selection after the native shortcut");
        Assert.assertEquals(parent(f).get("status"), "COMPLETED"); Assert.assertEquals(parent(f).get("nativeReturn"), "NONNULL_LIST"); Assert.assertNull(parent(f).get("passCause")); Assert.assertNull(f.card.getCastSA()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] reactiveKinds() { return new Object[][] {{"FALLBACK_NORMAL", "FALLBACK_NO_PLAY"}, {"FALLBACK_ERROR", "EVALUATION_ERROR"}, {"POOL_NORMAL", "NO_APPROVED_CANDIDATES"}, {"POOL_ERROR", "EVALUATION_ERROR"}}; }
    @Test(dataProvider = "reactiveKinds", groups = {"UnitTest", "fast"})
    public void actualReactiveConfigFallbackAndEmptyPoolUseTheirCurrentHelperWitness(String kind, String expected) throws Exception {
        final var f = fixture("Archivist", true); f.brain.setFlatMonteCarloOverride(true); Mockito.doReturn(true).when(f.brain).getBoolProperty(AiProps.FLAT_MC_ENABLED); Mockito.doReturn(true).when(f.brain).getBoolProperty(AiProps.FLAT_MC_REACTIVE);
        final var cfg = config(false); if (kind.startsWith("FALLBACK")) { cfg.budgetNanos = 0; }
        final var calls = new AtomicInteger(); Mockito.doAnswer(call -> { calls.incrementAndGet(); if (kind.endsWith("ERROR")) { throw new IllegalStateException("current native failure"); } return AiPlayDecision.CantPlayAi; }).when(f.brain).canPlaySa(Mockito.any());
        try (var configs = Mockito.mockStatic(FlatMonteCarloPicker.Config.class, Mockito.CALLS_REAL_METHODS)) {
            configs.when(() -> FlatMonteCarloPicker.Config.fromProfile(f.brain, f.player)).thenReturn(cfg); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
        }
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(parent(f).get("passCause"), expected); Assert.assertEquals(parent(f).get("status"), "COMPLETED"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] omissions() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "omissions", groups = {"UnitTest", "fast"})
    public void missingFactoryOrActualBankReservationCannotInventAFinalEvaluationCause(boolean budget) throws Exception {
        final var f = fixture("Archivist", true); Mockito.doThrow(new IllegalStateException("native evaluator")).when(f.brain).canPlaySa(Mockito.any());
        if (budget) {
            final var memory = Mockito.spy(f.brain.getCardMemory()); final var field = AiController.class.getDeclaredField("memory"); field.setAccessible(true); field.set(f.brain, memory);
            Mockito.doAnswer(call -> { final var state = f.owner.inputContextState(); final var work = state.getClass().getDeclaredField("remaining"); work.setAccessible(true); ((AtomicLong) work.get(state)).set(30); return call.callRealMethod(); }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
            final var issued = new AtomicReference<AiPriorityEvaluation>();
            try (var factories = Mockito.mockStatic(AiPriorityEvaluation.class, Mockito.CALLS_REAL_METHODS)) {
                factories.when(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any())).thenAnswer(call -> { final var value = (AiPriorityEvaluation) call.callRealMethod(); issued.set(value); return value; });
                Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f))); Assert.assertNotNull(issued.get(), "Token was paid before the real bank reservation refused");
            }
            Assert.assertEquals(((Map<?, ?>) parent(f).get("workerProcedures")).get("reason"), "BUDGET_EXHAUSTED");
        } else {
            try (var factories = Mockito.mockStatic(AiPriorityEvaluation.class, Mockito.CALLS_REAL_METHODS)) {
                factories.when(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(null); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f)));
                factories.verify(() -> AiPriorityEvaluation.begin(Mockito.any(), Mockito.any(), Mockito.any()), Mockito.times(1));
            }
        }
        Assert.assertEquals(parent(f).get("passCause"), "UNKNOWN"); Mockito.verify(f.brain, Mockito.times(1)).canPlaySa(Mockito.any()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualGetInterruptionKeepsItsInnerCauseAndOriginalCompletedOuterStatus() throws Exception {
        final var f = fixture("Archivist", true); f.game.AI_TIMEOUT = 30; final var entered = new CountDownLatch(1); final var caller = new AtomicReference<Thread>(); final var executor = Executors.newSingleThreadExecutor();
        Mockito.doAnswer(call -> { entered.countDown(); try { new CountDownLatch(1).await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) { } return AiPlayDecision.CantPlayAi; }).when(f.brain).canPlaySa(Mockito.any());
        try {
            final var result = executor.submit(() -> { caller.set(Thread.currentThread()); return f.owner.chooseSpellAbilityToPlayWithContext(request(f)); }); Assert.assertTrue(entered.await(5, TimeUnit.SECONDS)); caller.get().interrupt(); Assert.assertNull(result.get(5, TimeUnit.SECONDS));
            Assert.assertEquals(parent(f).get("passCause"), "EVALUATION_INTERRUPTED"); Assert.assertEquals(parent(f).get("status"), "COMPLETED"); Assert.assertNull(f.game.getEventObservationFailure());
        } finally { executor.shutdownNow(); close(f); }
    }

    @DataProvider public Object[][] extras() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "extras", groups = {"UnitTest", "fast"})
    public void discoveryThenNativeCombatFilteringCannotMasqueradeAsEmptyHelperExhaustionOrItsGetFailure(boolean failedGet) throws Throwable {
        final var f = fixture("Archivist", true); Mockito.doReturn(true).when(f.brain).getBoolProperty(AiProps.FLAT_MC_BROAD_DISCOVERY); final var calls = new AtomicInteger();
        Mockito.doAnswer(call -> { if (calls.incrementAndGet() == 2 && failedGet) { throw new IllegalStateException("after discovery"); } return AiPlayDecision.CantPlayAi; }).when(f.brain).canPlaySa(Mockito.any());
        final var source = begin(f); final var cfg = config(true);
        try (var configs = Mockito.mockStatic(FlatMonteCarloPicker.Config.class, Mockito.CALLS_REAL_METHODS)) {
            configs.when(() -> FlatMonteCarloPicker.Config.fromProfile(f.brain, f.player)).thenReturn(cfg);
            final var result = reactive(f, source, FlatMonteCarloPicker.Mode.BLOCKED, failedGet ? List.of(f.ability, f.ability) : List.of(f.ability), null, new CardCollection(), null); Assert.assertNull(result); finish(f, source, result);
        }
        Assert.assertEquals(calls.get(), failedGet ? 2 : 1); Assert.assertEquals(parent(f).get("passCause"), "UNKNOWN"); Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), failedGet ? "ERROR" : "RETURNED");
        Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualCaughtCounterExtraErrorRefusesAnOtherwiseNormalEmptyInputCause() throws Throwable {
        final var f = fixture("Archivist", true); final var top = addCardToZone("Lightning Bolt", f.other, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(f.other); top.getTargets().add(f.player); top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.player);
        final var counter = Mockito.spy(addCardToZone("Counterspell", f.player, ZoneType.Hand).getFirstSpellAbility()); counter.setActivatingPlayer(f.player); Mockito.doReturn(true).when(counter).canPlay(); Mockito.doThrow(new IllegalStateException("native counter target")).when(counter).canTargetSpellAbility(top);
        final var source = begin(f); final var cfg = config(true);
        try (var configs = Mockito.mockStatic(FlatMonteCarloPicker.Config.class, Mockito.CALLS_REAL_METHODS); var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS)) {
            configs.when(() -> FlatMonteCarloPicker.Config.fromProfile(f.brain, f.player)).thenReturn(cfg); abilities.when(() -> ComputerUtilAbility.getOriginalAndAltCostAbilities(Mockito.anyList(), Mockito.eq(f.player))).thenReturn(List.of(counter));
            Assert.assertNull(reactive(f, source, FlatMonteCarloPicker.Mode.RESPOND, List.of(), null, new CardCollection(), top)); finish(f, source, null);
        }
        Assert.assertEquals(parent(f).get("passCause"), "UNKNOWN"); Mockito.verify(counter, Mockito.times(1)).canPlay(); Mockito.verify(counter, Mockito.times(1)).canTargetSpellAbility(top); Assert.assertTrue(counter.getTargets().isEmpty()); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] laterSearch() { return new Object[][] {{false}, {true}}; }
    @Test(dataProvider = "laterSearch", groups = {"UnitTest", "fast"})
    public void actualLaterHoldOrSuccessfulSearchFallbackKeepsAnEarlierWorkerErrorIntermediate(boolean error) throws Throwable {
        final var f = fixture("Archivist", true); final var top = addCardToZone("Lightning Bolt", f.other, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(f.other); top.getTargets().add(f.player); top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.player);
        final var counter = addCardToZone("Counterspell", f.player, ZoneType.Hand).getFirstSpellAbility(); counter.setActivatingPlayer(f.player); counter.getTargets().add(top); final var cfg = config(false); final var source = begin(f); final var calls = new AtomicInteger();
        Mockito.doThrow(new IllegalStateException("earlier native helper")).when(f.brain).canPlaySa(Mockito.any());
        try (var configs = Mockito.mockStatic(FlatMonteCarloPicker.Config.class, Mockito.CALLS_REAL_METHODS); var picker = Mockito.mockStatic(FlatMonteCarloPicker.class, call -> {
            if (call.getMethod().getName().equals("choose")) { calls.incrementAndGet(); if (error) { throw new IllegalStateException("later native search"); } return FlatMonteCarloPicker.Result.keepHeuristic(null, "current hold"); } return call.callRealMethod();
        })) {
            configs.when(() -> FlatMonteCarloPicker.Config.fromProfile(f.brain, f.player)).thenReturn(cfg); final var result = reactive(f, source, FlatMonteCarloPicker.Mode.RESPOND, List.of(f.ability), counter, new CardCollection(), top);
            Assert.assertSame(result, error ? counter : null); finish(f, source, result);
        }
        Assert.assertEquals(calls.get(), 1); Assert.assertEquals(parent(f).get("passCause"), error ? null : "SEARCH_HOLD"); Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), "ERROR"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void actualFinalOwnStackVetoOverridesTheCurrentWorkersErrorCause() throws Exception {
        final var f = fixture("Fork", false); final var top = addCardToZone("Lightning Bolt", f.player, ZoneType.Hand).getFirstSpellAbility(); top.setActivatingPlayer(f.player); top.getTargets().add(f.other); top.setHostCard(f.game.getAction().moveToStack(top.getHostCard(), top)); f.game.getStack().add(top); f.game.getPhaseHandler().setPriority(f.player);
        Mockito.doThrow(new IllegalStateException("current native helper")).when(f.brain).canPlaySa(Mockito.any());
        try (var abilities = Mockito.mockStatic(ComputerUtilAbility.class, Mockito.CALLS_REAL_METHODS)) {
            abilities.when(() -> ComputerUtilAbility.getFirstCopySASpell(Mockito.anyList())).thenReturn(f.ability); Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f))); abilities.verify(() -> ComputerUtilAbility.getFirstCopySASpell(Mockito.anyList()), Mockito.times(2));
        }
        Assert.assertEquals(parent(f).get("passCause"), "OWN_STACK_VETO"); Assert.assertEquals(((Map<?, ?>) procedures(f).get(0)).get("getOutcome"), "ERROR"); Assert.assertNull(f.game.getEventObservationFailure()); close(f);
    }

    @DataProvider public Object[][] metadataFailures() { return new Object[][] {{"BIND"}, {"OBSERVE"}, {"RESULT"}, {"DISPOSITION"}}; }
    @Test(dataProvider = "metadataFailures", groups = {"UnitTest", "fast"})
    public void optionalCausalMetadataExpiryCannotEscapeAsANativeTimeoutOrSkipNativeEvaluation(String point) throws Exception {
        final var f = fixture("Archivist", true); final var failure = expired(); Mockito.doReturn(AiPlayDecision.CantPlayAi).when(f.brain).canPlaySa(Mockito.any());
        final var memory = Mockito.spy(f.brain.getCardMemory()); final var memoryField = AiController.class.getDeclaredField("memory"); memoryField.setAccessible(true); memoryField.set(f.brain, memory);
        Mockito.doAnswer(call -> {
            final var obs = observation(f); final var activeField = AiPriorityObservation.class.getDeclaredField("active"); activeField.setAccessible(true); final var active = activeField.get(obs);
            final var recorderField = AiPriorityObservation.Invocation.class.getDeclaredField("recorder"); recorderField.setAccessible(true); final var recorder = Mockito.spy((AiPriorityDecisionRecorder) recorderField.get(active)); recorderField.set(active, recorder);
            switch (point) {
                case "BIND" -> Mockito.doThrow(failure).when(recorder).bindEvaluation(Mockito.any(), Mockito.any());
                case "OBSERVE" -> Mockito.doThrow(failure).when(recorder).observeEvaluation(Mockito.any(), Mockito.any(), Mockito.any());
                case "RESULT" -> Mockito.doThrow(failure).when(recorder).evaluationResultEmpty(Mockito.any(), Mockito.anyBoolean());
                case "DISPOSITION" -> Mockito.doThrow(failure).when(recorder).singleEvaluationPass(Mockito.any());
                default -> throw new AssertionError(point);
            }
            return call.callRealMethod();
        }).when(memory).clearMemorySet(AiCardMemory.MemorySet.HELD_MANA_SOURCES_FOR_NEXT_SPELL);
        Assert.assertNull(f.owner.chooseSpellAbilityToPlayWithContext(request(f))); Assert.assertEquals(parent(f).get("status"), "COMPLETED"); Assert.assertEquals(parent(f).get("passCause"), "UNKNOWN");
        Mockito.verify(f.brain, Mockito.times(1)).canPlaySa(Mockito.any()); Assert.assertSame(f.game.getEventObservationFailure(), failure); close(f);
    }
}
