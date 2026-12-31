package forge.ai.simulation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.testng.Assert;
import org.testng.annotations.Test;

import forge.ai.LobbyPlayerAi;
import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.Card;
import forge.game.card.CardFactory;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.zone.ZoneType;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.util.MyRandom;

/**
 * Module tests for {@link ValueStateFeatures} (F2-E1-T9 / F5-E1-T1):
 * feature contract invariants, strict hidden-information isolation, clockwise seat rotation,
 * commander/exile-playable sensitivity, and live RNG invariance.
 */
public class ValueStateFeaturesTest extends FlatMcTestBase {
    private static int idx(final String name) {
        final int index = ValueStateFeatures.FEATURE_NAMES.indexOf(name);
        Assert.assertTrue(index >= 0, "Missing feature name: " + name);
        return index;
    }

    private Deck commanderDeck(final String... commanderNames) {
        final Deck deck = new Deck("Test Commander");
        for (final String name : commanderNames) {
            final PaperCard cmd = FModel.getMagicDb().getCommonCards().getUniqueByName(name);
            Assert.assertNotNull(cmd, "Missing commander card: " + name);
            deck.getOrCreate(forge.deck.DeckSection.Commander).add(cmd, 1);
        }
        final PaperCard forest = FModel.getMagicDb().getCommonCards().getUniqueByName("Forest");
        deck.getMain().add(forest, 99 - commanderNames.length + 1);
        return deck;
    }

    private Game createFourPlayerCommanderGame() {
        final List<RegisteredPlayer> regs = new ArrayList<>();
        final Deck[] decks = {
            commanderDeck("The Thirteenth Doctor", "Yasmin Khan"),
            commanderDeck("Atarka, World Render"),
            commanderDeck("Emmara, Soul of the Accord"),
            commanderDeck("Y'shtola, Night's Blessed")
        };
        for (int i = 0; i < 4; i++) {
            final LobbyPlayerAi pilot = new LobbyPlayerAi("Seat " + (i + 1), null);
            pilot.setAiProfile("Default");
            regs.add(RegisteredPlayer.forCommander(decks[i]).setPlayer(pilot));
        }
        final GameRules rules = new GameRules(GameType.Commander);
        rules.setAppliedVariants(EnumSet.of(GameType.Commander));
        final Match match = new Match(rules, regs, "ValueStateFeaturesTest");
        final Game g = match.createGame();
        g.setNoGUIUser();
        for (final Player p : g.getRegisteredPlayers()) {
            p.initVariantsZones(p.getRegisteredPlayer());
        }
        g.getPhaseHandler().devModeSet(PhaseType.MAIN2, g.getRegisteredPlayers().get(0));
        return g;
    }

    private Card addCard(final Game g, final String name, final Player owner, final ZoneType zone) {
        final PaperCard pc = FModel.getMagicDb().getCommonCards().getUniqueByName(name);
        Assert.assertNotNull(pc, "Missing card: " + name);
        final Card card = CardFactory.getCard(pc, owner, g);
        owner.getZone(zone).add(card);
        return card;
    }

    @Test
    public void contractSchemaHas72UniqueNamesAndRejectsNonFourPlayerCommander() {
        Assert.assertEquals(ValueStateFeatures.FEATURE_COUNT, 72);
        Assert.assertEquals(ValueStateFeatures.FEATURE_NAMES.size(), 72);
        Assert.assertEquals(new HashSet<>(ValueStateFeatures.FEATURE_NAMES).size(), 72);

        // Two-player Constructed game from FlatMcTestBase must be rejected cleanly.
        setUpGame();
        Assert.assertFalse(ValueStateFeatures.isSupported(game, ai));
        Assert.assertNull(ValueStateFeatures.extract(game, ai));
    }

