package forge.ai;

import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.event.GameEventSpellAbilityCast;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Real existing tracker/native execution, using a bounded prepared input with no recorder provider. */
public class AiPreparedActionsTest extends AITest {
    private record Fixture(Game game,Player p,Player other,PlayerControllerAi ai,AiController brain,AiActionTracker tracker,
                           SpellAbility first,SpellAbility second,List<Map<String,Object>> executions) { }
    private Fixture fixture() {
        final Game game=initAndCreateGame();final Player p=game.getPlayers().get(1),other=game.getPlayers().get(0);
        addCardToZone("Mountain",p,ZoneType.Battlefield);addCardToZone("Mountain",p,ZoneType.Battlefield);
        final SpellAbility first=addCardToZone("Lightning Bolt",p,ZoneType.Hand).getFirstSpellAbility();
        final SpellAbility second=addCardToZone("Shock",p,ZoneType.Hand).getFirstSpellAbility();
        for(final SpellAbility sa:List.of(first,second)){sa.setActivatingPlayer(p);sa.getTargets().add(other);}
        final PlayerControllerAi ai=(PlayerControllerAi)p.getController();final AiController brain=ai.getAi();
        game.AI_FLAT_MONTE_CARLO=false;game.setRecordAiDecisions(true);
        // Initialize through the existing V1 path: the new input must reuse this same tracker.
        brain.publishDecision(new AiDecisionRecorder(game,p,game.nextAiDecisionSequence()),null,"COMPLETED",null);
        final List<Map<String,Object>> executions=new ArrayList<>();
        game.observeEventEmission(e -> {if(e instanceof AiActionExecutionEvent action){executions.add(action.data());}});
        return new Fixture(game,p,other,ai,brain,brain.actionTracker(),first,second,executions);
    }
    private AiPreparedActions.Builder builder(Fixture f) {return new AiPreparedActions.Builder(f.p.getId()+":"+f.game.nextAiDecisionSequence(),f.p.getId());}
    private void add(AiPreparedActions.Builder b,SpellAbility actual) {
        Assert.assertTrue(b.add(actual.getId(),actual.getHostCard().getId(),actual.isLandAbility()?"LAND":actual.isSpell()?"SPELL":"ABILITY",actual));
    }
    private AiPreparedActions input(Fixture f,SpellAbility... abilities) {
        final var b=builder(f);for(final SpellAbility sa:abilities){add(b,sa);}return b.finish();
    }
    private AiActionTracker.Registration commit(Fixture f,AiPreparedActions input) {
        return f.tracker.commitSelected(f.tracker.prepareSelected(f.tracker.selectionScope(),input));
    }
    private void close(Fixture f) {f.brain.retireRecordedActions();f.game.closeEventObservations();}
    private Object field(Object o,String name)throws Exception {final var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}

