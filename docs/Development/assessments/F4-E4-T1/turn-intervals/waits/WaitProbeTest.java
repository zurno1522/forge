package forge.view;

import forge.ai.AiController;
import forge.ai.simulation.FlatMcTestBase;
import forge.ai.simulation.GameSimulator;
import forge.game.event.GameEventTurnBegan;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerView;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class WaitProbeTest extends FlatMcTestBase {
    private static final Path ROOT = Path.of(System.getProperty("study.dir"));

    @Test
    public void repeatedNativeEvaluationsKeepInterruptedGetSeparateFromCancellation() throws Exception {
        setUpGame();
        brain().setFlatMonteCarloOverride(false);
        for (var player : game.getPlayers()) { put("Forest", 3, player, ZoneType.Library); }
        at(PhaseType.MAIN1, ai);
        var copy = GameSimulator.forRollout(game, ai, false).getSimulatedGameState();
        var card = put("Archivist", ai, ZoneType.Battlefield);
        var ability = Mockito.spy(card.getSpellAbilities().stream()
                .filter(SpellAbility::isActivatedAbility).findFirst().orElseThrow());
        ability.setActivatingPlayer(ai);
        var method = AiController.class.getDeclaredMethod("chooseSpellAbilitiesToPlayFromList",
                List.class, boolean.class, int.class);
        method.setAccessible(true);
        var caller = Thread.currentThread();
        var cancelled = new CountDownLatch(1);
        var seats = Map.of(ai.getId(), 2);
        var dir = Files.createDirectory(ROOT.resolve("repeated"));
        try (var progress = new CommanderBenchmarkProgress(dir.resolve("result"), "fixed", "test", Map.of(), true);
             var capture = new TurnCapture(game, progress, seats, 16)) {
            long start = System.nanoTime();
            progress.start(start);
            progress.turn(new GameEventTurnBegan(PlayerView.get(ai), 1), seats);
            at(PhaseType.MAIN1, ai);
            Assert.assertNull(TurnCapture.evaluation(game, ai));
            TurnCapture.enter(game, "priority", ai);
            Assert.assertNull(TurnCapture.evaluation(copy, ai));
            Assert.assertNull(CompletableFuture.supplyAsync(() -> TurnCapture.evaluation(game, ai))
                    .get(5, TimeUnit.SECONDS));
            Mockito.doReturn(false).when(ability).canPlay();
            Assert.assertEquals(method.invoke(brain(), new ArrayList<>(List.of(ability)), false, 1), List.of());
            Mockito.doAnswer(invocation -> {
                Assert.assertNotSame(Thread.currentThread(), caller);
                caller.interrupt();
                try { new CountDownLatch(1).await(5, TimeUnit.SECONDS); }
                catch (InterruptedException e) { cancelled.countDown(); }
                return false;
            }).when(ability).canPlay();
            Assert.assertEquals(method.invoke(brain(), new ArrayList<>(List.of(ability)), false, 1), List.of());
            Assert.assertEquals(cancelled.getCount(), 0L);
            TurnCapture.leave(game, "priority", true);
            progress.finish(System.nanoTime() - start);
            capture.write(dir.resolve("edges.txt"));
            var lines = Files.readAllLines(dir.resolve("waits.txt"));
            Assert.assertEquals(lines.size(), 4);
            Assert.assertTrue(lines.get(1).endsWith(" 2 2"));
            var first = lines.get(2).split(" ");
            var second = lines.get(3).split(" ");
            Assert.assertNotEquals(first[1], second[1]);
            Assert.assertEquals(first[6], "RETURNED");
            Assert.assertEquals(first[7], "-1");
            Assert.assertEquals(second[6], "INTERRUPTED");
            Assert.assertTrue(Long.parseLong(second[5]) <= Long.parseLong(second[7]));
            Assert.assertTrue(Long.parseLong(second[7]) <= Long.parseLong(second[11]));
            Assert.assertTrue(Long.parseLong(second[11]) <= Long.parseLong(second[8]));
        } finally {
            copy.closeEventObservations();
            game.closeEventObservations();
        }
    }

    @Test
    public void refuseWorkerStillAliveAfterJoinOrMissingReturn() throws Exception {
        for (var outcome : List.of("TIMED_OUT", "RETURNED")) {
            var waits = new WaitCapture();
            waits.open(1, 4, 2);
            var e = waits.begin(System.nanoTime(), 2);
            e.launch(30);
            e.workerStart();
            e.waitStart();
            e.waitEnd(outcome);
            if (outcome.equals("TIMED_OUT")) {
                e.cancelStart();
                e.cancelEnd(true, true);
                e.workerEnd(1); // even a late result cannot repair the published window
            }
            waits.close();
            var file = ROOT.resolve(outcome);
            Assert.expectThrows(IllegalStateException.class, () -> waits.write(file, "test"));
            Assert.assertFalse(Files.exists(file));
        }
    }
}
