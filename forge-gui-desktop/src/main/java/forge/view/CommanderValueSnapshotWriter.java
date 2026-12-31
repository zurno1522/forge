package forge.view;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import forge.ai.simulation.ValueStateFeatures;
import forge.game.Game;
import forge.game.event.GameEventTurnPhase;
import forge.game.phase.PhaseType;
import forge.game.player.Player;

/**
 * Opt-in {@code MAIN2} {@code VALUE_STATE_V2} snapshot writer for Commander benchmark runs (F2-E1-T9 / F2-E1-T10).
 *
 * <p>Disabled unless {@code -Dforge.benchmark.valueSnapshots=true} is set. Writes one compact JSONL
 * record per alive seat on each turn's {@link PhaseType#MAIN2} entry using {@link ValueStateFeatures}
 * directly. Offline training joins game winners strictly from verified parent receipts.
 */
final class CommanderValueSnapshotWriter implements Closeable {
    private final BufferedWriter out;
    private final String planDigest;
    private final String slotId;
    private final long seed;
    private int lastRecordedTurn = -1;
    private int lastRecordedActiveSeat = -1;

    CommanderValueSnapshotWriter(final Path childOutput, final String planDigest, final String slotId,
                                 final long seed, final boolean enabled) throws IOException {
        this.planDigest = planDigest;
        this.slotId = slotId;
        this.seed = seed;
        this.out = enabled
                ? Files.newBufferedWriter(childOutput.resolveSibling("value-snapshots.jsonl"),
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                : null;
    }

    static boolean configured() {
        return "true".equals(System.getProperty("forge.benchmark.valueSnapshots"));
    }

    void onPhase(final Game game, final GameEventTurnPhase event, final Map<Long, Integer> playerSeats) {
        if (out == null || event.phase() != PhaseType.MAIN2) {
            return;
        }
        final int turn = game.getPhaseHandler().getTurn();
        final Player active = game.getPhaseHandler().getPlayerTurn();
        final Integer activeSeat = active == null ? null : playerSeats.get(active.getId());
        if (activeSeat == null || (turn == lastRecordedTurn && activeSeat == lastRecordedActiveSeat)) {
            return;
        }
        lastRecordedTurn = turn;
        lastRecordedActiveSeat = activeSeat;

        for (final Player observer : game.getRegisteredPlayers()) {
            if (!observer.isInGame()) {
                continue;
            }
            final double[] vector = ValueStateFeatures.extract(game, observer);
            if (vector == null) {
                continue;
            }
            final Player[] relPlayers = ValueStateFeatures.relativeSeats(game, observer);
            final List<Integer> relSeats = new ArrayList<>(ValueStateFeatures.NUM_SEATS);
            for (final Player p : relPlayers) {
                relSeats.add(playerSeats.get(p.getId()));
            }
            final List<Double> features = new ArrayList<>(vector.length);
            for (final double v : vector) {
                features.add(v);
            }
            final Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", ValueStateFeatures.CONTRACT_VERSION);
            row.put("planDigest", planDigest);
            row.put("slot", slotId);
            row.put("seed", seed);
            row.put("turn", turn);
            row.put("activeSeat", activeSeat);
            row.put("observerSeat", playerSeats.get(observer.getId()));
            row.put("relativeSeats", relSeats);
            row.put("features", features);
            try {
                SimulationTraceWriter.appendJson(out, row);
                out.newLine();
            } catch (final IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }
        try {
            out.flush();
        } catch (final IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void close() throws IOException {
        if (out != null) {
            out.close();
        }
    }
}
