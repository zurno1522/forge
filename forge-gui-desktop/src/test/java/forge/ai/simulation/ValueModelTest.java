package forge.ai.simulation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.testng.Assert;
import org.testng.annotations.Test;

import forge.ai.LobbyPlayerAi;
import forge.ai.simulation.FlatMonteCarloPicker.Config;
import forge.ai.simulation.FlatMonteCarloPicker.Mode;
import forge.ai.simulation.FlatMonteCarloPicker.Result;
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
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.util.MyRandom;

/**
 * Module tests for {@link ValueModel} and its integration inside {@link FlatMonteCarloPicker} (F5-E2-T1):
 * exact GBDT softmax & blend math, strict JSON/schema validation, resilient fallback on unsupported
 * games or corrupt files, zero-weight baseline parity, and live 4-player Commander search steering.
 */
public class ValueModelTest extends FlatMcTestBase {
    private static String featureNamesJson() {
        return ValueStateFeatures.FEATURE_NAMES.stream()
                .map(n -> "\"" + n + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static String modelJson(final String blendMode, final double blendWeight, final double temperature,
                                    final int splitFeature, final double threshold, final double lowVal, final double highVal) {
        return "{"
                + "\"schemaVersion\":\"VALUE_GBDT_V1\","
                + "\"featureContract\":\"VALUE_STATE_V1\","
                + "\"featureNames\":" + featureNamesJson() + ","
                + "\"numClasses\":4,"
                + "\"temperature\":" + temperature + ","
                + "\"blendMode\":\"" + blendMode + "\","
                + "\"blendWeight\":" + blendWeight + ","
                + "\"baseScores\":[0.0,0.0,0.0,0.0],"
                + "\"trees\":[{"
                + "\"classIndex\":0,"
                + "\"feature\":[" + splitFeature + ",-1,-1],"
                + "\"threshold\":[" + threshold + ",0.0,0.0],"
                + "\"left\":[1,-1,-1],"
                + "\"right\":[2,-1,-1],"
                + "\"value\":[0.0," + lowVal + "," + highVal + "]"
                + "}]}";
    }

    private Game createFourPlayerCommanderGame() {
        final List<RegisteredPlayer> regs = new ArrayList<>();
        final String[] cmds = {
            "The Thirteenth Doctor",
            "Atarka, World Render",
            "Emmara, Soul of the Accord",
            "Y'shtola, Night's Blessed"
        };
        final PaperCard forest = FModel.getMagicDb().getCommonCards().getUniqueByName("Forest");
        for (int i = 0; i < 4; i++) {
            final Deck deck = new Deck("Test " + i);
            deck.getOrCreate(forge.deck.DeckSection.Commander)
                    .add(FModel.getMagicDb().getCommonCards().getUniqueByName(cmds[i]), 1);
            deck.getMain().add(forest, 99);
            final LobbyPlayerAi pilot = new LobbyPlayerAi("Seat " + (i + 1), null);
            pilot.setAiProfile("Default");
            regs.add(RegisteredPlayer.forCommander(deck).setPlayer(pilot));
        }
        final GameRules rules = new GameRules(GameType.Commander);
        rules.setAppliedVariants(EnumSet.of(GameType.Commander));
        final Match match = new Match(rules, regs, "ValueModelTest");
        final Game g = match.createGame();
        g.setNoGUIUser();
        for (final Player p : g.getRegisteredPlayers()) {
            p.initVariantsZones(p.getRegisteredPlayer());
            for (int k = 0; k < 12; k++) {
                p.getZone(ZoneType.Library).add(CardFactory.getCard(forest, p, g));
            }
        }
        g.getPhaseHandler().devModeSet(PhaseType.MAIN2, g.getRegisteredPlayers().get(0));
        return g;
    }

    private Card addCard(final Game g, final String name, final Player owner, final ZoneType zone) {
        final PaperCard pc = FModel.getMagicDb().getCommonCards().getUniqueByName(name);
        final Card card = CardFactory.getCard(pc, owner, g);
        owner.getZone(zone).add(card);
        return card;
    }

    @Test
    public void softmaxTemperatureAndBlendModesMatchExactFormulas() {
        final int powerIdx = ValueStateFeatures.FEATURE_NAMES.indexOf("s0_creature_power_sum");
        final ValueModel probModel = ValueModel.parseJson(
                modelJson("PROB_CENTERED", 1000.0, 2.0, powerIdx, 3.0, -1.0, 2.0));
        final double[] low = new double[ValueStateFeatures.FEATURE_COUNT];
        low[powerIdx] = 2.0;
        final double[] high = new double[ValueStateFeatures.FEATURE_COUNT];
        high[powerIdx] = 5.0;

        // High branch: logits = [2.0/2.0 = 1.0, 0, 0, 0] -> p0 = exp(1)/(exp(1)+3)
        final double expectedHighP0 = Math.exp(1.0) / (Math.exp(1.0) + 3.0);
        final double[] probsHigh = probModel.predictProbabilities(high);
        Assert.assertEquals(probsHigh[0], expectedHighP0, 1e-12);
        Assert.assertEquals(probsHigh[0] + probsHigh[1] + probsHigh[2] + probsHigh[3], 1.0, 1e-12);
        Assert.assertEquals(probModel.deltaFromProbabilities(probsHigh),
                Math.round(1000.0 * (expectedHighP0 - 0.25)));

        // Low branch: logits = [-0.5, 0, 0, 0] -> p0 < 0.25 -> negative delta
        final double[] probsLow = probModel.predictProbabilities(low);
        Assert.assertTrue(probsLow[0] < 0.25);
        Assert.assertTrue(probModel.deltaFromProbabilities(probsLow) < 0L);

        // LOGIT_CENTERED mode
        final ValueModel logitModel = ValueModel.parseJson(
                modelJson("LOGIT_CENTERED", 200.0, 1.0, powerIdx, 3.0, 0.0, 1.5));
        final double[] pLogit = logitModel.predictProbabilities(high);
        final double expectedDelta = Math.round(200.0 * (Math.log(pLogit[0] / (1.0 - pLogit[0]))
                - Math.log(0.25 / 0.75)));
        Assert.assertEquals(logitModel.deltaFromProbabilities(pLogit), (long) expectedDelta);
    }

    @Test
    public void strictLoaderRejectsCorruptOrMismatchedModelsAndTryLoadFallsBack() throws Exception {
        final String valid = modelJson("PROB_CENTERED", 100.0, 1.0, 0, 1.0, 0.0, 0.5);
        // Wrong schema version
        Assert.expectThrows(IllegalArgumentException.class,
                () -> ValueModel.parseJson(valid.replace("VALUE_GBDT_V1", "VALUE_GBDT_V9")));
        // Wrong feature contract
        Assert.expectThrows(IllegalArgumentException.class,
                () -> ValueModel.parseJson(valid.replace("VALUE_STATE_V1", "VALUE_STATE_V2")));
        // Wrong feature name
        Assert.expectThrows(IllegalArgumentException.class,
                () -> ValueModel.parseJson(valid.replace("turn_number", "wrong_feature")));
        // Non-positive temperature
        Assert.expectThrows(IllegalArgumentException.class,
                () -> ValueModel.parseJson(modelJson("PROB_CENTERED", 100.0, 0.0, 0, 1.0, 0.0, 0.5)));
        // Duplicate JSON key
        Assert.expectThrows(IllegalArgumentException.class,
                () -> ValueModel.parseJson(valid.replace("\"numClasses\":4,", "\"numClasses\":4,\"numClasses\":4,")));
        // Cyclic tree
        final String cyclic = valid.replace("\"left\":[1,-1,-1]", "\"left\":[0,-1,-1]");
        Assert.expectThrows(IllegalArgumentException.class, () -> ValueModel.parseJson(cyclic));

        // tryLoad returns null for missing or corrupt files instead of throwing.
        final Path missing = Files.createTempDirectory("valuemodel-test").resolve("missing.json");
        Assert.assertNull(ValueModel.tryLoad(missing));
        Files.writeString(missing, "{corrupt json");
        Assert.assertNull(ValueModel.tryLoad(missing));
    }

    @Test
    public void unsupportedTwoPlayerGameFallsBackToZeroAndIncrementsUnsupportedCounter() {
        setUpGame();
        final ValueModel model = ValueModel.parseJson(
                modelJson("PROB_CENTERED", 500.0, 1.0, 0, 1.0, -1.0, 1.0));
        Assert.assertEquals(model.scoreDelta(game, ai), 0L);
        Assert.assertEquals(model.fallbackUnsupported(), 1L);
        Assert.assertEquals(model.evaluations(), 0L);
        Assert.assertEquals(model.fallbackErrors(), 0L);
    }

    @Test(timeOut = 240_000)
    public void zeroBlendWeightMatchesFrozenBaselineAndPositiveWeightSteersCommanderDecision() {
        final int nonlandPermIdx = ValueStateFeatures.FEATURE_NAMES.indexOf("s0_nonland_permanents");
        final int creatureCountIdx = ValueStateFeatures.FEATURE_NAMES.indexOf("s0_creature_count");
        final ValueModel zeroModel = ValueModel.parseJson(
                modelJson("PROB_CENTERED", 0.0, 1.0, nonlandPermIdx, 0.5, -2.0, 2.0));
        // Strongly reward putting a creature on board (Grizzly Bears) over mana rock (Arcane Signet):
        // split on s0_creature_count <= 0.5 -> low (-3.0) when no creature, high (+3.0) when creature played.
        final ValueModel steerModel = ValueModel.parseJson(
                modelJson("PROB_CENTERED", 4000.0, 1.0, creatureCountIdx, 0.5, -3.0, 3.0));

        final List<String> baselineChoice = new ArrayList<>();
        final List<Long> nextDraws = new ArrayList<>();
        for (final ValueModel candidateModel : new ValueModel[] {null, zeroModel, steerModel}) {
            final Game g = createFourPlayerCommanderGame();
            final Player p0 = g.getRegisteredPlayers().get(0);
            for (int i = 0; i < 4; i++) {
                addCard(g, "Forest", p0, ZoneType.Battlefield);
            }
            final SpellAbility signet = addCard(g, "Arcane Signet", p0, ZoneType.Hand).getFirstSpellAbility();
            signet.setActivatingPlayer(p0);
            final SpellAbility bears = addCard(g, "Grizzly Bears", p0, ZoneType.Hand).getFirstSpellAbility();
            bears.setActivatingPlayer(p0);

            final Config cfg = new Config();
            cfg.budgetNanos = TimeUnit.SECONDS.toNanos(15);
            cfg.rolloutsPerCandidate = 2;
            cfg.pruning = false;
            cfg.scaleToDevice = false;
            cfg.opponentLookaheadPercent = 0;
            cfg.targetVariants = 0;
            cfg.considerHolding = false;
            cfg.maxPlayoutPlays = 0;
            cfg.adaptivePlayout = false;
            cfg.valueModel = candidateModel;
            cfg.guardRollouts();

            final Random saved = MyRandom.getRandom();
            try {
                MyRandom.setRandom(new Random(4242L));
                final Result res = FlatMonteCarloPicker.choose(
                        p0, List.of(signet, bears), List.of(), cfg, null, Mode.MAIN, null);
                baselineChoice.add(res.choice.getHostCard().getName() + ":" + res.reason);
                nextDraws.add(MyRandom.getRandom().nextLong());
            } finally {
                MyRandom.setRandom(saved);
            }
        }

        // Null model and weight=0.0 model must match choice, reason, and live MyRandom draw identically.
        Assert.assertEquals(baselineChoice.get(1), baselineChoice.get(0),
                "blendWeight=0.0 must reproduce frozen baseline identically");
        Assert.assertEquals(nextDraws.get(1), nextDraws.get(0),
                "blendWeight=0.0 must not alter MyRandom stream");
        Assert.assertEquals(zeroModel.evaluations(), 0L);

        // Positive steering model must evaluate real copied Commander states and flip Arcane Signet -> Grizzly Bears.
        Assert.assertEquals(baselineChoice.get(0), "Arcane Signet:kept-heuristic",
                "Expected Arcane Signet baseline, got " + baselineChoice.get(0));
        Assert.assertEquals(baselineChoice.get(2), "Grizzly Bears:override",
                "Loaded ValueModel must steer FlatMonteCarloPicker to Grizzly Bears");
        Assert.assertEquals(nextDraws.get(2), nextDraws.get(0),
                "Loaded ValueModel evaluation must not advance live MyRandom stream");
        Assert.assertTrue(steerModel.evaluations() >= 4L,
                "Expected >= 4 real rollout leaf evaluations, got " + steerModel.evaluations());
        Assert.assertEquals(steerModel.fallbackUnsupported(), 0L);
        Assert.assertEquals(steerModel.fallbackErrors(), 0L);
    }
}
