package forge.view;

import forge.GuiDesktop;
import forge.ai.AiController;
import forge.ai.AiProps;
import forge.ai.BenchmarkEvaluationBoundary;
import forge.ai.LobbyPlayerAi;
import forge.ai.PlayerControllerAi;
import forge.card.CardDb;
import forge.deck.Deck;
import forge.deck.DeckFormat;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.event.GameEventTurnBegan;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.gui.GuiBase;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.util.MyRandom;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

/** One externally timed Commander attempt. A parent validates the emitted evidence after exit. */
public final class CommanderBenchmarkChild {
    private CommanderBenchmarkChild() {}

    public static void main(String[] args) {
        try {
            play(args);
        } catch (Exception failure) {
            failure.printStackTrace(System.err);
            System.exit(1);
        }
        System.exit(0);
    }

    private static void play(String[] args) throws IOException, InterruptedException {
        final boolean inspect = args.length == 6 && args[0].equals("--inspect");
        final var detail = inspect ? CommanderBenchmarkProgress.Detail.OFF : CommanderBenchmarkProgress.Detail.configured();
        final boolean matched = detail.matched();
        if (!inspect && (args.length != (matched ? 10 : 9) || !args[1].matches("[a-f0-9]{64}")
                || !args[2].matches("[0-9]+/[0-3]/(control|candidate)"))) {
            throw new IllegalArgumentException("expected output-file plan-digest slot seed MC-seat(0=none) deck1 deck2 deck3 deck4 [matched focal seat]");
        }
        final long seed = inspect ? 0L : Long.parseLong(args[3]);
        final int mcSeat = inspect ? 0 : Integer.parseInt(args[4]);
        if (mcSeat < 0 || mcSeat > 4) {
            throw new IllegalArgumentException("invalid MC seat");
        }
        final int focalSeat = matched ? Integer.parseInt(args[9]) : 0;
        final String valueModelPath = System.getProperty("forge.benchmark.valueModel");
        final String valueModelSeatProp = System.getProperty("forge.benchmark.valueModelSeat");
        if ((valueModelPath == null) != (valueModelSeatProp == null)) {
            throw new IllegalArgumentException("Value model requires both -Dforge.benchmark.valueModel and -Dforge.benchmark.valueModelSeat");
        }
        final int valueModelSeat = valueModelSeatProp == null ? 0 : Integer.parseInt(valueModelSeatProp);
        final String valueModelSha;
        final forge.ai.simulation.ValueModel loadedValueModel;
        if (valueModelPath != null) {
            if (inspect || valueModelSeat < 1 || valueModelSeat > 4 || valueModelSeat != mcSeat) {
                throw new IllegalArgumentException("Value model seat must match an active MC seat (1..4)");
            }
            final Path modelFile = Path.of(valueModelPath);
            valueModelSha = sha256Hex(modelFile);
            loadedValueModel = forge.ai.simulation.ValueModel.load(modelFile);
        } else {
            valueModelSha = null;
            loadedValueModel = null;
        }
        if (matched && (focalSeat != Integer.parseInt(args[2].split("/")[1]) + 1
                || (args[2].endsWith("/candidate") ? mcSeat != focalSeat
                        : (mcSeat != 0 && mcSeat != focalSeat)))) {
            throw new IllegalArgumentException("Focal seat or Monte Carlo assignment disagrees with rotation and arm");
        }
        final String decisionMs = System.getProperty("forge.benchmark.decisionMs");
        final String turnMs = System.getProperty("forge.benchmark.turnMs");
        if (turnMs != null && decisionMs == null) {
            throw new IllegalArgumentException("Turn trial requires an explicit decision budget");
        }
        if (decisionMs != null && detail
                != CommanderBenchmarkProgress.Detail.CLOCK_OPERATIONS) {
            throw new IllegalArgumentException("Decision budget trial requires turnClock=operations");
        }
        final String pruning = System.getProperty("forge.benchmark.pruning");
        final String rollouts = System.getProperty("forge.benchmark.rolloutsPerCandidate");
        if (rollouts != null && pruning == null) {
            throw new IllegalArgumentException("Rollout override requires -Dforge.benchmark.pruning=false");
        }
        if (pruning != null && (!"false".equals(pruning) || (!inspect && !matched))) {
            throw new IllegalArgumentException("Pruning trial requires -Dforge.benchmark.pruning=false in matched/scans mode");
        }
        if (rollouts != null && !"6".equals(rollouts)) {
            throw new IllegalArgumentException("Unsupported benchmark rollout override");
        }
        BenchmarkEvaluationBoundary.enableForDedicatedProcess();
        if (System.getProperty("java.awt.headless") == null) {
            System.setProperty("java.awt.headless", "true");
        }
        GuiBase.setInterface(new GuiDesktop());
        FModel.initialize(null, null);
        MyRandom.setRandom(new Random(seed));
        final List<RegisteredPlayer> registrations = new ArrayList<>();
        for (int seat = 1; seat <= 4; seat++) {
            final Deck deck = DeckSerializer.fromFile(Path.of(args[(inspect ? 1 : 4) + seat]).toFile());
            if (deck == null || deck.getCommanders().isEmpty()) {
                throw new IllegalArgumentException("missing Commander deck at seat " + seat);
            }
            final LobbyPlayerAi pilot = new LobbyPlayerAi("Seat " + seat, null);
            pilot.setAiProfile("Default");
            registrations.add(RegisteredPlayer.forCommander(deck).setPlayer(pilot));
        }
        final GameRules rules = new GameRules(GameType.Commander);
        rules.setAppliedVariants(EnumSet.of(GameType.Commander));
        final Match match = new Match(rules, registrations, "Commander benchmark");
        final Game game = match.createGame();
        game.setNoGUIUser();
        game.AI_FLAT_MONTE_CARLO = false;
        game.AI_FLAT_MONTE_CARLO_MAX = false;
        game.AI_FLAT_MONTE_CARLO_LITE = false;
        final Map<RegisteredPlayer, Integer> seats = new IdentityHashMap<>();
        for (int i = 0; i < registrations.size(); i++) {
            seats.put(registrations.get(i), i + 1);
        }
        final Map<Long, Integer> playerSeats = new HashMap<>();
        final Map<Integer, AiController.BenchmarkSearchActivity> activity = new LinkedHashMap<>();
        final List<Map<String, Object>> participants = new ArrayList<>();
        for (Player player : game.getRegisteredPlayers()) {
            final RegisteredPlayer registration = player.getRegisteredPlayer();
            final Integer seat = seats.get(registration);
            final AiController brain = ((PlayerControllerAi) player.getController()).getAi();
            if (seat == null || activity.put(seat, brain.observeBenchmarkSearch()) != null || playerSeats.put(player.getId(), seat) != null) {
                throw new IllegalStateException("unrecognized or duplicate participant");
            }
            if (decisionMs != null) {
                if (brain.getIntProperty(AiProps.FLAT_MC_DECISION_BUDGET_MS) != 450
                        || brain.getIntProperty(AiProps.FLAT_MC_TURN_BUDGET_MS) != 2000) {
                    throw new IllegalStateException("Decision budget trial requires the original 450/2000 ms profile");
                }
                activity.get(seat).trialDecisionBudget(decisionMs, turnMs);
            }
            if (pruning != null) {
                if (!brain.getBoolProperty(AiProps.FLAT_MC_PRUNING)
                        || brain.getIntProperty(AiProps.FLAT_MC_ROLLOUTS_PER_CANDIDATE) != 4) {
                    throw new IllegalStateException("Pruning trial requires the original Default pruning=true and rollouts=4 profile");
                }
                activity.get(seat).trialPruning(false, rollouts);
            }
            brain.setFlatMonteCarloOverride(seat == mcSeat);
            brain.setValueModel(seat == valueModelSeat ? loadedValueModel : null);
            brain.setFlatMonteCarloMaxOverride(false);
            brain.setFlatMonteCarloAttackOverride(false);
            if (brain.flatMonteCarloActive() != (seat == mcSeat)) {
                throw new IllegalStateException("native MC assignment did not take effect at seat " + seat);
            }
            final Map<String, String> properties = new LinkedHashMap<>();
            for (AiProps property : AiProps.values()) {
                properties.put(property.name(), brain.getProperty(property));
            }
            final Map<String, Object> participant = new LinkedHashMap<>();
            participant.put("seat", seat);
            if (matched) {
                participant.put("prioritySeconds", brain.measureMatchedBenchmarkSessions(seat == focalSeat));
            }
            participant.put("mcEnabled", brain.flatMonteCarloActive());
            if (valueModelSha != null && seat == valueModelSeat) {
                participant.put("valueModelSha256", valueModelSha);
            }
            participant.put("maxOverride", false);
            participant.put("attackOverride", false);
            participant.put("startingLife", registration.getStartingLife());
            participant.put("profile", ((LobbyPlayerAi) registration.getPlayer()).getAiProfile());
            participant.put("properties", properties);
            participant.put("deck", SimulationTraceRun.deckSnapshot(registration.getDeck()));
            if (!inspect) {
                participant.put("resolvedPrintings", resolvedPrintings(registration.getDeck()));
            }
            participants.add(participant);
        }
        if (activity.size() != 4) {
            throw new IllegalStateException("expected four registered participants");
        }
        final Runtime runtime = Runtime.getRuntime();
        final Map<String, Object> jvm = Map.of("runtimeVersion", System.getProperty("java.runtime.version"),
                "vmName", System.getProperty("java.vm.name"), "availableProcessors", runtime.availableProcessors(),
                "maxHeapBytes", runtime.maxMemory());
        final int[] firstSeat = {0};
        final Path output = Path.of(args[inspect ? 1 : 0]);
        final boolean recordSnapshots = !inspect && CommanderValueSnapshotWriter.configured();
        try (BufferedWriter out = Files.newBufferedWriter(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
             var progress = new CommanderBenchmarkProgress(output, args[1], args[2], activity,
                     detail, focalSeat);
             var snapshots = new CommanderValueSnapshotWriter(output, args[1], args[2], seed, recordSnapshots);
             var subscription = game.observeEventEmission(event -> {
                 if (event instanceof GameEventTurnBegan turn) {
                     if (firstSeat[0] == 0) {
                         firstSeat[0] = playerSeats.get(turn.turnOwner().getId());
                         try {
                             write(out, Map.of("kind", "FIRST_TURN", "startingSeat", firstSeat[0]));
                         } catch (IOException ex) {
                             throw new UncheckedIOException(ex);
                         }
                     }
                     progress.turn(turn, playerSeats);
                 } else if (event instanceof forge.game.event.GameEventTurnPhase phaseEvent) {
                     snapshots.onPhase(game, phaseEvent, playerSeats);
                 }
             })) {
            if (inspect) {
                final List<Map<String, Object>> formatChecks = new ArrayList<>();
                for (RegisteredPlayer registration : registrations) {
                    formatChecks.add(Map.of("seat", seats.get(registration), "rules", inspectFormat(registration.getDeck()),
                            "resolvedPrintings", resolvedPrintings(registration.getDeck())));
                }
                write(out, Map.of("version", "COMMANDER_INSPECTION_V3", "participants", participants,
                        "formatChecks", formatChecks, "jvm", jvm));
                return;
            }
            write(out, Map.of("version", matched ? "COMMANDER_CHILD_V4" : "COMMANDER_CHILD_V3", "kind", "ASSIGNED", "planDigest", args[1],
                    "id", args[2], "seed", seed, "participants", participants, "jvm", jvm));
            Files.createFile(output.resolveSibling("ready"));
            final Path release = output.resolveSibling("go");
            while (!Files.isRegularFile(release)) {
                Thread.sleep(10);
            }
            final long matchStart = System.nanoTime();
            progress.start(matchStart);
            match.startGame(game);
            final long matchNanos = System.nanoTime() - matchStart;
            if (game.getEventObservationFailure() != null || game.getOutcome() == null) {
                throw new IllegalStateException("incomplete game evidence", game.getEventObservationFailure());
            }
            Integer winner = null;
            for (RegisteredPlayer registration : registrations) {
                if (game.getOutcome().isWinner(registration)) {
                    if (winner != null) {
                        throw new IllegalStateException("multiple winners in a single-winner comparison");
                    }
                    winner = seats.get(registration);
                }
            }
            if ((winner == null) != game.getOutcome().isDraw()) {
                throw new IllegalStateException("winner is not a registered participant");
            }
            final Map<String, Object> result = new LinkedHashMap<>();
            result.put("kind", "OUTCOME");
            result.put("nativeMatchNanos", matchNanos);
            result.put("startingSeat", firstSeat[0] == 0 ? null : firstSeat[0]);
            result.put("outcome", winner == null ? "DRAW" : "WIN");
            result.put("winnerSeat", winner);
            final List<Map<String, Object>> observations = new ArrayList<>();
            activity.forEach((seat, counter) -> observations.add(Map.of("seat", seat, "search", counter.snapshot())));
            result.put("activity", observations);
            write(out, result);
            progress.finish(matchNanos);
        }
    }

    static Map<String, List<Map<String, Object>>> resolvedPrintings(final Deck deck) {
        final Map<String, List<Map<String, Object>>> sections = new LinkedHashMap<>();
        final Comparator<PaperCard> byPrinting = Comparator
                .comparing((PaperCard card) -> CardDb.CardRequest.compose(card))
                .thenComparingInt(PaperCard::getArtIndex);
        for (final var section : deck) {
            if (section.getValue().isEmpty()) {
                continue;
            }
            final List<Map<String, Object>> cards = new ArrayList<>();
            final List<Map.Entry<PaperCard, Integer>> entries = new ArrayList<>();
            section.getValue().forEach(entries::add);
            entries.sort(Map.Entry.comparingByKey(byPrinting));
            for (final var entry : entries) {
                final PaperCard card = entry.getKey();
                cards.add(Map.of("request", CardDb.CardRequest.compose(card),
                        "artIndex", card.getArtIndex(), "count", entry.getValue()));
            }
            sections.put(section.getKey().name(), cards);
        }
        return sections;
    }

    static Map<String, Object> inspectFormat(final Deck deck) {
        final DeckFormat format = GameType.Commander.getDeckFormat();
        final var rejected = new TreeSet<String>();
        // The regular pool includes commanders, main and sideboard. Planes stay in their extra section.
        for (final var entry : deck.getAllCardsInASinglePool()) {
            if (!format.isLegalCard(entry.getKey())) {
                rejected.add(entry.getKey().getName());
            }
        }
        final Map<String, Object> checks = new LinkedHashMap<>();
        checks.put("deckConformanceProblem", format.getDeckConformanceProblem(deck));
        checks.put("cardsOutsideFormat", List.copyOf(rejected));
        checks.put("mainCount", deck.getMain().countAll());
        checks.put("commanders", deck.getCommanders().size());
        return checks;
    }

    private static String sha256Hex(Path path) throws IOException {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(Files.readAllBytes(path));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static void write(BufferedWriter out, Map<String, ?> record) throws IOException {
        SimulationTraceWriter.appendJson(out, record);
        out.newLine();
        out.flush();
    }
}
