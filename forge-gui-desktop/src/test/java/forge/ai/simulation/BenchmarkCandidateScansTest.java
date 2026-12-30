package forge.ai.simulation;

import forge.ai.AiController;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class BenchmarkCandidateScansTest extends FlatMcTestBase {
    private void board() {
        setUpGame();
        at(PhaseType.MAIN2, ai);
        for (var p : game.getPlayers()) { fillLibrary(p, 20); }
        put("Llanowar Elves", opp, ZoneType.Battlefield);
        put("Serra Angel", opp, ZoneType.Battlefield).setTapped(true);
    }

    private SpellAbility ready(String name) {
        var card = put(name, ai, ZoneType.Battlefield);
        card.setSickness(false);
        var sa = card.getSpellAbilities().stream().filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow();
        sa.setActivatingPlayer(ai);
        Assert.assertTrue(sa.canPlay());
        return sa;
    }

    private List<?> collect(List<SpellAbility> input, List<SpellAbility> extras) throws Exception {
        var cfg = FlatMonteCarloPicker.Config.fromProfile(brain(), ai);
        cfg.maxCandidates = 2;
        cfg.extraCandidates = 1;
        var method = AiController.class.getDeclaredMethod("collectMainPlays", List.class,
                FlatMonteCarloPicker.Config.class, List.class);
        method.setAccessible(true);
        for (var sa : input) { sa.resetTargets(); }
        return (List<?>) method.invoke(brain(), new ArrayList<>(input), cfg, extras);
    }

    @Test
    public void workerDistinguishesLastApprovalFromUnvisitedSourceWithoutChangingTheDecision() throws Exception {
        board();
        var plays = new ArrayList<SpellAbility>();
        for (int i = 0; i < 4; i++) { plays.add(ready("Prodigal Sorcerer")); }
        var assassin = ready("Royal Assassin");
        plays.add(assassin);
        var original = MyRandom.getRandom();
        try {
            MyRandom.setRandom(new Random(77));
            // Initial combat forecasts consume random draws even with both observers disabled.
            collect(plays, new ArrayList<>());
            MyRandom.setRandom(new Random(77));
            long start = MyRandom.callCount();
            var baseline = collect(plays, new ArrayList<>());
            long draws = MyRandom.callCount() - start;
            var aims = plays.stream().map(sa -> sa.getTargets().toString()).toList();
            var next = MyRandom.getRandom().nextLong();
            MyRandom.setRandom(new Random(77));
            var activity = brain().observeBenchmarkSearch();
            activity.measureMainScans();
            start = MyRandom.callCount();
            var approved = collect(plays, new ArrayList<>());
            Assert.assertEquals(MyRandom.callCount() - start, draws);
            Assert.assertEquals(plays.stream().map(sa -> sa.getTargets().toString()).toList(), aims);
            Assert.assertEquals(approved, baseline);
            Assert.assertEquals(MyRandom.getRandom().nextLong(), next);
            Assert.assertEquals(approved, plays.subList(0, 4));
            Assert.assertEquals(activity.drainMainScans(), Map.of("entries", 1L, "earlyCap", 1L, "unvisited", 1L,
                    "belowWidth", 1L, "extrasSpace", 1L, "both", 1L));
            Assert.assertEquals(collect(plays.subList(0, 4), new ArrayList<>()), approved);
            Assert.assertEquals(activity.drainMainScans(), Map.of("entries", 1L, "exactCap", 1L));
            plays.add(0, plays.remove(4));
            Assert.assertSame(collect(plays, new ArrayList<>()).get(0), assassin);
            Assert.assertEquals(activity.drainMainScans(), Map.of("entries", 1L, "earlyCap", 1L,
                    "unvisited", 1L, "extrasSpace", 1L));
        } finally {
            MyRandom.setRandom(original);
        }
    }

    @Test
    public void discoveryAndRawWidthHaveIndependentCapacity() throws Exception {
        board();
        var activity = brain().observeBenchmarkSearch();
        activity.measureMainScans();
        var alchemist = ready("Thermo-Alchemist");
        var plays = new ArrayList<>(List.of(alchemist));
        for (int i = 0; i < 5; i++) { plays.add(ready("Prodigal Sorcerer")); }
        var extras = new ArrayList<SpellAbility>();
        Assert.assertEquals(collect(plays, extras).size(), 4);
        Assert.assertEquals(extras, List.of(alchemist));
        Assert.assertEquals(activity.drainMainScans(), Map.of("entries", 1L, "earlyCap", 1L,
                "unvisited", 1L, "belowWidth", 1L));
        Assert.assertTrue(collect(List.of(), new ArrayList<>()).isEmpty());
        Assert.assertEquals(collect(plays.subList(1, 3), new ArrayList<>()).size(), 2);
        Assert.assertEquals(activity.drainMainScans(), Map.of("entries", 2L, "empty", 1L, "exhausted", 1L));
        Assert.assertTrue(activity.drainMainScans().isEmpty());
    }
}
