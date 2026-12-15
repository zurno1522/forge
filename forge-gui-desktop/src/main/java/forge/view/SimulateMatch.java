package forge.view;

import java.io.File;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.commons.lang3.time.StopWatch;

import forge.LobbyPlayer;
import forge.ai.AiProfileUtil;
import forge.ai.AiInputCaptureConfig;
import forge.ai.simulation.FlatMonteCarloStats;
import forge.deck.Deck;
import forge.deck.DeckGroup;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameLogEntry;
import forge.game.GameLogEntryType;
import forge.game.GameOutcome;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.tournament.system.AbstractTournament;
import forge.gamemodes.tournament.system.TournamentBracket;
import forge.gamemodes.tournament.system.TournamentPairing;
import forge.gamemodes.tournament.system.TournamentPlayer;
import forge.gamemodes.tournament.system.TournamentRoundRobin;
import forge.gamemodes.tournament.system.TournamentSwiss;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import forge.player.GamePlayerUtil;
import forge.util.Lang;
import forge.util.MyRandom;
import forge.util.TextUtil;
import forge.util.WordUtil;
import forge.util.storage.IStorage;

public class SimulateMatch {
    /** Set by -mc: null leaves the game default (off, as the GUI's preference is only applied by HostedMatch). */
    private static Boolean flatMonteCarlo = null;
    private static Boolean flatMonteCarloMax = null;