    @Test(groups={"UnitTest","fast"})
    public void boundedBuilderFreezesIdentityReleasesItsCollectionAndCannotBeReused()throws Exception {
        final Fixture f=fixture();final var builder=builder(f);add(builder,f.first);add(builder,f.second);
        final var input=builder.finish();Assert.assertNotNull(input);Assert.assertNull(builder.finish());
        Assert.assertFalse(builder.add(1,2,"SPELL",f.first));Assert.assertTrue(((List<?>)field(builder,"entries")).isEmpty());
        final var rows=input.selectedActions();Assert.assertEquals(rows.size(),2);
        Assert.assertTrue(((String)rows.get(0).get("actionId")).endsWith(":0"));Assert.assertTrue(((String)rows.get(1).get("actionId")).endsWith(":1"));
        Assert.expectThrows(UnsupportedOperationException.class,() -> rows.clear());
        Assert.expectThrows(UnsupportedOperationException.class,() -> rows.get(0).put("sourceId",99));
        Assert.expectThrows(UnsupportedOperationException.class,() -> input.bindings().clear());close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void overCapOrInvalidEnrollmentRefusesTheWholeBatchAndDropsAllAliasReferences()throws Exception {
        final Fixture f=fixture();
        for(final String cause:List.of("CAP","NULL","KIND")) {
            final var b=builder(f);add(b,f.first);
            if(cause.equals("CAP")) {
                for(int i=1;i<AiPreparedActions.MAX_ACTIONS;i++){add(b,f.first);}
                Assert.assertFalse(b.add(f.first.getId(),f.first.getHostCard().getId(),"SPELL",f.first));
            } else {Assert.assertFalse(b.add(7,8,cause.equals("KIND")?"UNKNOWN":"SPELL",cause.equals("NULL")?null:f.second));}
            Assert.assertNull(b.finish());Assert.assertTrue(((List<?>)field(b,"entries")).isEmpty());
            Assert.assertNull(f.tracker.commitSelected(f.tracker.prepareSelected(f.tracker.selectionScope(),(AiPreparedActions)null)));
        }
        Assert.assertNull(f.tracker.begin(f.first));close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void emptyBatchStillClaimsGenerationAndDoesNotRegisterAnAction() {
        final Fixture f=fixture();final Object scope=f.tracker.selectionScope();
        final var old=f.tracker.prepareSelected(scope,input(f,f.first));
        final var empty=input(f);Assert.assertTrue(empty.selectedActions().isEmpty());
        Assert.assertNotNull(f.tracker.commitSelected(f.tracker.prepareSelected(scope,empty)));
        Assert.assertNull(f.tracker.commitSelected(old));Assert.assertNull(f.tracker.begin(f.first));close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void preparationAndCommitUsePrecapturedLongMetadataWithoutEngineGetters() {
        final Fixture f=fixture();final Card large=new Card(1L<<42,f.game);large.setOwner(f.p);large.setController(f.p,0);
        final SpellAbility original=new SpellAbility.EmptySa(ApiType.Cleanup,large),spy=org.mockito.Mockito.spy(original);
        final var b=builder(f);Assert.assertTrue(b.add(original.getId(),large.getId(),"ABILITY",spy));
        final var input=b.finish();Assert.assertNotNull(commit(f,input));org.mockito.Mockito.verifyNoInteractions(spy);
        Assert.assertEquals(input.selectedActions().get(0).get("sourceId"),1L<<42);
        final var attempt=f.tracker.begin(spy);Assert.assertNotNull(attempt);org.mockito.Mockito.verifyNoInteractions(spy);
        f.tracker.finish(attempt,"FAILED","TEST_FINISHED");close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void changingTheOriginalNativeListCannotMoveAStoredIdentityToAnotherAlias() {
        final Fixture f=fixture();final List<SpellAbility> nativeList=new ArrayList<>(List.of(f.first));final var b=builder(f);
        add(b,nativeList.get(0));final var input=b.finish();nativeList.set(0,f.second);nativeList.clear();
        Assert.assertNotNull(commit(f,input));Assert.assertNull(f.tracker.begin(f.second));Assert.assertNotNull(f.tracker.begin(f.first));close(f);
    }
    @DataProvider public Object[][] stale(){return new Object[][]{{"RETIRED"},{"SUPERSEDED"},{"CLOSED"}};}
    @Test(dataProvider="stale",groups={"UnitTest","fast"})
    public void preparedBatchCannotReenterAfterRetirementSupersessionOrRecordingClose(String cause) {
        final Fixture f=fixture();final Object scope=f.tracker.selectionScope();final var input=input(f,f.first);
        final var prepared=f.tracker.prepareSelected(scope,input);
        if(cause.equals("RETIRED")){f.tracker.retire();}else if(cause.equals("SUPERSEDED")){f.tracker.abandonPending("NEXT_SELECTION");}else{f.game.setRecordAiDecisions(false);}
        Assert.assertNull(f.tracker.commitSelected(prepared));Assert.assertNull(f.tracker.prepareSelected(scope,input));
        Assert.assertNull(f.tracker.begin(f.first));close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void onlyOneCompetingPreparedBatchCanClaimTheSameSelectionGeneration() {
        final Fixture f=fixture();final Object scope=f.tracker.selectionScope();
        final var first=f.tracker.prepareSelected(scope,input(f,f.first));
        final var second=f.tracker.prepareSelected(scope,input(f,f.second));
        Assert.assertNotNull(f.tracker.commitSelected(first));Assert.assertNull(f.tracker.commitSelected(second));
        Assert.assertNull(f.tracker.begin(f.second));Assert.assertNotNull(f.tracker.begin(f.first));close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void synchronousObserverCanStartRegisteredActionAndRollbackOnlyDropsUnstartedSiblings() {
        final Fixture f=fixture();final var input=input(f,f.first,f.second);final var registration=commit(f,input);
        final Error failure=new AssertionError("publication observer");final AtomicReference<AiActionTracker.Attempt> started=new AtomicReference<>();
        // A synthetic marker exercises Game's actual synchronous publication path; no reactive producer is active.
        final AiDecisionEvent marker=new AiDecisionEvent(Map.of("adapterPublicationTest",true));
        f.game.observeEventEmission(e -> {if(e==marker){started.set(f.tracker.begin(f.first));throw failure;}});
        Assert.assertSame(Assert.expectThrows(Error.class,() -> f.game.fireEvent(marker)),failure);
        f.tracker.rollbackSelected(registration);Assert.assertNotNull(started.get());Assert.assertNotNull(f.tracker.referenceFor(f.first));
        f.tracker.finish(started.get(),"FAILED","TEST_FINISHED");Assert.assertNull(f.tracker.begin(f.second));close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void actualNativeSpellExecutionUsesThisInputAndReportsExplicitUnknownTargetOrigin() {
        final Fixture f=fixture();final var input=input(f,f.first);
        final var external=input.bindings().get(0).provenance();
        external.added(f.first.getTargets().getSelectionStateIdentity(),new ArrayList<>(),
                new AiTargetProvenance.Origin("legacy-origin",f.p.getId(),AiTargetChoiceRecorder.reference(f.other)));
        final Map<?,?> seeded=(Map<?,?>)((List<?>)external.capture(f.first).get("abilities")).get(0);
        Assert.assertNotNull(((List<?>)seeded.get("targetChoices")).get(0),"The attempted borrowed provenance must actually be known in its own snapshot");
        Assert.assertNotNull(commit(f,input));
        final AtomicReference<Map<String,Object>> origins=new AtomicReference<>();
        f.game.observeEventEmission(e -> {if(e instanceof GameEventSpellAbilityCast){origins.set(f.brain.getTargetChoiceProvenance(f.game.getStack().peekAbility()));}});
        Assert.assertTrue(f.ai.playChosenSpellAbility(f.first));
        Assert.assertEquals(f.executions.size(),2);Assert.assertEquals(f.executions.get(1).get("status"),"SUCCEEDED");
        Assert.assertEquals(f.executions.get(1).get("actionId"),input.selectedActions().get(0).get("actionId"));
        Assert.assertNotNull(origins.get());final Map<?,?> group=(Map<?,?>)((List<?>)origins.get().get("abilities")).get(0);
        Assert.assertEquals(((List<?>)group.get("targetChoices")).size(),1);Assert.assertNull(((List<?>)group.get("targetChoices")).get(0));
        f.game.getStack().resolveStack();Assert.assertEquals(f.other.getLife(),17);close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void immediateExecutionCopyStillCannotBorrowAnUnselectedSiblingGrant() {
        final Fixture f=fixture();final SpellAbility template=addCardToZone("Archivist",f.p,ZoneType.Battlefield).getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow();
        final SpellAbility selected=template.copy();selected.setOriginalAbility(template);
        Assert.assertNotNull(commit(f,input(f,selected)));final var attempt=f.tracker.begin(selected);
        final SpellAbility sibling=template.copy();sibling.setOriginalAbility(template);
        final SpellAbility unselected=sibling.copy();unselected.setOriginalAbility(sibling);
        final SpellAbility execution=selected.copy();execution.setOriginalAbility(selected);
        Assert.assertNull(f.tracker.referenceFor(sibling));Assert.assertNull(f.tracker.referenceFor(unselected));Assert.assertNotNull(f.tracker.referenceFor(execution));
        execution.setCopied(true);Assert.assertNull(f.tracker.referenceFor(execution));
        f.tracker.finish(attempt,"FAILED","TEST_FINISHED");close(f);
    }
    @Test(groups={"UnitTest","fast"})
    public void legacyAndPreparedInputShareSupersessionAndRetirementWithoutASecondTracker() {
        final Fixture f=fixture();f.brain.publishDecision(new AiDecisionRecorder(f.game,f.p,f.game.nextAiDecisionSequence()),List.of(f.first),"COMPLETED",null);
        final var same=f.brain.actionTracker();Assert.assertSame(same,f.tracker);
        f.tracker.abandonPending("NEXT_SELECTION");Assert.assertNotNull(commit(f,input(f,f.second)));
        Assert.assertNull(f.tracker.begin(f.first));final var attempt=f.tracker.begin(f.second);Assert.assertNotNull(attempt);
        f.tracker.finish(attempt,"FAILED","TEST_FINISHED");f.tracker.retire();Assert.assertNull(f.tracker.begin(f.second));close(f);
    }
}