    @Test
    public void hiddenOpponentHandsLibrariesAndFaceDownExileNeverLeakIntoObserverFeatures() {
        final Game g1 = createFourPlayerCommanderGame();
        final Game g2 = createFourPlayerCommanderGame();
        final Player p1a = g1.getRegisteredPlayers().get(0);
        final Player p1b = g2.getRegisteredPlayers().get(0);

        // Give observer identical public board and private hand in both games.
        for (final Game g : List.of(g1, g2)) {
            final Player obs = g.getRegisteredPlayers().get(0);
            addCard(g, "Forest", obs, ZoneType.Battlefield);
            addCard(g, "Lightning Bolt", obs, ZoneType.Hand);
            addCard(g, "Grizzly Bears", obs, ZoneType.Hand);
        }

        // Populate opponents' hidden hands (same count, totally different cards) and libraries.
        addCard(g1, "Emrakul, the Aeons Torn", g1.getRegisteredPlayers().get(1), ZoneType.Hand);
        addCard(g1, "Sol Ring", g1.getRegisteredPlayers().get(1), ZoneType.Hand);
        addCard(g2, "Plains", g2.getRegisteredPlayers().get(1), ZoneType.Hand);
        addCard(g2, "Island", g2.getRegisteredPlayers().get(1), ZoneType.Hand);

        addCard(g1, "Craw Wurm", g1.getRegisteredPlayers().get(0), ZoneType.Library);
        addCard(g2, "Plains", g2.getRegisteredPlayers().get(0), ZoneType.Library);
        addCard(g1, "Emrakul, the Aeons Torn", g1.getRegisteredPlayers().get(2), ZoneType.Library);
        addCard(g2, "Forest", g2.getRegisteredPlayers().get(2), ZoneType.Library);

        // Put a hidden face-down foretold card in opponent's exile in g1 only (must stay invisible to observer).
        final Player opp1 = g1.getRegisteredPlayers().get(1);
        final Card oppForetold = addCard(g1, "The Foretold Soldier", opp1, ZoneType.Exile);
        oppForetold.turnFaceDown(true);
        oppForetold.setForetold(true);
        oppForetold.addMayLookFaceDownExile(opp1);

        final Random saved = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(999L));
            final double[] f1 = ValueStateFeatures.extract(g1, p1a);
            final long drawAfter1 = MyRandom.getRandom().nextLong();

            MyRandom.setRandom(new Random(999L));
            final double[] f2 = ValueStateFeatures.extract(g2, p1b);
            final long drawAfter2 = MyRandom.getRandom().nextLong();

