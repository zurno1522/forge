package forge.ai;

import forge.game.card.Card;
import forge.game.combat.CombatUtil;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import org.testng.Assert;
import org.testng.annotations.Test;

public class AiUnblockablePaymentTest extends AITest {
    private Player attackingPlayer() {
        var game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player defender = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        addCard("Grizzly Bears", defender);
        defender.setLife(1, null);
        addCards("Forest", 3, ai);
        return ai;
    }

    private SpellAbility passage(Player ai) {
        SpellAbility ability = addCard("Rogue's Passage", ai).getSpellAbilities().stream()
                .filter(sa -> "MakeUnblockable".equals(sa.getParam("AILogic"))).findFirst().orElseThrow();
        ability.setActivatingPlayer(ai);
        return ability;
    }

    @Test
    public void cannotFundEvasionByTappingTheOnlyAttacker() {
        Player ai = attackingPlayer();
        Card kami = addCard("Kami of Whispered Hopes", ai);
        kami.setSickness(false);
        SpellAbility ability = passage(ai);
        var brain = ((PlayerControllerAi) ai.getController()).getAi();
        Assert.assertEquals(brain.canPlaySa(ability), AiPlayDecision.WillPlay);
        Assert.assertSame(ability.getTargetCard(), kami);
        Assert.assertFalse(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));
        Assert.assertFalse(kami.isTapped());
        var plays = brain.chooseSpellAbilityToPlay();
        Assert.assertTrue(plays == null || plays.stream().noneMatch(sa -> sa.getHostCard() == ability.getHostCard()));

        addCard("Forest", ai);
        Assert.assertEquals(brain.canPlaySa(ability), AiPlayDecision.WillPlay);
        Assert.assertTrue(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));
        Assert.assertTrue(ComputerUtil.handlePlayingSpellAbility(ai, ability, null));
        Assert.assertSame(ai.getGame().getStack().peekAbility().getTargetCard(), kami);
        ai.getGame().getStack().resolveStack();
        Assert.assertTrue(CombatUtil.canAttack(kami));
        Assert.assertTrue(ability.getHostCard().isTapped());
        Assert.assertFalse(kami.isTapped());
    }

    @Test
    public void manaReservationFollowsTheSelectedAttacker() {
        Player ai = attackingPlayer();
        Card kami = addCard("Kami of Whispered Hopes", ai);
        kami.setSickness(false);
        Card lions = addCard("Savannah Lions", ai);
        lions.setSickness(false);
        SpellAbility ability = passage(ai);
        ability.getTargets().add(kami);
        Assert.assertFalse(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));

        ability.resetTargets();
        ability.getTargets().add(lions);
        Assert.assertTrue(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));
        Assert.assertTrue(ComputerUtil.handlePlayingSpellAbility(ai, ability, null));
        Assert.assertTrue(kami.isTapped());
        Assert.assertFalse(lions.isTapped());
    }

    @Test
    public void filterManaLeavesTheIntendedAttackerReady() {
        Player ai = attackingPlayer();
        Card kami = addCard("Kami of Whispered Hopes", ai);
        kami.setSickness(false);
        Card signet = addCard("Azorius Signet", ai);
        SpellAbility ability = passage(ai);
        ability.getTargets().add(kami);

        // Three lands and the Signet pay four, including the mana to start the Signet.
        Assert.assertTrue(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));
        Assert.assertTrue(ComputerUtil.handlePlayingSpellAbility(ai, ability, null));
        Assert.assertTrue(signet.isTapped());
        Assert.assertFalse(kami.isTapped());
    }

    @Test
    public void sentinelNeedsAnotherHelperBesidesTheAttacker() {
        Player ai = attackingPlayer();
        Card attacker = addCard("Savannah Lions", ai);
        attacker.setSickness(false);
        Card sentinel = addCard("Jaspera Sentinel", ai);
        sentinel.setSickness(false);
        SpellAbility ability = passage(ai);
        ability.getTargets().add(attacker);
        Assert.assertFalse(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));

        Card helper = addCard("Grizzly Bears", ai);
        Assert.assertTrue(ComputerUtilMana.canPayManaCost(ability, ai, 0, false));
        Assert.assertTrue(ComputerUtil.handlePlayingSpellAbility(ai, ability, null));
        Assert.assertSame(ai.getGame().getStack().peekAbility().getTargetCard(), attacker);
        Assert.assertTrue(sentinel.isTapped());
        Assert.assertTrue(helper.isTapped());
        Assert.assertFalse(attacker.isTapped());
    }
}
