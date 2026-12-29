package forge.ai.simulation;

import forge.ai.ComputerUtilAbility;
import forge.game.ability.AbilityFactory;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

public class FlatMonteCarloCandidateTest extends FlatMcTestBase {
    private List<SpellAbility> flashbacks() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        for (var player : game.getPlayers()) { fillLibrary(player, 20); }
        put("Island", 3, ai, ZoneType.Battlefield);
        Card mage = put("Snapcaster Mage", ai, ZoneType.Battlefield);
        Card think = put("Think Twice", ai, ZoneType.Graveyard);
        var grant = AbilityFactory.getAbility(mage.getSVar("TrigFlashback"), mage);
        grant.setActivatingPlayer(ai);
        grant.getTargets().add(think);
        AbilityUtils.resolve(grant);

        var spells = ComputerUtilAbility.getSpellAbilities(collection(think), ai);
        var options = ComputerUtilAbility.getOriginalAndAltCostAbilities(spells, ai).stream()
                .filter(SpellAbility::isFlashback).filter(SpellAbility::canPlay).toList();
        Assert.assertEquals(options.size(), 2);
        Assert.assertEquals(options.get(0).getDescription(), options.get(1).getDescription());
        return options;
    }

    @Test
    public void sameTextFlashbacksSpendDifferentManaAndKeepTheirOrder() {
        var options = flashbacks();
        var costs = options.stream().map(sa -> sa.getPayCosts().getTotalMana().getCMC()).sorted().toList();
        Assert.assertEquals(costs, List.of(2, 3));
        for (var option : options) {
            var copy = GameSimulator.forRollout(game, ai, false);
            Assert.assertTrue(copy.applySpellAbility(option));
            Assert.assertTrue(copy.getSimulatedGameState().findById(option.getHostCard().getId()).isInZone(ZoneType.Exile));
            Assert.assertEquals(copy.getSimulatedAiPlayer().getCardsIn(ZoneType.Battlefield).stream()
                    .filter(Card::isTapped).count(), (long) option.getPayCosts().getTotalMana().getCMC());
            Assert.assertTrue(option.getHostCard().isInZone(ZoneType.Graveyard));
        }
        for (int first : List.of(0, 1)) {
            var a = options.get(first);
            var b = options.get(1 - first);
            var repeat = a.copy(a.getHostCard(), ai, false, true);
            var distinct = FlatMonteCarloPicker.dedupePlays(List.of(a, repeat, b));
            Assert.assertEquals(distinct.size(), 2);
            Assert.assertSame(distinct.get(0), a);
            Assert.assertSame(distinct.get(1), b);
        }
    }

    @Test
    public void discoveryComparesBothCostsWithoutSpendingAnExtraSlotOnADuplicate() {
        var options = flashbacks();
        var cfg = new FlatMonteCarloPicker.Config();
        cfg.turnClock = FlatMonteCarloPicker.TurnClock.workload(1, 0);
        cfg.rolloutsPerCandidate = 1;
        cfg.pruning = false;
        cfg.extraCandidates = 1;
        cfg.targetVariants = 0;
        cfg.considerHolding = false;
        var first = options.get(0);
        var repeat = first.copy(first.getHostCard(), ai, false, true);
        var timing = PickerTiming.research();
        var result = FlatMonteCarloPicker.choose(ai, List.of(first), List.of(repeat, options.get(1)),
                cfg, null, FlatMonteCarloPicker.Mode.MAIN, timing);
        timing.finish(result);
        Assert.assertEquals(timing.evidence.candidates.intValue(), 2);
        var attempts = (List<?>) timing.evidence.snapshot().get("attempts");
        Assert.assertEquals(attempts.size(), 2);
        for (Object attempt : attempts) {
            Assert.assertEquals(((Map<?, ?>) attempt).get("scored"), Boolean.TRUE);
        }
    }
}