            Assert.assertNotNull(f1);
            Assert.assertNotNull(f2);
            Assert.assertTrue(Arrays.equals(f1, f2),
                    "Opponent hidden hands, libraries, and face-down exile must not alter observer features");
            Assert.assertEquals(drawAfter1, drawAfter2, "Feature extraction must not advance MyRandom");
            // Opponent hand size (public count = 2) is visible at s1_hand_size.
            Assert.assertEquals(f1[idx("s1_hand_size")], 2.0);
        } finally {
            MyRandom.setRandom(saved);
        }
    }

    @Test
    public void featuresCaptureOwnExilePlayableCommandersEvasionAndClockwiseRotation() {
        final Game g = createFourPlayerCommanderGame();
        final var players = g.getRegisteredPlayers();
        final Player p0 = players.get(0);
        final Player p1 = players.get(1);
        final Player p2 = players.get(2);

        addCard(g, "Forest", p0, ZoneType.Battlefield);
        addCard(g, "Mountain", p0, ZoneType.Battlefield);
        addCard(g, "Lightning Bolt", p0, ZoneType.Hand);
        addCard(g, "Craw Wurm", p0, ZoneType.Hand);

        // Move one of p0's two partner commanders to the battlefield.
        final Card doctor = p0.getCommanders().get(0);
        g.getAction().moveToPlay(doctor, null, null);

        // Foretold card entered on a prior turn is visible and playable by observer.
        final Card foretold = addCard(g, "The Foretold Soldier", p0, ZoneType.Exile);
        foretold.turnFaceDown(true);
        foretold.setForetold(true);
        foretold.addMayLookFaceDownExile(p0);
        foretold.setTurnInZone(g.getPhaseHandler().getTurn() - 1);

        // Give p1 a flying 3/3 (Mantis Rider) and deal 7 commander damage to p0.
        addCard(g, "Mantis Rider", p1, ZoneType.Battlefield);
        p0.setLife(33, null);
        p0.addCommanderDamage(p1.getCommanders().get(0), 7);
        p2.setLife(25, null);

        final double[] fromP0 = ValueStateFeatures.extract(g, p0);
        Assert.assertNotNull(fromP0);
        Assert.assertEquals(fromP0[idx("is_own_turn")], 1.0);
        Assert.assertEquals(fromP0[idx("active_seat_offset")], 0.0);
        Assert.assertEquals(fromP0[idx("phase_code")], 3.0);
        Assert.assertEquals(fromP0[idx("own_hand_nonland_count")], 2.0);
        Assert.assertEquals(fromP0[idx("own_hand_instants_flash")], 1.0);
        Assert.assertEquals(fromP0[idx("own_hand_castable_now")], 1.0);
        Assert.assertEquals(fromP0[idx("own_exile_visible_count")], 1.0);
        Assert.assertEquals(fromP0[idx("own_exile_playable_count")], 1.0);
        Assert.assertEquals(fromP0[idx("s0_life")], 33.0);
        Assert.assertEquals(fromP0[idx("s0_max_cmd_dmg_taken")], 7.0);
        Assert.assertEquals(fromP0[idx("s0_commanders_in_play")], 1.0);
        Assert.assertEquals(fromP0[idx("s1_evasion_power_sum")], 3.0);
        Assert.assertEquals(fromP0[idx("s2_life")], 25.0);

        // From p1's clockwise perspective, p0 is at relative seat 3 and p2 is at relative seat 1.
        final double[] fromP1 = ValueStateFeatures.extract(g, p1);
        Assert.assertNotNull(fromP1);
        Assert.assertEquals(fromP1[idx("is_own_turn")], 0.0);
        Assert.assertEquals(fromP1[idx("active_seat_offset")], 3.0);
        Assert.assertEquals(fromP1[idx("s0_evasion_power_sum")], 3.0);
        Assert.assertEquals(fromP1[idx("s1_life")], 25.0);
        Assert.assertEquals(fromP1[idx("s3_life")], 33.0);
        Assert.assertEquals(fromP1[idx("s3_commanders_in_play")], 1.0);
        Assert.assertEquals(fromP1[idx("own_exile_playable_count")], 0.0);
    }

    @Test
    public void castCommanderAcrossZoneChangesAndGameCopyCountsAsInPlay() {
        final Game g = createFourPlayerCommanderGame();
        final Player p0 = g.getRegisteredPlayers().get(0);
        final Player p3 = g.getRegisteredPlayers().get(3);

        // Simulate real casting (Command -> Stack -> Battlefield), which creates a new Card instance
        // distinct from the pre-cast reference stored in Player.getCommanders().
        final Card origDoctor = p0.getCommanders().get(0);
        final Card origYasmin = p0.getCommanders().get(1);
        final Card origYshtola = p3.getCommanders().get(0);

        final Card docStack = g.getAction().moveToStack(origDoctor, null);
        final Card docPlay = g.getAction().moveToPlay(docStack, null, null);
        Assert.assertNotSame(docPlay, origDoctor, "Real cast path should create a new Card instance");

        final Card yasStack = g.getAction().moveToStack(origYasmin, null);
        g.getAction().moveToPlay(yasStack, null, null);

        final Card yshStack = g.getAction().moveToStack(origYshtola, null);
        g.getAction().moveToPlay(yshStack, null, null);

        final double[] live = ValueStateFeatures.extract(g, p0);
        Assert.assertNotNull(live);
        Assert.assertEquals(live[idx("s0_commanders_in_play")], 2.0,
                "Both cast partner commanders must be counted on the battlefield");
        Assert.assertEquals(live[idx("s3_commanders_in_play")], 1.0,
                "Opponent cast commander must be counted on the battlefield");

        // Verify GameCopier simulation copies preserve live commander counts identically.
        final GameCopier copier = new GameCopier(g);
        final Game simGame = copier.makeCopy();
        final Player simP0 = (Player) copier.find(p0);
        final double[] copied = ValueStateFeatures.extract(simGame, simP0);
        Assert.assertNotNull(copied);
        Assert.assertEquals(copied[idx("s0_commanders_in_play")], 2.0);
        Assert.assertEquals(copied[idx("s3_commanders_in_play")], 1.0);

        // Removing one commander back to command zone decrements count cleanly.
        g.getAction().moveTo(ZoneType.Command, docPlay, null, null);
        final double[] afterBounce = ValueStateFeatures.extract(g, p0);
        Assert.assertEquals(afterBounce[idx("s0_commanders_in_play")], 1.0);
    }
}
