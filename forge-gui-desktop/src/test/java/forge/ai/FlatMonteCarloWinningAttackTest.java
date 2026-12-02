package forge.ai;

import forge.ai.simulation.FlatMonteCarloPicker;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;

/** Native winning-result transport; deliberately runs without decision/learning observations. */
public class FlatMonteCarloWinningAttackTest extends AITest {
    private record Setup(Game game,Player ai,Player opponent,Card attacker,Combat combat){ }
    private Setup setup(){
        final Game game=initAndCreateGame();final Player ai=game.getPlayers().get(1),opponent=game.getPlayers().get(0);
        final Card attacker=addCardToZone("Grizzly Bears",ai,ZoneType.Battlefield);attacker.setSickness(false);opponent.setLife(1,null);
        for(int i=0;i<10;i++){addCardToZone("Forest",ai,ZoneType.Library);addCardToZone("Mountain",opponent,ZoneType.Library);}
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS,ai);
        final Combat combat=new Combat(ai);game.getPhaseHandler().setCombat(combat);
        return new Setup(game,ai,opponent,attacker,combat);
    }
    @DataProvider public Object[][] baselines(){return new Object[][]{{false},{true}};}
    @Test(dataProvider="baselines",groups={"UnitTest","fast"},timeOut=60000)
    public void earlyWinningChoiceRetainsTheActualOriginalAttackMappingWithoutMutatingCombat(boolean alreadyAttacking){
        final Setup s=setup();if(alreadyAttacking){s.combat.addAttacker(s.attacker,s.opponent);}
        final var result=FlatMonteCarloPicker.chooseAttack(s.ai,s.combat,new FlatMonteCarloPicker.Config().maximized());
        Assert.assertFalse(s.game.isRecordingAiDecisions());Assert.assertEquals(result.reason,"wins");Assert.assertTrue(result.decidedByRollouts);
        Assert.assertNotNull(result.attackers,"A winning attack must carry its selected mapping to the native caller");
        Assert.assertEquals(result.attackers.size(),1);Assert.assertSame(result.attackers.keySet().iterator().next(),s.attacker);
        Assert.assertSame(result.attackers.get(s.attacker),s.opponent);Assert.assertSame(s.attacker.getGame(),s.game);
        Assert.assertEquals(s.combat.getAttackers().size(),alreadyAttacking?1:0,"The picker selects a mapping; its caller applies it");
        s.game.closeEventObservations();
    }

    @Test(groups={"UnitTest","fast"},timeOut=60000)
    public void nativeRefinementActuallyAppliesTheWinningAttackItSelected()throws Exception{
        final Setup s=setup();final var brain=((PlayerControllerAi)s.ai.getController()).getAi();
        s.game.AI_FLAT_MONTE_CARLO=true;s.game.AI_FLAT_MONTE_CARLO_MAX=true;s.game.AI_TIMEOUT=20;
        brain.setFlatMonteCarloOverride(true);brain.setFlatMonteCarloAttackOverride(true);
        final var refine=AiController.class.getDeclaredMethod("refineAttackWithFlatMonteCarlo",Player.class,Combat.class);refine.setAccessible(true);
        try{refine.invoke(brain,s.ai,s.combat);}catch(InvocationTargetException e){if(e.getCause() instanceof Error error){throw error;}if(e.getCause() instanceof RuntimeException runtime){throw runtime;}throw e;}
        final var result=brain.getLastFlatMonteCarloResult();Assert.assertNotNull(result);Assert.assertEquals(result.reason,"wins");
        Assert.assertTrue(result.decidedByRollouts);Assert.assertEquals(s.combat.getAttackers().size(),1);
        Assert.assertSame(s.combat.getAttackers().getFirst(),s.attacker);Assert.assertSame(s.combat.getDefenderByAttacker(s.attacker),s.opponent);
        Assert.assertFalse(s.game.isRecordingAiDecisions());s.game.closeEventObservations();
    }
}
