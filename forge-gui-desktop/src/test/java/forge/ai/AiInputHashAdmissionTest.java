package forge.ai;

import forge.game.Game;
import forge.game.player.Player;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Original-controller hash admission, supplier guards and unchanged native callbacks. */
public class AiInputHashAdmissionTest extends AITest {
    @Test public void configuredHashGuardsRefuseBeforeStateAllocationOrSuppliers() throws Exception {
        for(String guard:List.of("OFF","COPY","CLOSED","INTERRUPTED")) {
            Game g=initAndCreateGame();Player p=g.getPlayers().get(1);var controller=(PlayerControllerAi)p.getController();
            controller.configureInputCapture(AiInputCaptureConfig.hashFour(7));
            if(!guard.equals("OFF"))g.setRecordAiDecisions(true);
            if(guard.equals("COPY"))g.markAsSimulationCopy();if(guard.equals("CLOSED"))g.closeEventObservations();
            if(guard.equals("INTERRUPTED"))Thread.currentThread().interrupt();
            try {
                var c=AiInputContext.capture(p,null,"BEFORE_SELECTOR","RULES_STATE",()->true,()->{throw new AssertionError("guard supplier");});
                Assert.assertEquals(admission(c).get("status"),"BYPASSED");Assert.assertNull(admission(c).get("ordinal"));
                var f=PlayerControllerAi.class.getDeclaredField("inputContextState");f.setAccessible(true);Assert.assertNull(f.get(controller));
            } finally {Thread.interrupted();}
        }
    }
    @Test public void independentUnsignedPythonVectorsMatchActualCounterAtLongBoundaries() throws Exception {
        final com.google.gson.JsonArray vectors;
        try(var stream=AiInputHashAdmissionTest.class.getResourceAsStream("/forge/ai/hash-four-admission-vectors.json")) {
            Assert.assertNotNull(stream);
            vectors=com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray();
        }
        var field=AiInputAdmission.class.getDeclaredField("ordinal");field.setAccessible(true);
        for(var element:vectors) {
            var v=element.getAsJsonObject();long seed=v.get("seed").getAsLong(),ordinal=v.get("ordinal").getAsLong();
            var counter=new AiInputAdmission(AiInputCaptureConfig.hashFour(seed),v.get("playerId").getAsLong());
            ((AtomicLong)field.get(counter)).set(ordinal-1);var ticket=counter.next();
            Assert.assertEquals(ticket.get("ordinal"),ordinal);Assert.assertEquals(ticket.get("status"),v.get("selected").getAsBoolean()?"ADMITTED":"SAMPLED_OUT");
            Assert.assertEquals(ticket.get("observationSeed"),seed);Assert.assertEquals(ticket.get("denominator"),4);
        }
    }
    private Game configured() {
        Game game=initAndCreateGame();
        for (Player p:game.getPlayers()) { ((PlayerControllerAi)p.getController()).configureInputCapture(AiInputCaptureConfig.hashFour(7)); }
        game.setRecordAiDecisions(true);return game;
    }
    private Map<String,Object> capture(Player p) { return AiInputContext.capture(p,null,"BEFORE_SELECTOR","RULES_STATE",()->true); }
    private Map<?,?> admission(Map<?,?> c) { return (Map<?,?>)c.get("admission"); }

    @Test public void skippedTicketsReadNoSuppliersOrWorkAndSelectedTicketsKeepFeaturesAndRng() {
        Game g=configured();Player p=g.getPlayers().get(1);var state=((PlayerControllerAi)p.getController()).inputContextState();
        var expected=new AiInputAdmission(AiInputCaptureConfig.hashFour(7),p.getId());long rng=MyRandom.callCount();int[] calls={0};int omitted=0,selected=0;
        Map<?,?> previousPolicy=null;
        for(int i=1;i<=32;i++) {
            var ticket=expected.next();boolean sample="SAMPLED_OUT".equals(ticket.get("status"));long before=state.remainingWork();
            var c=AiInputContext.capture(p,null,"BEFORE_SELECTOR","RULES_STATE",()->true,()->{calls[0]++;return AiPromptInput.range(0,7);});
            Assert.assertEquals(admission(c),ticket);
            if(sample) {
                omitted++;Assert.assertEquals(state.remainingWork(),before);Assert.assertNull(c.get("policy"));
                Assert.assertEquals(c.get("status"),"UNAVAILABLE");
                Assert.assertEquals(c.get("omissions"),List.of(Map.of("component","CONTEXT","reason","ADMISSION_SAMPLED")));
            } else {
                selected++;Assert.assertTrue(state.remainingWork()<before);Assert.assertNotNull(c.get("policy"));
                if(previousPolicy!=null)Assert.assertEquals(c.get("policy"),previousPolicy);previousPolicy=(Map<?,?>)c.get("policy");
            }
        }
        Assert.assertTrue(omitted>0&&selected>0);Assert.assertEquals(calls[0],selected);Assert.assertEquals(MyRandom.callCount(),rng);
        Assert.assertEquals(admission(capture(g.getPlayers().get(0))).get("ordinal"),1L);
    }

