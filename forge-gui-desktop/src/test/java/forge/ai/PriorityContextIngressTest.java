package forge.ai;

import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.event.GameEventPlayerPriority;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Native priority ingress/default/AI paths; no new reactive recorder is activated by this seam. */
public class PriorityContextIngressTest extends AITest {
    private PriorityDecisionRequest request(Game game,Player chooser) {
        return new PriorityDecisionRequest(PriorityDecisionRequest.Origin.ENGINE_PRIORITY,game,game.getPhaseHandler(),chooser,
                game.getPhaseHandler().getPlayerTurn(),game.getPhaseHandler().getPhase());
    }
    private static final class TraceGame extends Game {
        final List<String> timeline; boolean rejectMetadataRead;
        TraceGame(List<RegisteredPlayer> players,GameRules rules,Match match,List<String> timeline) {
            super(players,rules,match);this.timeline=timeline;
        }
        @Override public long getId() {
            if(rejectMetadataRead){throw new AssertionError("Received metadata must not inspect a game identity");}return super.getId();
        }
        @Override public void stashGameState() {timeline.add("stash");super.stashGameState();}
    }
    private TraceGame game(List<String> timeline) {
        final List<RegisteredPlayer> participants=List.of(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("turn",null)),
                new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi("priority",null)));
        final GameRules rules=new GameRules(GameType.Constructed);final Match match=new Match(rules,participants,"Priority ingress");
        final TraceGame game=new TraceGame(participants,rules,match,timeline);game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1,game.getPlayers().get(1));game.getPhaseHandler().onStackResolved();
        game.observeEventEmission(e -> {if(e instanceof GameEventPlayerPriority){timeline.add("priority");}});
        timeline.clear();return game;
    }
    private static final class Policy extends PlayerControllerForTests {
        final List<PriorityDecisionRequest> requests=new ArrayList<>();final List<String> timeline;
        List<SpellAbility> returned; boolean repeatEmpty;Throwable failure;int calls,plays;
        Policy(Game g,Player p,List<String> timeline){super(g,p,p.getLobbyPlayer());this.timeline=timeline;}
        @Override public boolean isAI() {return true;}
        @Override public List<SpellAbility> chooseSpellAbilityToPlayWithContext(PriorityDecisionRequest request) {
            requests.add(request);return super.chooseSpellAbilityToPlayWithContext(request);
        }
        @Override public List<SpellAbility> chooseSpellAbilityToPlay() {
            calls++;timeline.add("choose");if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}
            if(calls>1&&!repeatEmpty){return null;}return returned;
        }
        @Override public boolean playChosenSpellAbility(SpellAbility sa){plays++;timeline.add("play:"+sa.getId());return false;}
    }

    @Test(groups={"UnitTest","fast"})
    public void carrierIsPureBorrowedMetadataAndDoesNotValidateOrDereferenceIt() {
        final TraceGame game=game(new ArrayList<>());final var phase=game.getPhaseHandler();final var p=game.getPlayers().get(0);
        game.rejectMetadataRead=true;
        final var carrier=new PriorityDecisionRequest(null,game,phase,p,null,null);
        Assert.assertSame(carrier.game(),game);Assert.assertSame(carrier.phaseHandler(),phase);Assert.assertSame(carrier.chooser(),p);
        Assert.assertNull(carrier.origin());Assert.assertNull(carrier.turnPlayer());Assert.assertNull(carrier.phase());
        game.rejectMetadataRead=false;game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void actualPhaseCallbackGetsCurrentActorAfterPriorityEventAndStash() {
        final List<String> timeline=new ArrayList<>();final TraceGame game=game(timeline);
        final Player turn=game.getPlayers().get(1),chooser=game.getPlayers().get(0);
        final Policy policy=new Policy(game,chooser,timeline);chooser.dangerouslySetController(policy);
        game.getPhaseHandler().setPriority(chooser);timeline.clear();game.getPhaseHandler().mainLoopStep();
        Assert.assertEquals(timeline,List.of("priority","stash","choose"));Assert.assertEquals(policy.calls,1);
        final var received=policy.requests.get(0);Assert.assertSame(received.game(),game);Assert.assertSame(received.phaseHandler(),game.getPhaseHandler());
        Assert.assertSame(received.chooser(),chooser);Assert.assertSame(received.turnPlayer(),turn);Assert.assertEquals(received.phase(),PhaseType.MAIN1);
        Assert.assertEquals(received.origin(),PriorityDecisionRequest.Origin.ENGINE_PRIORITY);game.closeEventObservations();
    }
    @DataProvider public Object[][] repeated(){return new Object[][]{{false},{true}};}
    @Test(dataProvider="repeated",groups={"UnitTest","fast"})
    public void emptyAndMultiAbilityListsKeepTheirRealEngineIterationAndFreshRequest(boolean multi) {
        final List<String> timeline=new ArrayList<>();final TraceGame game=game(timeline);final Player p=game.getPlayers().get(1);
        final Policy policy=new Policy(game,p,timeline);p.dangerouslySetController(policy);
        final Card a=addCardToZone("Island",p,ZoneType.Hand),b=addCardToZone("Forest",p,ZoneType.Hand);
        policy.returned=multi?new ArrayList<>(List.of(a.getFirstSpellAbility(),b.getFirstSpellAbility())):new ArrayList<>();
        final List<SpellAbility> original=policy.returned;timeline.clear();game.getPhaseHandler().mainLoopStep();
        Assert.assertSame(policy.returned,original);Assert.assertEquals(policy.calls,2);Assert.assertEquals(policy.plays,multi?2:0);
        Assert.assertEquals(policy.requests.size(),2);Assert.assertEquals(policy.requests.get(0),policy.requests.get(1));Assert.assertNotSame(policy.requests.get(0),policy.requests.get(1));
        final List<String> expected=new ArrayList<>(List.of("priority","stash","choose"));
        if(multi){expected.add("play:"+a.getFirstSpellAbility().getId());expected.add("play:"+b.getFirstSpellAbility().getId());}
        expected.addAll(List.of("priority","stash","choose"));Assert.assertEquals(timeline,expected);game.closeEventObservations();
    }
    @DataProvider public Object[][] errors(){return new Object[][]{{false},{true}};}
    @Test(dataProvider="errors",groups={"UnitTest","fast"})
    public void actualEngineCallbackPreservesOriginalNativeExceptionIdentity(boolean error) {
        final List<String> timeline=new ArrayList<>();final TraceGame game=game(timeline);final Player p=game.getPlayers().get(1);
        final Policy policy=new Policy(game,p,timeline);p.dangerouslySetController(policy);
        policy.failure=error?new AssertionError("native priority"):new IllegalStateException("native priority");timeline.clear();
        Assert.assertSame(Assert.expectThrows(policy.failure.getClass(),game.getPhaseHandler()::mainLoopStep),policy.failure);
        Assert.assertEquals(timeline,List.of("priority","stash","choose"));Assert.assertEquals(policy.calls,1);game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void nativeInnerLoopLimitDoesNotAskAnExtraQuestionOrInventAPass() {
        final List<String> timeline=new ArrayList<>();final TraceGame game=game(timeline);final Player p=game.getPlayers().get(1);
        final Policy policy=new Policy(game,p,timeline);policy.returned=new ArrayList<>();policy.repeatEmpty=true;p.dangerouslySetController(policy);
        game.getPhaseHandler().mainLoopStep();Assert.assertEquals(policy.calls,999);Assert.assertEquals(policy.requests.size(),999);Assert.assertEquals(policy.plays,0);
        game.closeEventObservations();
    }
    @Test(groups={"UnitTest","fast"})
    public void noPriorityAndGameOverChecksNeverCreateAnUnaskedCallback()throws Exception {
        final List<String> timeline=new ArrayList<>();final TraceGame game=game(timeline);final Player p=game.getPlayers().get(1);
        final Policy policy=new Policy(game,p,timeline);p.dangerouslySetController(policy);
        final var field=game.getPhaseHandler().getClass().getDeclaredField("givePriorityToPlayer");field.setAccessible(true);field.setBoolean(game.getPhaseHandler(),false);
        game.getPhaseHandler().mainLoopStep();Assert.assertEquals(policy.calls,0);
        field.setBoolean(game.getPhaseHandler(),true);for(final Player player:game.getPlayers()){player.intentionalDraw();}game.setGameOver(forge.game.GameEndReason.Draw);
        game.getPhaseHandler().mainLoopStep();Assert.assertEquals(policy.calls,0);game.closeEventObservations();
    }

    private static final class LegacyAi extends PlayerControllerAi {
        int calls;List<SpellAbility> returned;Throwable failure;
        LegacyAi(Game game,Player p){super(game,p,p.getLobbyPlayer());}
        @Override public List<SpellAbility> chooseSpellAbilityToPlay(){calls++;if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}return returned;}
    }
    @DataProvider public Object[][] legacy(){return new Object[][]{{false,"NULL"},{false,"EMPTY"},{false,"LIST"},{false,"RUNTIME"},{false,"ERROR"},
            {true,"NULL"},{true,"EMPTY"},{true,"LIST"},{true,"RUNTIME"},{true,"ERROR"}};}
    @Test(dataProvider="legacy",groups={"UnitTest","fast"})
    public void baseAndUnknownAiSubclassUseOriginalVirtualOnceWithExactListOrFailure(boolean ai,String kind) {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1);
        final List<SpellAbility> returned=kind.equals("NULL")?null:new ArrayList<>();
        if(kind.equals("LIST")){returned.add(addCardToZone("Island",p,ZoneType.Hand).getFirstSpellAbility());}
        final Throwable failure=kind.equals("RUNTIME")?new IllegalStateException("legacy priority"):kind.equals("ERROR")?new AssertionError("legacy priority"):null;
        final AtomicInteger calls=new AtomicInteger();
        final LegacyAi legacy=new LegacyAi(game,p);legacy.returned=returned;legacy.failure=failure;
        final var base=new PlayerControllerForTests(game,p,p.getLobbyPlayer()) {
            @Override public List<SpellAbility> chooseSpellAbilityToPlay(){calls.incrementAndGet();if(failure instanceof RuntimeException r){throw r;}if(failure instanceof Error e){throw e;}return returned;}
        };
        final var receiver=ai?legacy:base;
        if(failure==null){Assert.assertSame(receiver.chooseSpellAbilityToPlayWithContext(null),returned);}
        else{Assert.assertSame(Assert.expectThrows(failure.getClass(),() -> receiver.chooseSpellAbilityToPlayWithContext(request(game,p))),failure);}
        Assert.assertEquals(ai?legacy.calls:calls.get(),1);game.closeEventObservations();
    }
    @DataProvider public Object[][] nativeCases(){return new Object[][]{{"MATCH"},{"NULL"},{"MISMATCH"},{"FOREIGN"},{"COPY"},{"PLAIN"}};}
    @Test(dataProvider="nativeCases",groups={"UnitTest","fast"})
    public void exactNativeSelectionPreservesLegacyLandCaptureWithInertContext(String kind) {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1);final PlayerControllerAi ai=(PlayerControllerAi)p.getController();
        final Card land=addCardToZone("Island",p,ZoneType.Hand);for(final Player other:game.getPlayers()){fillLibrary(other,20);}
        game.AI_FLAT_MONTE_CARLO=false;final List<AiDecisionEvent> decisions=new ArrayList<>();final List<AiChoiceEvent> choices=new ArrayList<>();
        game.observeEventEmission(e -> {if(e instanceof AiDecisionEvent d){decisions.add(d);}if(e instanceof AiChoiceEvent c){choices.add(c);}});
        game.setRecordAiDecisions(true);
        PriorityDecisionRequest request=request(game,p);Game foreign=null;
        if(kind.equals("NULL")){request=null;}
        if(kind.equals("MISMATCH")){request=new PriorityDecisionRequest(null,game,null,game.getPlayers().get(0),null,PhaseType.END_OF_TURN);}
        if(kind.equals("FOREIGN")){foreign=initAndCreateGame();request=request(foreign,foreign.getPlayers().get(1));}
        if(kind.equals("COPY")){game.markAsSimulationCopy();}
        final var selected=kind.equals("PLAIN")?ai.chooseSpellAbilityToPlay():ai.chooseSpellAbilityToPlayWithContext(request);
        Assert.assertNotNull(selected);Assert.assertSame(selected.get(0).getHostCard(),land);
        Assert.assertEquals(decisions.size(),kind.equals("COPY")?0:1);Assert.assertTrue(choices.stream().noneMatch(c -> Integer.valueOf(2).equals(c.data().get("choiceSchemaVersion"))));
        if(foreign!=null){foreign.closeEventObservations();}game.closeEventObservations();
    }
    @DataProvider public Object[][] brainOverrides(){return new Object[][]{{"NULL"},{"LIST"},{"ERROR"}};}
    @Test(dataProvider="brainOverrides",groups={"UnitTest","fast"})
    public void unknownBrainSubclassRetainsItsOriginalVirtualSelection(String kind) {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1);final AtomicInteger calls=new AtomicInteger();
        final List<SpellAbility> returned=kind.equals("NULL")?null:new ArrayList<>();
        final Error failure=new AssertionError("custom brain");
        final AiController brain=new AiController(p,game) {
            @Override public List<SpellAbility> chooseSpellAbilityToPlay(){calls.incrementAndGet();if(kind.equals("ERROR")){throw failure;}return returned;}
        };
        if(kind.equals("ERROR")){Assert.assertSame(Assert.expectThrows(Error.class,() -> brain.chooseSpellAbilityToPlayWithContext(request(game,p))),failure);}
        else{Assert.assertSame(brain.chooseSpellAbilityToPlayWithContext(request(game,p)),returned);}
        Assert.assertEquals(calls.get(),1);game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"})
    public void actualNativePremainWaitRemainsANullReturnWithoutReactiveActivation() {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1);final PlayerControllerAi ai=(PlayerControllerAi)p.getController();
        for(final Player other:game.getPlayers()){fillLibrary(other,20);}addCardToZone("Island",p,ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.UPKEEP,p);ai.getAi().setFlatMonteCarloOverride(true);
        final List<AiDecisionEvent> decisions=new ArrayList<>();final List<AiChoiceEvent> choices=new ArrayList<>();
        game.observeEventEmission(e -> {if(e instanceof AiDecisionEvent d){decisions.add(d);}if(e instanceof AiChoiceEvent c){choices.add(c);}});
        game.setRecordAiDecisions(true);Assert.assertNull(ai.chooseSpellAbilityToPlayWithContext(request(game,p)));
        Assert.assertTrue(decisions.isEmpty());Assert.assertTrue(choices.isEmpty());game.closeEventObservations();
    }

}
