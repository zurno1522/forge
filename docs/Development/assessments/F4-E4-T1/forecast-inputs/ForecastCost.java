package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.deck.Deck;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ForecastCost extends FlatMcTestBase {
    @Test
    public void pairedPositions() throws Exception {
        boolean stock = Boolean.getBoolean("study.stock");
        for (var type : List.of(ComputerUtil.class, AiAttackController.class, AiBlockController.class,
                BenchmarkCombatTiming.class)) {
            boolean changed = type.getProtectionDomain().getCodeSource().getLocation().equals(
                    ForecastCost.class.getProtectionDomain().getCodeSource().getLocation());
            Assert.assertEquals(changed, !stock, type.getName());
        }
        Random saved = MyRandom.getRandom();
        try {
            for (int seed = -6; seed < 12; seed++) {
                for (int life : List.of(2, 20)) {
                    for (int order = 0; order < 2; order++) {
                        boolean enabled = !stock && ((seed + order) & 1) == 1;
                        position(seed, life, order, enabled);
                    }
                }
            }
        } finally {
            AiCache.clear();
            MyRandom.setRandom(saved);
        }
    }

    private void position(int seed, int life, int order, boolean enabled) {
        AiCache.clear();
        MyRandom.setRandom(new Random(29100L + seed));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        setTurn(5);
        at(PhaseType.MAIN1, ai);
        brain().setUseSimulation(null);
        ((PlayerControllerAi) ai.getController()).setupAutoProfile(new Deck("Control"));
        ai.setLife(life, null);
        for (var player : game.getPlayers()) {
            put("Forest", 12, player, ZoneType.Library);
        }
        List<Card> choices = new ArrayList<>();
        for (String name : List.of("Rumbling Baloth", "Centaur Courser", "Grizzly Bears")) {
            choices.add(put(name, ai, ZoneType.Battlefield));
        }
        choices.forEach(c -> c.setSickness(false));
        var threat = put("Rumbling Baloth", opp, ZoneType.Battlefield);
        threat.setSickness(false);
        put("Grizzly Bears", game.getPlayers().get(2), ZoneType.Battlefield).setSickness(false);
        int requests = 0, visits = 0;
        List<Card> free;
        long start = System.nanoTime();
        try (var scope = enabled ? new ForecastStudy(game) : null) {
            free = new AiAttackController(ai).notNeededAsBlockers(List.of(), new ArrayList<>(choices));
            if (scope != null) {
                var counts = scope.counts();
                requests = counts.requests();
                visits = counts.visits();
            }
        }
        long nanos = System.nanoTime() - start;
        long next = MyRandom.getRandom().nextLong();
        Combat combat = new Combat(opp);
        combat.addAttacker(threat, ai);
        new AiBlockController(ai, false).assignBlockersForCombat(combat, new forge.game.card.CardCollection(free));
        var blocks = combat.getBlockers(threat);
        int freeBits = 0, blockBits = 0;
        for (int i = 0; i < choices.size(); i++) {
            if (free.contains(choices.get(i))) { freeBits |= 1 << i; }
            if (blocks.contains(choices.get(i))) { blockBits |= 1 << i; }
        }
        Assert.assertEquals(freeBits & blockBits, 0);
        if (seed >= 0) {
            System.out.printf("COST %d %d %d %d %d %d %d %d %d %d%n", seed, life, order,
                    enabled ? 1 : 0, freeBits, blockBits, next, requests, visits, nanos);
        }
        game.closeEventObservations();
    }
}
