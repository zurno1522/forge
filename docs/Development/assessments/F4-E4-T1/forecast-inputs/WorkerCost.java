package forge.ai;

import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

/** One serial, supervised worker between each pair of markers. No policy experiments. */
public class WorkerCost extends FlatMcTestBase {
    private static final ThreadMXBean CPU = Boolean.getBoolean("study.cpu")
            ? ManagementFactory.getThreadMXBean() : null;

    private record Result(boolean targeted, boolean repeated, boolean blocked, long next,
                          int lookups, int computed, int trials, long prediction) {}

    @Test
    public void pairedWorkers() throws Exception {
        if (CPU != null) {
            Assert.assertTrue(CPU.isCurrentThreadCpuTimeSupported() && CPU.isThreadCpuTimeEnabled(),
                    "callback CPU measurement unavailable");
        }
        boolean stock = Boolean.getBoolean("study.stock");
        for (var type : List.of(ComputerUtil.class, AiAttackController.class, AiBlockController.class,
                BenchmarkCombatTiming.class)) {
            boolean local = type.getProtectionDomain().getCodeSource().getLocation().equals(
                    WorkerCost.class.getProtectionDomain().getCodeSource().getLocation());
            Assert.assertEquals(local, !stock, type.getName());
        }
        Assert.assertTrue(BenchmarkCombatTiming.ENABLED);
        BenchmarkEvaluationBoundary.enableForDedicatedProcess();
        var saved = MyRandom.getRandom();
        try {
            for (int seed = -4; seed < 12; seed++) {
                for (int i = 0; i < 2; i++) {
                    boolean copy = ((seed + i) & 1) == 1;
                    for (int order = 0; order < 2; order++) {
                        position(stock, seed, copy, order);
                    }
                }
            }
        } finally {
            MyRandom.setRandom(saved);
            AiCache.clear();
        }
    }

    private void position(boolean stock, int seed, boolean copy, int order) throws Exception {
        boolean enabled = !stock && ((seed + order) & 1) == 1;
        var key = (stock ? "stock" : "study") + " " + seed + " " + (copy ? "COPY" : "MAIN") + " " + order;
        MyRandom.setRandom(new Random(72600L + seed));
        game = initAndCreateGame(false, 4);
        ai = game.getPlayers().get(1);
        opp = game.getPlayers().get(0);
        brain().setUseSimulation(null);
        at(PhaseType.MAIN1, ai);
        setTurn(5);
        for (var p : game.getPlayers()) { put("Forest", 12, p, ZoneType.Library); }
        ai.setLife(1, null);
        var archivist = put("Archivist", ai, ZoneType.Battlefield);
        archivist.setSickness(false);
        archivist.setTapped(true);
        var angel = put("Serra Angel", ai, ZoneType.Battlefield);
        angel.setSickness(false);
        var bear = put("Grizzly Bears", opp, ZoneType.Battlefield);
        bear.setSickness(false);
        var board = copy ? GameSimulator.forRollout(game, ai, false).getSimulatedGameState() : game;
        try {
            var player = board.getPlayer(ai.getId());
            var opponent = board.getPlayer(opp.getId());
            var threat = board.findById(bear.getId());
            var blocker = board.findById(angel.getId());
            var ability = Mockito.spy(board.findById(archivist.getId()).getSpellAbilities().stream()
                    .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
            ability.setActivatingPlayer(player);
            var observed = new AtomicReference<Result>();
            long[] duration = new long[2]; // published by the worker Future before the completion marker
            Mockito.doAnswer(invocation -> {
                long start = CPU == null ? 0 : System.nanoTime();
                long cpu = CPU == null ? 0 : CPU.getCurrentThreadCpuTime();
                try (var scope = enabled ? new ForecastStudy(board) : null) {
                    var first = AiAttackController.choosePreferredDefenderPlayer(player, true);
                    var second = AiAttackController.choosePreferredDefenderPlayer(player, true);
                    var combat = new Combat(opponent);
                    combat.addAttacker(threat, player);
                    new AiBlockController(player, false).assignBlockersForCombat(combat, null);
                    int lookups = 0, computed = 0, trials = 0;
                    long nanos = 0;
                    if (scope != null) {
                        Assert.assertTrue(scope.worker);
                        Assert.assertEquals(scope.copy, copy);
                        lookups = scope.lookups().values().stream().mapToInt(Integer::intValue).sum();
                        computed = scope.computations().values().stream().mapToInt(Integer::intValue).sum();
                        trials = scope.counts().blockerTrials();
                        nanos = scope.predictionNanos();
                    }
                    var result = new Result(first == opponent, second == first,
                            combat.getBlockers(threat).contains(blocker), MyRandom.getRandom().nextLong(),
                            lookups, computed, trials, nanos);
                    Assert.assertTrue(observed.compareAndSet(null, result), "repeated legality callback");
                }
                if (CPU != null) {
                    duration[0] = CPU.getCurrentThreadCpuTime() - cpu;
                    duration[1] = System.nanoTime() - start;
                    Assert.assertTrue(cpu >= 0 && duration[0] > 0);
                }
                return false;
            }).when(ability).canPlay();
            var choose = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList",
                    List.class, boolean.class, int.class);
            choose.setAccessible(true);
            AiCache.clear();
            System.out.println("WORKER_BEGIN " + key + " " + enabled);
            var controller = ((PlayerControllerAi) player.getController()).getAi();
            Assert.assertEquals(choose.invoke(controller, new ArrayList<>(List.of(ability)), false, 1), List.of());
            var r = observed.get();
            Assert.assertNotNull(r);
            Assert.assertTrue(r.targeted && r.repeated && r.blocked, r.toString());
            System.out.printf("WORKER_END %s %d %d %d %d %d%s%n",
                    key, r.next, r.lookups, r.computed, r.trials, r.prediction,
                    CPU == null ? "" : " " + duration[0] + " " + duration[1]);
        } finally {
            if (copy) { board.closeEventObservations(); }
            game.closeEventObservations();
        }
    }
}