    @Test public void samplingPrecedesNaturalBudgetExhaustionAndNeverReplenishes() {
        Game g=configured();
        for(Player actor:g.getPlayers())for(int i=0;i<40;i++)addCardToZone("Memnite",actor,forge.game.zone.ZoneType.Battlefield).setName("Fixture public "+actor.getId()+" "+i);
        Player p=g.getPlayers().get(1);var state=((PlayerControllerAi)p.getController()).inputContextState();
        boolean sawExhausted=false,sawSampledAfter=false;long previous=state.remainingWork();
        for(int i=0;i<10000;i++) {
            var c=capture(p);long remaining=state.remainingWork();Assert.assertTrue(remaining<=previous);previous=remaining;
            if("ADMITTED".equals(admission(c).get("status"))&&"UNAVAILABLE".equals(c.get("status"))) {
                Assert.assertEquals(c.get("omissions"),List.of(Map.of("component","CONTEXT","reason","BUDGET_EXHAUSTED")));sawExhausted=true;
            }
            if(sawExhausted&&"SAMPLED_OUT".equals(admission(c).get("status"))) {sawSampledAfter=true;break;}
        }
        Assert.assertTrue(sawExhausted&&sawSampledAfter);Assert.assertEquals(state.remainingWork(),0L);
    }

    @Test public void nativeCallbacksAndFailureIdentitySurviveThinning() {
        Game g=configured();Player p=g.getPlayers().get(1);int[] callbacks={0},events={0};long rng=MyRandom.callCount();
        var ability=addCardToZone("Lightning Bolt",p,forge.game.zone.ZoneType.Hand).getFirstSpellAbility();ability.setActivatingPlayer(p);
        rng=MyRandom.callCount();
        g.observeEventEmission(e->{if(e instanceof AiChoiceEvent)events[0]++;});
        for(int i=0;i<32;i++)Assert.assertEquals(AiNumberChoiceRecorder.range(p,ability,"CONTROLLER_NUMBER_RANGE",0,7,()->{callbacks[0]++;return 3;}),Integer.valueOf(3));
        Assert.assertEquals(callbacks[0],32);Assert.assertEquals(events[0],64);Assert.assertEquals(MyRandom.callCount(),rng);Assert.assertNull(g.getEventObservationFailure());
        var failure=new IllegalArgumentException("native selector");
        Assert.assertSame(Assert.expectThrows(IllegalArgumentException.class,()->AiNumberChoiceRecorder.range(p,ability,"CONTROLLER_NUMBER_RANGE",0,7,()->{throw failure;})),failure);
    }

    @Test public void explicitConfigurationIsImmutableAndCannotFollowDisclosureState() {
        Game g=initAndCreateGame();Player p=g.getPlayers().get(1);var c=(PlayerControllerAi)p.getController();
        c.configureInputCapture(AiInputCaptureConfig.hashFour(7));c.configureInputCapture(AiInputCaptureConfig.hashFour(7));
        Assert.expectThrows(IllegalStateException.class,()->c.configureInputCapture(AiInputCaptureConfig.hashFour(8)));
        Assert.expectThrows(IllegalStateException.class,c::configureInputCapture);
        g.setRecordAiDecisions(true);
        final var shown=new forge.game.card.CardCollection(addCardToZone("Forest",p,forge.game.zone.ZoneType.Hand));
        AiEffectChoiceRecorder.prompt(p,()->{c.reveal(shown,forge.game.zone.ZoneType.Hand,p);return null;});
        final long remaining=c.inputContextState().remainingWork();Assert.assertTrue(remaining<AiInputContext.MAX_GAME_WORK/2);
        g.setRecordAiDecisions(false);
        Assert.expectThrows(IllegalStateException.class,()->c.configureInputCapture(AiInputCaptureConfig.hashFour(7)));
        Assert.assertEquals(c.inputContextState().remainingWork(),remaining);
        g.setRecordAiDecisions(true);final var first=admission(capture(p));Assert.assertEquals(first.get("ordinal"),1L);Assert.assertEquals(first.get("observationSeed"),7L);
        Assert.expectThrows(IllegalArgumentException.class,()->AiInputCaptureConfig.hashFour(-1));
    }

    @Test public void overflowRetainsConfiguredPolicyWithoutCallingSuppliersOrSpendingWork() throws Exception {
        Game g=configured();Player p=g.getPlayers().get(1);var state=((PlayerControllerAi)p.getController()).inputContextState();
        var f=AiInputContext.State.class.getDeclaredField("admission");f.setAccessible(true);Object counter=f.get(state);
        var o=AiInputAdmission.class.getDeclaredField("ordinal");o.setAccessible(true);((AtomicLong)o.get(counter)).set(Long.MAX_VALUE-1);
        Assert.assertEquals(admission(capture(p)).get("ordinal"),Long.MAX_VALUE);long work=state.remainingWork();
        var c=AiInputContext.capture(p,null,"BEFORE_SELECTOR","RULES_STATE",()->true,()->{throw new AssertionError("overflow supplier");});
        Assert.assertEquals(admission(c).get("status"),"COUNTER_OVERFLOW");Assert.assertEquals(admission(c).get("observationSeed"),7L);
        Assert.assertEquals(state.remainingWork(),work);Assert.assertNull(admission(c).get("ordinal"));
    }
}