    public static void simulate(String[] args) {
        FModel.initialize(null, null);

        System.out.println("Simulation mode");
        if (args.length < 4) {
            argumentHelp();
            return;
        }

        final Map<String, List<String>> params = new HashMap<>();
        List<String> options = null;

        for (int i = 1; i < args.length; i++) {
            // "sim" is in the 0th slot
            final String a = args[i];

            if (a.charAt(0) == '-') {
                if (a.length() < 2) {
                    System.err.println("Error at argument " + a);
                    argumentHelp();
                    return;
                }

                options = new ArrayList<>();
                if ((a.equals("-input-policy") || a.equals("-observation-seed")) && params.containsKey(a.substring(1))) {
                    System.err.println(a + " must be specified once");
                    return;
                }
                params.put(a.substring(1), options);
            } else if (options != null) {
                options.add(a);
            } else {
                System.err.println("Illegal parameter usage");
                return;
            }
        }

        String deckDir = null;
        if (params.containsKey("D")) {
            deckDir = params.get("D").get(0);
        }

        int nGames = 1;
        if (params.containsKey("n")) {
            // Number of games should only be a single string
            nGames = Integer.parseInt(params.get("n").get(0));
        }

        int matchSize = 0;
        if (params.containsKey("m")) {
            // Match size ("best of X games")
            matchSize = Integer.parseInt(params.get("m").get(0));
        }

        boolean outputGamelog = !params.containsKey("q");

        String traceFile = null;
        if (params.containsKey("log-game")) {
            if (params.get("log-game").size() != 1) {
                System.err.println("-log-game requires exactly one output filename");
                return;
            }
            traceFile = params.get("log-game").get(0);
        }

        String decisionFile = null;
        if (params.containsKey("log-decisions")) {
            if (params.get("log-decisions").size() != 1) {
                System.err.println("-log-decisions requires exactly one output filename");
                return;
            }
            decisionFile = params.get("log-decisions").get(0);
        }

        final AiInputCaptureConfig inputCaptureConfig;
        try { inputCaptureConfig = inputCaptureConfig(params); }
        catch (IllegalArgumentException invalid) { System.err.println(invalid.getMessage()); return; }

        // Flat Monte Carlo is a match preference that only the GUI applies (HostedMatch); without this switch a
        // simulation always runs the plain heuristic AI, whatever the preference says.
        flatMonteCarlo = null;
        flatMonteCarloMax = null;
        if (params.containsKey("mc")) {
            final List<String> mcValues = params.get("mc");
            final String mcValue = mcValues.isEmpty() ? "on" : mcValues.get(0);
            if ("on".equalsIgnoreCase(mcValue) || "true".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.TRUE;
            } else if ("max".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.TRUE;
                flatMonteCarloMax = Boolean.TRUE; // the strength a desktop match gets automatically
            } else if ("off".equalsIgnoreCase(mcValue) || "false".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.FALSE;
            } else {
                System.out.println("Unknown value for -mc (use on, max or off): " + mcValue);
                return;
            }
        }
        FlatMonteCarloStats.reset();

        Long seed = null;
        if (params.containsKey("s")) {
            seed = Long.parseLong(params.get("s").get(0));
            MyRandom.setRandom(new Random(seed));
        }

        GameType type = GameType.Constructed;
        if (params.containsKey("f")) {
            type = GameType.valueOf(WordUtil.capitalize(params.get("f").get(0)));
        }

        GameRules rules = new GameRules(type);
        rules.setAppliedVariants(EnumSet.of(type));

        if (matchSize != 0) {
            rules.setGamesPerMatch(matchSize);
        }

        if (params.containsKey("t")) {
            simulateTournament(params, rules, outputGamelog, traceFile, decisionFile, seed, inputCaptureConfig);
            System.out.flush();
            return;
        }

        List<RegisteredPlayer> pp = new ArrayList<>();
        StringBuilder sb = new StringBuilder();

        int i = 1;

        // Optional AI profile per player, in the same order as the decks. Lets a run pit one set of
        // AI settings against another, which is the only way to tell from the results whether an AI
        // change actually helped.
        List<String> aiProfiles = params.get("a");
        if (aiProfiles != null) {
            for (String profile : aiProfiles) {
                if (!AiProfileUtil.getProfilesDisplayList().contains(profile)) {
                    System.out.println(TextUtil.concatNoSpace("Unknown AI profile - ", profile,
                            ". Available profiles: ", String.join(", ", AiProfileUtil.getProfilesDisplayList())));
                    return;
                }
            }
        }

        if (params.containsKey("d")) {
            for (String deck : params.get("d")) {
                Deck d = deckFromCommandLineParameter(deck, type, deckDir);
                if (d == null) {
                    System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck, ", match cannot start"));
                    return;
                }
                if (i > 1) {
                    sb.append(" vs ");
                }
                String profile = aiProfiles != null && aiProfiles.size() >= i ? aiProfiles.get(i - 1) : "";
                String name = TextUtil.concatNoSpace("Ai(", String.valueOf(i), ")-", d.getName());
                sb.append(name);
                if (!profile.isEmpty()) {
                    sb.append(" [").append(profile).append("]");
                }

                RegisteredPlayer rp;

                if (type.equals(GameType.Commander)) {
                    rp = RegisteredPlayer.forCommander(d);
                } else {
                    rp = new RegisteredPlayer(d);
                }
                rp.setPlayer(GamePlayerUtil.createAiPlayer(name, i - 1, profile));
                pp.add(rp);
                i++;
            }
        }

        if (params.containsKey("c")) {
            rules.setSimTimeout(Integer.parseInt(params.get("c").get(0)));
        }

        sb.append(" - ").append(Lang.nounWithNumeral(nGames, "game")).append(" of ").append(type);
        if (seed != null) {
            sb.append(" seed ").append(seed);
        }

        System.out.println(sb);

        Match mc = new Match(rules, pp, "Test");

        SimulationTraceRun traceRun = null;
        try {
            if (traceFile != null || decisionFile != null) {
                traceRun = SimulationTraceRun.open(traceFile, decisionFile, rules, pp,
                        matchSize != 0 ? "MATCH" : "GAMES",
                        matchSize == 0 ? nGames : null,
                        matchSize != 0 ? rules.getGamesPerMatch() : null,
                        null, null, seed, pilotMode(), inputCaptureConfig);
            }

            if (matchSize != 0) {
                int iGame = 0;
                while (!mc.isMatchOver()) {
                    // play games until the match ends
                    simulateSingleMatch(mc, iGame, outputGamelog, traceRun, 1, null);
                    iGame++;
                }
            } else {
                for (int iGame = 0; iGame < nGames; iGame++) {
                    simulateSingleMatch(mc, iGame, outputGamelog, traceRun, null, null);
                }
            }

            if (traceRun != null) {
                traceRun.finishNormal();
            }
        } catch (SimulationTraceRun.TraceFailure e) {
            e.printStackTrace(System.err);
            if (traceRun != null) {
                try {
                    traceRun.finishAborted();
                } catch (SimulationTraceRun.TraceFailure ignored) {
                    // The original trace failure is the useful diagnostic.
                }
            }
            return;
        }

        if (Boolean.TRUE.equals(flatMonteCarlo)) {
            System.out.println(FlatMonteCarloStats.summary());
        }
        System.out.flush();
    }

    private static void argumentHelp() {
        System.out.println("Syntax: forge.exe sim -d <deck1[.dck]> ... <deckX[.dck]> -D [D] -n [N] -m [M] -t [T] -p [P] -f [F] -s [S] -a [A] -mc [on|max|off] -log-game [FILE] -log-decisions [FILE] -input-policy [prefix|hash4] -observation-seed [S] -q");
        System.out.println("\tsim - stands for simulation mode");
        System.out.println("\tdeck1 (or deck2,...,X) - constructed deck name or filename (has to be quoted when contains multiple words)");
        System.out.println("\tdeck is treated as file if it ends with a dot followed by three numbers or letters");
        System.out.println("\tD - absolute directory to load decks from");
        System.out.println("\tN - number of games, defaults to 1 (Ignores match setting)");
        System.out.println("\tM - Play full match of X games, typically 1,3,5 games. (Optional, overrides N)");
        System.out.println("\tT - Type of tournament to run with all provided decks (Bracket, RoundRobin, Swiss)");
        System.out.println("\tP - Amount of players per match (used only with Tournaments, defaults to 2)");
        System.out.println("\tF - format of games, defaults to constructed");
        System.out.println("\tS - RNG seed for simulation");
        System.out.println("\tA - AI profile per player, in the same order as the decks (e.g. -a Default Experimental)");
        System.out.println("\tlog-game - Write structured simulation game events to a JSONL file.");
        System.out.println("\tlog-decisions - Write AI decisions and outcomes without full game tracing.");
        System.out.println("\tinput-policy - Input capture policy: prefix (default) or hash4. Requires a structured output.");
        System.out.println("\tobservation-seed - Required nonnegative long seed for hash4, independent of the game seed.");
        System.out.println("\tc - Clock flag. Set the maximum time in seconds before calling the match a draw, defaults to 120.");
        System.out.println("\tmc - Flat Monte Carlo AI refinement for this run, on, max or off (default off in simulations; max = desktop strength). Prints timing statistics at the end when on.");
        System.out.println("\tq - Quiet flag. Output just the game result, not the entire game log.");
    }

    public static void simulateSingleMatch(final Match mc, int iGame, boolean outputGamelog) {
        simulateSingleMatch(mc, iGame, outputGamelog, null, null, null);
    }

    static void simulateSingleMatch(final Match mc, int iGame, boolean outputGamelog,
            final SimulationTraceRun traceRun, final Integer matchId, final Integer tournamentRound) {
        final StopWatch sw = new StopWatch();
        sw.start();

        final Game g1 = mc.createGame();
        g1.setNoGUIUser();
        if (flatMonteCarlo != null) {
            g1.AI_FLAT_MONTE_CARLO = flatMonteCarlo;
            g1.AI_FLAT_MONTE_CARLO_MAX = Boolean.TRUE.equals(flatMonteCarloMax);
        }
        final SimulationTraceCollector traceCollector = traceRun == null ? null
                : traceRun.beginGame(g1, matchId, matchId == null ? null : iGame + 1, tournamentRound);
        String executionStatus = "NORMAL";
        Throwable executionError = null;

        try {
            TimeLimitedCodeBlock.runWithTimeout(() -> mc.startGame(g1),
                    mc.getRules().getSimTimeout(), TimeUnit.SECONDS, () -> finishAsDraw(g1));
        } catch (TimeoutException e) {
            executionStatus = "TIMEOUT";
            System.out.println("Game exceeded the simulation time limit.");
            if (e.getSuppressed().length > 0) {
                executionStatus = "EXCEPTION";
                executionError = e;
                e.printStackTrace(System.err);
            }
        } catch (Exception | StackOverflowError e) {
            executionStatus = "EXCEPTION";
            executionError = e;
            e.printStackTrace();
        } finally {
            if (sw.isStarted()) {
                sw.stop();
            }
            finishAsDraw(g1);
        }

        if (traceRun != null) {
            traceRun.finishGame(traceCollector, executionStatus, executionError);
        }

        List<GameLogEntry> log;
        if (outputGamelog) {
            log = g1.getGameLog().getLogEntries(null);
        } else {
            log = g1.getGameLog().getLogEntries(GameLogEntryType.MATCH_RESULTS);
        }
        Collections.reverse(log);
        for (GameLogEntry l : log) {
            System.out.println(l);
        }

        System.out.println(gameResult(1 + iGame, sw.getTime(), executionStatus, g1.getOutcome()));
    }

    static String gameResult(final int number, final long millis, final String status, final GameOutcome outcome) {
        // Cleanup can assign an administrative draw, or preserve a late winner.
        // Only a normal completion supplies a game result for the CLI.
        if (!"NORMAL".equals(status)) {
            return String.format("%nGame Result: Game %d execution %s. Took %d ms.", number, status, millis);
        }
        if (outcome.isDraw()) {
            return String.format("%nGame Result: Game %d ended in a Draw! Took %d ms.", number, millis);
        }
        return String.format("%nGame Result: Game %d ended in %d ms. %s has won!%n",
                number, millis, outcome.getWinningLobbyPlayer().getName());
    }

    static void finishAsDraw(final Game game) {
        synchronized (game) {
            if (game.isGameOver()) {
                return;
            }
            // setGameOver defaults unset outcomes to wins. Mark survivors as
            // drawing first, preserving losses and any already completed game.
            for (final Player player : game.getRegisteredPlayers()) {
                if (player.getOutcome() == null || player.getOutcome().hasWon()) {
                    player.intentionalDraw();
                }
            }
            game.setGameOver(GameEndReason.Draw);
        }
    }

    private static String pilotMode() {
        return Boolean.TRUE.equals(flatMonteCarlo) ? Boolean.TRUE.equals(flatMonteCarloMax)
                ? "FLAT_MONTE_CARLO_MAX" : "FLAT_MONTE_CARLO" : "HEURISTIC";
    }

    static AiInputCaptureConfig inputCaptureConfig(final Map<String, List<String>> params) {
        final boolean policySet = params.containsKey("input-policy"), seedSet = params.containsKey("observation-seed");
        if (!policySet && !seedSet) { return AiInputCaptureConfig.prefix(); }
        final List<String> values = params.get("input-policy");
        if (!policySet || values == null || values.size() != 1) {
            throw new IllegalArgumentException("-input-policy requires exactly one value: prefix or hash4");
        }
        final String policy = values.get(0);
        final AiInputCaptureConfig result;
        if ("prefix".equalsIgnoreCase(policy)) {
            if (seedSet) { throw new IllegalArgumentException("Prefix input capture does not take an observation seed"); }
            result = AiInputCaptureConfig.prefix();
        } else if ("hash4".equalsIgnoreCase(policy)) {
            final List<String> seeds = params.get("observation-seed");
            if (seeds == null || seeds.size() != 1) {
                throw new IllegalArgumentException("Hash4 requires exactly one -observation-seed");
            }
            try { result = AiInputCaptureConfig.hashFour(Long.parseLong(seeds.get(0))); }
            catch (NumberFormatException invalid) { throw new IllegalArgumentException("Observation seed must be a nonnegative signed long", invalid); }
        } else { throw new IllegalArgumentException("Unknown input policy (use prefix or hash4): " + policy); }
        if (!params.containsKey("log-game") && !params.containsKey("log-decisions")) {
            throw new IllegalArgumentException("Input capture options require -log-game or -log-decisions");
        }
        return result;
    }

    private static void simulateTournament(Map<String, List<String>> params, GameRules rules, boolean outputGamelog,
            String traceFile, String decisionFile, Long seed, AiInputCaptureConfig inputCaptureConfig) {
        String tournament = params.get("t").get(0);
        AbstractTournament tourney = null;
        int matchPlayers = params.containsKey("p") ? Integer.parseInt(params.get("p").get(0)) : 2;

        DeckGroup deckGroup = new DeckGroup("SimulatedTournament");
        List<TournamentPlayer> players = new ArrayList<>();
        int numPlayers = 0;
        if (params.containsKey("d")) {
            for (String deck : params.get("d")) {
                Deck d = deckFromCommandLineParameter(deck, rules.getGameType(), null);
                if (d == null) {
                    System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck, ", match cannot start"));
                    return;
                }

                deckGroup.addAiDeck(d);
                players.add(new TournamentPlayer(GamePlayerUtil.createAiPlayer(d.getName(), 0), numPlayers));
                numPlayers++;
            }
        }

        if (params.containsKey("D")) {
            // Load decks from the specified directory
            String foldName = params.get("D").get(0);
            File folder = new File(foldName);
            if (!folder.isDirectory()) {
                System.out.println("Directory not found - " + foldName);
            } else {
                for (File deck : folder.listFiles((dir, name) -> name.endsWith(".dck"))) {
                    Deck d = DeckSerializer.fromFile(deck);
                    if (d == null) {
                        System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck.getName(), ", match cannot start"));
                        return;
                    }
                    deckGroup.addAiDeck(d);
                    players.add(new TournamentPlayer(GamePlayerUtil.createAiPlayer(d.getName(), 0), numPlayers));
                    numPlayers++;
                }
            }
        }

        if (numPlayers == 0) {
            System.out.println("No decks/Players found. Please try again.");
        }

        if ("bracket".equalsIgnoreCase(tournament)) {
            tourney = new TournamentBracket(players, matchPlayers);
        } else if ("roundrobin".equalsIgnoreCase(tournament)) {
            tourney = new TournamentRoundRobin(players, matchPlayers);
        } else if ("swiss".equalsIgnoreCase(tournament)) {
            tourney = new TournamentSwiss(players, matchPlayers);
        }
        if (tourney == null) {
            System.out.println("Failed to initialize tournament, bailing out");
            return;
        }

        final List<RegisteredPlayer> traceParticipants = new ArrayList<>();
        for (final TournamentPlayer tournamentPlayer : players) {
            if (tournamentPlayer.getIndex() < 0) {
                continue;
            }
            traceParticipants.add(new RegisteredPlayer(
                    deckGroup.getAiDecks().get(tournamentPlayer.getIndex()))
                    .setPlayer(tournamentPlayer.getPlayer()));
        }

        SimulationTraceRun traceRun = null;
        try {
            if (traceFile != null || decisionFile != null) {
                traceRun = SimulationTraceRun.open(traceFile, decisionFile, rules, traceParticipants,
                        "TOURNAMENT", null, rules.getGamesPerMatch(),
                        tournament.toUpperCase(Locale.ROOT), matchPlayers, seed, pilotMode(), inputCaptureConfig);
            }

            tourney.initializeTournament();

            String lastWinner = "";
            int curRound = 0;
            int traceMatchId = 0;
            System.out.println(TextUtil.concatNoSpace("Starting a ", tournament, " tournament with ",
                    String.valueOf(numPlayers), " players over ",
                    String.valueOf(tourney.getTotalRounds()), " rounds"));
            while (!tourney.isTournamentOver()) {
                if (tourney.getActiveRound() != curRound) {
                    if (curRound != 0) {
                        System.out.println(TextUtil.concatNoSpace("End Round - ", String.valueOf(curRound)));
                    }
                    curRound = tourney.getActiveRound();
                    System.out.println();
                    System.out.println(TextUtil.concatNoSpace("Round ", String.valueOf(curRound), " Pairings:"));

                    for (TournamentPairing pairing : tourney.getActivePairings()) {
                        System.out.println(pairing.outputHeader());
                    }
                    System.out.println();
                }

                TournamentPairing pairing = tourney.getNextPairing();
                List<RegisteredPlayer> regPlayers = AbstractTournament.registerTournamentPlayers(pairing, deckGroup);

                StringBuilder sb = new StringBuilder();
                sb.append("Round ").append(tourney.getActiveRound()).append(" - ");
                sb.append(pairing.outputHeader());
                System.out.println(sb.toString());

                if (!pairing.isBye()) {
                    final int matchId = ++traceMatchId;
                    Match mc = new Match(rules, regPlayers, "TourneyMatch");

                    int exceptions = 0;
                    int iGame = 0;
                    while (!mc.isMatchOver()) {
                        // play games until the match ends
                        try {
                            simulateSingleMatch(mc, iGame, outputGamelog, traceRun,
                                    matchId, tourney.getActiveRound());
                            iGame++;
                        } catch (SimulationTraceRun.TraceFailure e) {
                            throw e;
                        } catch (Exception e) {
                            exceptions++;
                            System.out.println(e.toString());
                            if (exceptions > 5) {
                                System.out.println("Exceeded number of exceptions thrown. Abandoning match...");
                                break;
                            } else {
                                System.out.println("Game threw exception. Abandoning game and continuing...");
                            }
                        }

                    }
                    LobbyPlayer winner = mc.getWinner().getPlayer();
                    for (TournamentPlayer tp : pairing.getPairedPlayers()) {
                        if (winner.equals(tp.getPlayer())) {
                            pairing.setWinner(tp);
                            lastWinner = winner.getName();
                            System.out.println(TextUtil.concatNoSpace("Match Winner - ", lastWinner, "!"));
                            System.out.println();
                            break;
                        }
                    }
                }

                tourney.reportMatchCompletion(pairing);
            }
            tourney.outputTournamentResults();

            if (traceRun != null) {
                traceRun.finishNormal();
            }
        } catch (SimulationTraceRun.TraceFailure e) {
            e.printStackTrace(System.err);
            if (traceRun != null) {
                try {
                    traceRun.finishAborted();
                } catch (SimulationTraceRun.TraceFailure ignored) {
                    // The original trace failure is the useful diagnostic.
                }
            }
        }
    }

    public static Match simulateOffthreadGame(List<Deck> decks, GameType format, int games) {
        return null;
    }

    private static Deck deckFromCommandLineParameter(String deckname, GameType type, String deckDir) {
        int dotpos = deckname.lastIndexOf('.');
        if (dotpos > 0 && dotpos == deckname.length() - 4) {
            String baseDir = deckDir != null ? deckDir : (type.equals(GameType.Commander) ?
                    ForgeConstants.DECK_COMMANDER_DIR : ForgeConstants.DECK_CONSTRUCTED_DIR);

            if (!baseDir.endsWith(File.separator)) {
                baseDir += File.separator;
            }

            File f = new File(baseDir + deckname);
            if (!f.exists()) {
                System.out.println("No deck found in " + baseDir);
            }

            return DeckSerializer.fromFile(f);
        }

        IStorage<Deck> deckStore = null;

        // Add other game types here...
        if (type.equals(GameType.Commander)) {
            deckStore = FModel.getDecks().getCommander();
        } else {
            deckStore = FModel.getDecks().getConstructed();
        }

        return deckStore.get(deckname);
    }

}
