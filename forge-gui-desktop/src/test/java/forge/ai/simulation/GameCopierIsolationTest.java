package forge.ai.simulation;

import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import org.testng.Assert;
import org.testng.annotations.Test;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

public class GameCopierIsolationTest extends SimulationTest {
    @Test
    public void faceDownExilePreservesExplicitViewersInTheCopy() {
        final Game game = initAndCreateGame(false, 4);
        final Player owner = game.getPlayers().get(0);
        final Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, owner);
        final Card foretold = addCardToZone("Behold the Multiverse", owner, ZoneType.Exile);
        foretold.setForetold(true);
        foretold.turnFaceDown(true);
        foretold.addMayLookFaceDownExile(owner);
        final Card hidden = addCardToZone("Lightning Bolt", owner, ZoneType.Exile);
        hidden.turnFaceDown(true);
        hidden.addMayLookFaceDownExile(ai);
        final Card unknown = addCardToZone("Forest", ai, ZoneType.Exile);
        unknown.turnFaceDown(true);
        final Card publicCard = addCardToZone("Island", owner, ZoneType.Exile);

        final GameCopier copy = GameSimulator.forRollout(game, ai, false).getGameCopier();
        for (final Player viewer : game.getPlayers()) {
            final var copiedViewer = copy.find(viewer).getView();
            Assert.assertEquals(copy.find(foretold).getView().canBeShownTo(copiedViewer), viewer == owner);
            Assert.assertEquals(copy.find(hidden).getView().canBeShownTo(copiedViewer), viewer == ai);
            Assert.assertFalse(copy.find(unknown).getView().canBeShownTo(copiedViewer));
            Assert.assertTrue(copy.find(publicCard).getView().canBeShownTo(copiedViewer));
        }
        Assert.assertTrue(copy.find(foretold).getView().isForeTold());
        Assert.assertTrue(copy.find(foretold).getView().isFaceDown());
        Assert.assertSame(copy.find(hidden).getView().getCurrentState(), copy.find(hidden).getCurrentState().getView());
        copy.find(foretold).addMayLookFaceDownExile(copy.find(ai));
        Assert.assertTrue(copy.find(foretold).mayPlayerLook(copy.find(ai)));
        Assert.assertFalse(foretold.mayPlayerLook(ai));
    }

    @Test
    public void foretoldCastPreservesEntryTurnAndBlocksSameTurnCast() {
        final Game game = initAndCreateGame(false, 2);
        final Player ai = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        addCards("Forest", 3, ai);
        addCards("Plains", 1, ai);
        final Card soldier = addCardToZone("The Foretold Soldier", ai, ZoneType.Exile);
        soldier.turnFaceDown(true);
        soldier.setForetold(true);
        soldier.addMayLookFaceDownExile(ai);
        final int exiledTurn = soldier.getTurnInZone();

        // Same turn: foretold card cannot be cast yet.
        final GameCopier sameTurnCopy = GameSimulator.forRollout(game, ai, false).getGameCopier();
        Assert.assertTrue(sameTurnCopy.find(soldier).enteredThisTurn());
        Assert.assertTrue(sameTurnCopy.find(soldier).getAllPossibleAbilities(sameTurnCopy.find(ai), true).isEmpty());

        // Later turn: entry turn must survive the copy so the foretold alternative cost stays available.
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        soldier.setTurnInZone(exiledTurn - 1);
        final GameSimulator sim = GameSimulator.forRollout(game, ai, false);
        final Card copiedSoldier = sim.getGameCopier().find(soldier);
        Assert.assertEquals(copiedSoldier.getTurnInZone(), exiledTurn - 1);
        Assert.assertFalse(copiedSoldier.enteredThisTurn());
        final SpellAbility liveCast = soldier.getAllPossibleAbilities(ai, true).stream()
                .filter(SpellAbility::isForetold).findFirst().orElseThrow();
        Assert.assertEquals(sim.applyForRollout(liveCast, true), GameSimulator.Application.APPLIED);

        // Opponent hidden foretold card stays hidden from ai while preserving its public entry turn.
        final Player opponent = game.getPlayers().get(1);
        final Card oppHidden = addCardToZone("Behold the Multiverse", opponent, ZoneType.Exile);
        oppHidden.turnFaceDown(true);
        oppHidden.setForetold(true);
        oppHidden.addMayLookFaceDownExile(opponent);
        oppHidden.setTurnInZone(exiledTurn - 2);
        final GameCopier hiddenCopy = GameSimulator.forRollout(game, ai, false).getGameCopier();
        Assert.assertFalse(hiddenCopy.find(oppHidden).getView().canBeShownTo(hiddenCopy.find(ai).getView()));
        Assert.assertEquals(hiddenCopy.find(oppHidden).getTurnInZone(), exiledTurn - 2);
        Assert.assertFalse(hiddenCopy.find(oppHidden).enteredThisTurn());
    }

    @Test
    public void plottedCastPreservesEntryTurnWithoutFiringBecomesPlottedTrigger() {
        final Game game = initAndCreateGame(false, 2);
        final Player ai = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        // Longhorn Sharpshooter triggers in Exile on BecomesPlotted; copying must not fire it.
        final Card plotted = addCardToZone("Longhorn Sharpshooter", ai, ZoneType.Exile);
        plotted.setPlottedNoTrigger(true);
        final int exiledTurn = plotted.getTurnInZone();

        final GameCopier sameTurnCopy = GameSimulator.forRollout(game, ai, false).getGameCopier();
        Assert.assertTrue(sameTurnCopy.find(plotted).isPlotted());
        Assert.assertTrue(sameTurnCopy.find(plotted).enteredThisTurn());
        Assert.assertTrue(sameTurnCopy.find(plotted).getAllPossibleAbilities(sameTurnCopy.find(ai), true).stream()
                .noneMatch(sa -> sa.isAlternativeCost(forge.game.spellability.AlternativeCost.Plotted)));
        Assert.assertTrue(sameTurnCopy.getCopiedGame().getStack().isEmpty());
        Assert.assertTrue(game.getStack().isEmpty());
        Assert.assertEquals(sameTurnCopy.getCopiedGame().getPlayers().get(1).getLife(), 20);

        plotted.setTurnInZone(exiledTurn - 1);
        final GameSimulator sim = GameSimulator.forRollout(game, ai, false);
        final Card copied = sim.getGameCopier().find(plotted);
        Assert.assertTrue(copied.isPlotted());
        Assert.assertFalse(copied.enteredThisTurn());
        Assert.assertTrue(sim.getSimulatedGameState().getStack().isEmpty());
        final SpellAbility liveCast = plotted.getAllPossibleAbilities(ai, true).stream()
                .filter(sa -> sa.isAlternativeCost(forge.game.spellability.AlternativeCost.Plotted))
                .findFirst().orElseThrow();
        Assert.assertEquals(sim.applyForRollout(liveCast, true), GameSimulator.Application.APPLIED);

        // Mutating the copied plotted flag must never alter the live card.
        copied.setPlottedNoTrigger(false);
        Assert.assertTrue(plotted.isPlotted());
    }

    @Test
    public void detachingEquipmentAndDealingCommanderDamageAffectOnlyOneRollout() {
        final Game game = initAndCreateGame(false, 4);
        final Player ai = game.getPlayers().get(1);
        final Player opponent = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        final Card commander = addCard("Emmara, Soul of the Accord", ai);
        ai.addCommander(commander);
        opponent.addCommanderDamage(commander, 5);
        final Card cloak = addCard("Whispersilk Cloak", ai);
        cloak.attachToEntity(commander, null);
        game.getAction().checkStateEffects(true);

        final GameCopier first = GameSimulator.forRollout(game, ai, false).getGameCopier();
        final GameCopier sibling = GameSimulator.forRollout(game, ai, false).getGameCopier();
        for (final GameCopier copy : List.of(first, sibling)) {
            Assert.assertSame(copy.find(ai).getCommanders().get(0), copy.find(commander));
            Assert.assertSame(copy.find(cloak).getEntityAttachedTo(), copy.find(commander));
        }
        first.find(cloak).unattachFromEntity(first.find(commander));
        first.find(opponent).addCommanderDamage(first.find(commander), 2);
        Assert.assertNull(first.find(cloak).getEntityAttachedTo());
        Assert.assertEquals(first.find(opponent).getCommanderDamage(first.find(commander)), 7);
        Assert.assertSame(sibling.find(cloak).getEntityAttachedTo(), sibling.find(commander));
        Assert.assertEquals(sibling.find(opponent).getCommanderDamage(sibling.find(commander)), 5);
        Assert.assertSame(cloak.getEntityAttachedTo(), commander);
        Assert.assertEquals(opponent.getCommanderDamage(commander), 5);
    }

    @Test
    public void pendingSpellTargetsAndActivatingPlayerBelongToTheirRollout() {
        final Game game = initAndCreateGame(false, 4);
        final Player ai = game.getPlayers().get(1);
        final Player opponent = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        final SpellAbility bolt = addCardToZone("Lightning Bolt", opponent, ZoneType.Hand).getFirstSpellAbility();
        bolt.setActivatingPlayer(opponent);
        bolt.setHostCard(game.getAction().moveToStack(bolt.getHostCard(), bolt));
        bolt.getTargets().add(ai);
        game.getStack().addAndUnfreeze(bolt);

        final GameSimulator first = GameSimulator.forRollout(game, ai, true);
        final GameSimulator sibling = GameSimulator.forRollout(game, ai, true);
        final SpellAbility copy = first.getSimulatedGameState().getStack().peekAbility();
        Assert.assertSame(copy.getActivatingPlayer(), first.getGameCopier().find(opponent));
        Assert.assertSame(copy.getTargets().getFirstTargetedPlayer(), first.getSimulatedAiPlayer());
        final int life = ai.getLife();
        GameSimulator.resolveStack(first.getSimulatedGameState(), first.getGameCopier().find(opponent));
        Assert.assertTrue(first.getSimulatedGameState().getStack().isEmpty());
        Assert.assertEquals(first.getSimulatedAiPlayer().getLife(), life - 3);
        Assert.assertEquals(ai.getLife(), life);
        Assert.assertEquals(sibling.getSimulatedAiPlayer().getLife(), life);
        Assert.assertSame(sibling.getSimulatedGameState().getStack().peekAbility().getTargets().getFirstTargetedPlayer(),
                sibling.getSimulatedAiPlayer());
        Assert.assertSame(game.getStack().peekAbility().getTargets().getFirstTargetedPlayer(), ai);
    }

    @Test
    public void rememberedTokenBelongsToTheCopyEvenAfterAnotherCopyForgetsIt() {
        final Game game = initAndCreateGame(false, 4);
        final Player ai = game.getPlayers().get(1);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        final Card source = addCard("Grizzly Bears", ai);
        final Card treasure = addToken("c_a_treasure_sac", ai);
        source.addRemembered(treasure);

        final GameCopier first = GameSimulator.forRollout(game, ai, false).getGameCopier();
        final GameCopier sibling = GameSimulator.forRollout(game, ai, false).getGameCopier();
        Assert.assertSame(first.find(source).getFirstRemembered(), first.find(treasure));
        Assert.assertTrue(first.find(treasure).isToken());
        first.find(treasure).setTapped(true);
        Assert.assertTrue(first.find(treasure).isTapped());
        first.find(source).clearRemembered();
        Assert.assertFalse(first.find(source).hasRemembered());
        Assert.assertSame(sibling.find(source).getFirstRemembered(), sibling.find(treasure));
        Assert.assertFalse(sibling.find(treasure).isTapped());
        Assert.assertSame(source.getFirstRemembered(), treasure);
        Assert.assertFalse(treasure.isTapped());
    }

    @Test
    public void hiddenRedealLeavesKnownCardsAndOtherGamesInPlace() {
        final Game game = initAndCreateGame(false, 4);
        final Player ai = game.getPlayers().get(1);
        final Player opponent = game.getPlayers().get(0);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        final Card known = addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        fillLibrary(ai, 5);
        addCardToZone("Forest", opponent, ZoneType.Hand);
        for (final String name : List.of("Island", "Mountain", "Swamp", "Plains")) {
            addCardToZone(name, opponent, ZoneType.Library);
        }
        final List<String> original = handAndLibrary(opponent);
        final GameSimulator first = GameSimulator.forRollout(game, ai, false);
        final GameSimulator sibling = GameSimulator.forRollout(game, ai, false);
        HiddenInfoShuffler.shuffle(first.getSimulatedGameState(), first.getGameCopier(), ai, new Random(42));
        final List<String> shuffled = handAndLibrary(first.getGameCopier().find(opponent));
        Assert.assertNotEquals(shuffled.get(0), original.get(0));
        Assert.assertEquals(shuffled.stream().sorted().toList(), original.stream().sorted().toList());
        Assert.assertSame(first.getSimulatedAiPlayer().getCardsIn(ZoneType.Hand).get(0), first.getGameCopier().find(known));
        Assert.assertEquals(handAndLibrary(opponent), original);
        Assert.assertEquals(handAndLibrary(sibling.getGameCopier().find(opponent)), original);
        HiddenInfoShuffler.shuffle(sibling.getSimulatedGameState(), sibling.getGameCopier(), ai, new Random(42));
        Assert.assertEquals(handAndLibrary(sibling.getGameCopier().find(opponent)), shuffled);
    }

    private static List<String> handAndLibrary(final Player player) {
        return Stream.concat(player.getCardsIn(ZoneType.Hand).stream(), player.getCardsIn(ZoneType.Library).stream())
                .map(Card::getName).toList();
    }
}
