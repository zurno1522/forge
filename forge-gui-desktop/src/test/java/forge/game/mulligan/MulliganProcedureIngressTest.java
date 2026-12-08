package forge.game.mulligan;

import forge.MulliganDefs.MulliganRule;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.event.EngineObservationContext;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.event.MulliganObservationContext;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** Actual native short circuit, never a policy keep question. */
public class MulliganProcedureIngressTest extends AITest {
    private final MulliganContextIngressTest setup = new MulliganContextIngressTest();
    private List<MulliganObservationContext> observe(Game game) {
        final var facts = new ArrayList<MulliganObservationContext>();
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { }
            @Override public void captureObservation(EngineObservationContext context) { if (context instanceof MulliganObservationContext c) { facts.add(c); } }
        });
        return facts;
    }
    @DataProvider public Object[][] forcedRules() { return new Object[][] {{MulliganRule.Original}, {MulliganRule.Paris}, {MulliganRule.Vancouver}, {MulliganRule.London}, {MulliganRule.Houston}}; }
    @Test(dataProvider = "forcedRules", groups = {"UnitTest", "fast"})
    public void actualBuiltInNoAskBranchReportsEffectiveProcedureBeforeIndependentHoustonBottom(MulliganRule rule) throws Throwable {
        final var game = setup.game(false); final var policies = setup.install(game, new ArrayList<>()); final var first = game.getPlayers().get(1);
        for (var p : policies) {
            if (rule == MulliganRule.Original) { addCardToZone("Llanowar Elves", p.subject, ZoneType.Hand); }
            else if (rule != MulliganRule.Houston) { for (var card : new forge.game.card.CardCollection(p.subject.getCardsIn(ZoneType.Hand))) { game.getAction().moveToLibrary(card, null); } }
        }
        final var facts = observe(game); game.setRecordAiDecisions(true);
        try {
            if (rule == MulliganRule.London) {
                // London eligibility uses its native tuck total, not current hand emptiness.
                final var service = new MulliganService(first);
                for (int i = policies.size() - 1; i >= 0; i--) {
                    final var policy = policies.get(i);
                    final var exhausted = new LondonMulligan(policy.subject, false); exhausted.initializeObservation(rule, first); exhausted.timesMulliganed = 8; service.mulligans.add(exhausted);
                }
                MulliganContextIngressTest.run(service);
            } else { setup.perform(game, first, rule); }
            final var forced = facts.stream().filter(c -> c instanceof MulliganObservationContext.ForcedKeep).map(c -> (MulliganObservationContext.ForcedKeep) c).toList(); Assert.assertEquals(forced.size(), 2);
            Assert.assertSame(forced.get(0).procedure().subject(), first);
            for (var policy : policies) {
                Assert.assertEquals(policy.keepCalls, 0); Assert.assertEquals(policy.bottomCalls, rule == MulliganRule.Houston ? 1 : 0);
                final var fact = forced.stream().filter(c -> c.procedure().subject() == policy.subject).findFirst().orElseThrow(); final var p = fact.procedure();
                Assert.assertEquals(p.rule(), rule); Assert.assertSame(p.firstPlayer(), first); Assert.assertEquals(p.timesMulliganed(), rule == MulliganRule.London ? 8 : 0); Assert.assertFalse(p.firstMulliganFree()); Assert.assertTrue(p.ruleInstance().matchesObservationProcedure(p));
                if (rule == MulliganRule.Houston) { Assert.assertTrue(facts.indexOf(fact) < facts.indexOf(facts.stream().filter(c -> c instanceof MulliganObservationContext.MoveReturned m && m.request().chooser() == policy.subject).findFirst().orElseThrow())); }
            }
            Assert.assertFalse(facts.stream().anyMatch(c -> c instanceof MulliganObservationContext.KeepApplied));
        } finally { game.closeEventObservations(); }
    }
    @DataProvider public Object[][] failures() { return new Object[][] {{"NONE"}, {"CANCEL"}, {"NATIVE_ERROR"}, {"OBSERVER_RUNTIME"}, {"OBSERVER_ERROR"}, {"OFF"}, {"STANDALONE"}}; }
    @Test(dataProvider = "failures", groups = {"UnitTest", "fast"})
    public void forcedSelectionDoesNotQueryTuckOrControllerAndDoesNotCertifyKeepSuccess(String kind) throws Throwable {
        final var game = setup.game(false); final var player = game.getPlayers().get(1); final int[] calls = new int[3]; final var nativeFailure = new AssertionError("keep failed"); final var observerError = new AssertionError("observer failed"); final var observerRuntime = new IllegalStateException("observer");
        final var rule = new AbstractMulligan(player, true) {
            @Override public boolean canMulligan() { calls[0]++; return false; }
            @Override public int handSizeAfterNextMulligan() { throw new AssertionError("extra rule query"); }
            @Override public int tuckCardsDuringMulligan() { calls[1]++; throw new AssertionError("forced tuck query"); }
            @Override public void keep() { calls[2]++; if (kind.equals("NATIVE_ERROR")) { throw nativeFailure; } super.keep(); }
        };
        if (!kind.equals("STANDALONE")) { rule.initializeObservation(MulliganRule.London, player); }
        final var service = new MulliganService(player); service.mulligans.add(rule); final var facts = observe(game);
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(Event event) { }
            @Override public void captureObservation(EngineObservationContext context) {
                if (context instanceof MulliganObservationContext.ForcedKeep) {
                    if (kind.equals("OBSERVER_RUNTIME")) { throw observerRuntime; }
                    if (kind.equals("OBSERVER_ERROR")) { throw observerError; }
                    if (kind.equals("CANCEL")) { game.setAge(forge.game.GameStage.GameOver); }
                }
            }
        });
        game.setRecordAiDecisions(!kind.equals("OFF"));
        try {
            if (kind.equals("NATIVE_ERROR")) { Assert.assertSame(Assert.expectThrows(AssertionError.class, () -> MulliganContextIngressTest.run(service)), nativeFailure); }
            else if (kind.equals("OBSERVER_ERROR")) { Assert.assertSame(Assert.expectThrows(AssertionError.class, () -> MulliganContextIngressTest.run(service)), observerError); }
            else { MulliganContextIngressTest.run(service); }
            Assert.assertEquals(calls[0], 1); Assert.assertEquals(calls[1], 0); Assert.assertEquals(calls[2], kind.equals("CANCEL") || kind.equals("OBSERVER_ERROR") ? 0 : 1);
            Assert.assertEquals(facts.size(), kind.equals("OFF") || kind.equals("STANDALONE") ? 0 : 1);
            Assert.assertTrue(facts.stream().allMatch(c -> c instanceof MulliganObservationContext.ForcedKeep)); Assert.assertSame(game.getEventObservationFailure(), kind.equals("OBSERVER_RUNTIME") ? observerRuntime : null);
        } finally { game.closeEventObservations(); }
    }
}
