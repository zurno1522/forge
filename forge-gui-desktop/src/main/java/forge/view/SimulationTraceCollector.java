package forge.view;

import com.google.common.eventbus.Subscribe;
import forge.LobbyPlayer;
import forge.ai.AiDecisionEvent;
import forge.ai.AiActionExecutionEvent;
import forge.ai.AiActionReference;
import forge.ai.AiChoiceEvent;
import forge.ai.PlayerControllerAi;
import forge.ai.AiInputCaptureConfig;
import forge.ai.AiObservationAccounting;
import forge.ai.AiPriorityObservationAccounting;
import forge.card.GamePieceType;
import forge.game.Game;
import forge.game.GameEntityView;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.event.*;
import forge.game.mana.Mana;
import forge.game.player.Player;
import forge.game.player.PlayerView;
import forge.game.spellability.AbilitySub;
import forge.game.spellability.OptionalCost;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;
import forge.game.spellability.StackItemView;
import forge.game.zone.Zone;
import forge.game.zone.ZoneType;
import forge.game.zone.ZoneView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only translator from Forge game events to the structured simulation trace.
 */
final class SimulationTraceCollector {
    private final List<AiObservationAccounting> accountingSources = new ArrayList<>();
    private final Map<Long, PlayerControllerAi> accountingPlayers = new HashMap<>();
    private final AiObservationAccounting accountingReceipt = AiObservationAccounting.sourceFreeDiagnostics();
    private final List<AiPriorityObservationAccounting> prioritySources = new ArrayList<>();
    private final AiPriorityObservationAccounting priorityReceipt = new AiPriorityObservationAccounting();
    private final Game game;
    private final SimulationTraceWriter writer;
    private final SimulationTraceWriter decisionWriter;
    private final AiInputCaptureConfig inputCaptureConfig;
    private final int gameNumber;
    private final Map<LobbyPlayer, Integer> participantIds;
    private final Integer matchId;
    private final Integer gameInMatch;
    private final Integer tournamentRound;
    private final Map<Long, Long> abilityToStack = new HashMap<>();
    // CounterEffect announces the counter after removing the entry. Keep unresolved removal
    // identities until that diagnostic arrives; completed entries are released after removal.
    private final Map<Long, AiActionReference> stackActions = new LinkedHashMap<>();
    private final Set<Long> completedStacks = new HashSet<>();
    private final Map<Long, Integer> mulligansByPlayer = new HashMap<>();
    private final Map<String, Map<String, Object>> unstartedActions = new LinkedHashMap<>();
    private long eventIndex = 0;
    private volatile IOException failure;
    private EventEmissionObserver.Subscription observation;
    private volatile boolean closed;
    private volatile forge.game.ObservationPermission procedurePermission = forge.game.ObservationPermission.closed();
    private volatile Set<Long> procedurePlayers;

    SimulationTraceCollector(final Game game, final SimulationTraceWriter writer, final int gameNumber,
            final Map<LobbyPlayer, Integer> participantIds, final Integer matchId,
            final Integer gameInMatch, final Integer tournamentRound) {
        this(game, writer, null, gameNumber, participantIds, matchId, gameInMatch, tournamentRound);
    }

    SimulationTraceCollector(final Game game, final SimulationTraceWriter writer,
            final SimulationTraceWriter decisionWriter, final int gameNumber,
            final Map<LobbyPlayer, Integer> participantIds, final Integer matchId,
            final Integer gameInMatch, final Integer tournamentRound) {
        this(game, writer, decisionWriter, gameNumber, participantIds, matchId, gameInMatch,
                tournamentRound, AiInputCaptureConfig.prefix());
    }

    SimulationTraceCollector(final Game game, final SimulationTraceWriter writer,
            final SimulationTraceWriter decisionWriter, final int gameNumber,
            final Map<LobbyPlayer, Integer> participantIds, final Integer matchId,
            final Integer gameInMatch, final Integer tournamentRound, final AiInputCaptureConfig inputCaptureConfig) {
        this.inputCaptureConfig = java.util.Objects.requireNonNull(inputCaptureConfig, "input capture configuration");
        this.game = game;
        this.writer = writer;
        this.decisionWriter = decisionWriter;
        this.gameNumber = gameNumber;
        this.participantIds = participantIds;
        this.matchId = matchId;
        this.gameInMatch = gameInMatch;
        this.tournamentRound = tournamentRound;
    }

    void attach() {
        int participants = 0;
        for (final Player player : game.getPlayers()) {
            // Policy setup applies to every original AI; the source-ledger cap only limits accounting.
            final PlayerControllerAi ai = player.getController() instanceof PlayerControllerAi controller ? controller : null;
            if (ai != null) { ai.configureInputCapture(inputCaptureConfig); ai.configureCombatCapture(); ai.configureMulliganCapture(); }
            if (participants++ >= 16) { accountingReceipt.incomplete(); priorityReceipt.incomplete(); continue; }
            if (ai != null) {
                accountingPlayers.put(player.getId(), ai);
                accountingSources.add(ai.configureObservationAccounting());
                prioritySources.add(ai.configurePriorityCapture());
            }
            if (player.isControlled() || game.getRules().hasSharedTeamTurns()) { accountingReceipt.incomplete(); priorityReceipt.incomplete(); }
        }
        observation = game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(final forge.game.event.Event event) {
                if (event instanceof GameEvent e) { onGameEvent(e); }
                else if (event instanceof AiDecisionEvent e) { onAiDecision(e); }
                else if (event instanceof AiActionExecutionEvent e) { onAiActionExecution(e); }
                else if (event instanceof AiChoiceEvent e) { onAiChoice(e); }
            }
            @Override public void capture(final forge.game.event.Event event, final EngineObservationContext context) {
                final PreparedCombatEvidence prepared = prepareCombatEvidence(context, event);
                final PreparedMulliganEvidence mulligan = prepareMulliganEvidence(context);
                final Map<String, Object> procedure = prepareMulliganProcedure(context);
                capture(event); // Original rules event first; no context or invented join enters EventBus.
                writeCombatEvidence(prepared);
                writeMulliganEvidence(mulligan);
                publishMulliganProcedure(procedure);
            }
            @Override public void captureObservation(final EngineObservationContext context) {
                writeCombatEvidence(prepareCombatEvidence(context, null));
                writeMulliganEvidence(prepareMulliganEvidence(context));
                publishMulliganProcedure(prepareMulliganProcedure(context));
            }
            @Override public void close() { retireCombatCaptures(); retirePriorityCaptures(); retireMulliganCaptures(); }
        });
    }

    private record PreparedCombatEvidence(PlayerControllerAi source, AiChoiceEvent value) { }
    private record PreparedMulliganEvidence(PlayerControllerAi source, AiChoiceEvent value) { }

    private boolean procedureOpen() {
        return !closed && failure == null && procedurePermission.isOpen();
    }

    /** Fixed borrowed procedure fields only; never a rule/count/controller/hand query. */
    private Map<String, Object> prepareMulliganProcedure(EngineObservationContext context) {
        if (!procedureOpen() || !(context instanceof MulliganObservationContext.ForcedKeep forced)) { return null; }
        final var p = forced.procedure();
        if (p == null || p.rule() == null || p.ruleInstance() == null || p.subject() == null || p.firstPlayer() == null
                || p.subject().getGame() != game || p.firstPlayer().getGame() != game
                || !procedurePlayers.contains(p.subject().getId()) || !procedurePlayers.contains(p.firstPlayer().getId())
                || !p.ruleInstance().matchesObservationProcedure(p)) { return null; }
        final Class<?> nativeRule = switch (p.rule()) {
            case Original -> forge.game.mulligan.OriginalMulligan.class;
            case Paris -> forge.game.mulligan.ParisMulligan.class;
            case Vancouver -> forge.game.mulligan.VancouverMulligan.class;
            case London -> forge.game.mulligan.LondonMulligan.class;
            case Houston -> forge.game.mulligan.HoustonMulligan.class;
        };
        if (p.ruleInstance().getClass() != nativeRule) { return null; }
        return Map.of("schemaVersion", 1, "kind", "FORCED_KEEP_SELECTED", "playerId", p.subject().getId(),
                "rule", p.rule().name(), "firstMulliganFree", p.firstMulliganFree(), "timesMulliganed", p.timesMulliganed(),
                "firstPlayerId", p.firstPlayer().getId());
    }

    private void publishMulliganProcedure(Map<String, Object> procedure) {
        if (procedure == null) { return; }
        synchronized (this) {
            if (!procedureOpen()) { return; }
            try { writeMulliganProcedure(procedure); }
            catch (IOException | RuntimeException error) { failure = new IOException("Unable to collect mulligan procedure fact", error); }
        }
        if (failure != null) { retireMulliganCaptures(); }
    }

    private void writeMulliganProcedure(Map<String, Object> procedure) throws IOException {
        final Map<String, Object> record = scoped("AI_MULLIGAN_PROCEDURE", false);
        record.put("procedure", procedure);
        write(record);
    }

    private PreparedMulliganEvidence prepareMulliganEvidence(EngineObservationContext context) {
        if (closed || failure != null || !(context instanceof MulliganObservationContext mulligan)) { return null; }
        final forge.game.mulligan.MulliganDecisionRequest request;
        if (mulligan instanceof MulliganObservationContext.KeepApplied c) { request = c.request(); }
        else if (mulligan instanceof MulliganObservationContext.MulliganSelected c) { request = c.request(); }
        else if (mulligan instanceof MulliganObservationContext.MoveReturned c) { request = c.request(); }
        else if (mulligan instanceof MulliganObservationContext.BatchIterated c) { request = c.request(); }
        else if (mulligan instanceof MulliganObservationContext.Close c) { request = c.request(); }
        else { return null; }
        if (request == null || request.chooser() == null) { return null; }
        final PlayerControllerAi source = accountingPlayers.get(request.chooser().getId());
        if (source == null) { return null; }
        final var value = source.captureMulliganEvidence(mulligan);
        return value == null ? null : new PreparedMulliganEvidence(source, value);
    }

    private void writeMulliganEvidence(PreparedMulliganEvidence prepared) {
        if (prepared == null) { return; }
        onAiChoice(prepared.value()); prepared.source().mulliganEvidencePublicationReturned();
    }

    /** Capture borrowed graphs outside our publication monitor, without recursive Game.fireEvent. */
    private PreparedCombatEvidence prepareCombatEvidence(final EngineObservationContext context, final forge.game.event.Event event) {
        if (closed || failure != null || !(context instanceof CombatObservationContext combat)) { return null; }
        try {
            final Player chooser;
            if (combat.request() instanceof forge.game.combat.CombatDeclarationRequest request) { chooser = request.chooser(); }
            else if (combat.request() instanceof forge.game.combat.CombatOrderingRequest request) { chooser = request.chooser(); }
            else if (combat.request() instanceof forge.game.combat.CombatDamageRequest request) { chooser = request.chooser(); }
            else { return null; }
            if (chooser == null) { return null; }
            final PlayerControllerAi source = accountingPlayers.get(chooser.getId());
            if (source == null) { return null; }
            final AiChoiceEvent value = source.captureCombatEvidence(combat, event);
            return value == null ? null : new PreparedCombatEvidence(source, value);
        } catch (RuntimeException error) {
            // Optional metadata failure never suppresses capture of the original rules event.
            game.recordEventObservationFailure(error);
            return null;
        }
    }

    private void writeCombatEvidence(final PreparedCombatEvidence prepared) {
        if (prepared == null) { return; }
        onAiChoice(prepared.value());
        prepared.source().combatEvidencePublicationReturned();
    }

    private void retireCombatCaptures() {
        for (final PlayerControllerAi ai : accountingPlayers.values()) { ai.retireCombatCapture(); }
    }

    private void retirePriorityCaptures() {
        for (final PlayerControllerAi ai : accountingPlayers.values()) { ai.retirePriorityCapture(); }
    }

    private void retireMulliganCaptures() {
        for (final PlayerControllerAi ai : accountingPlayers.values()) { ai.retireMulliganCapture(); }
    }

    @Subscribe
    public void onGameEvent(final GameEvent event) {
        if (closed || failure != null) { return; }
        if (event instanceof GameEventPlayerControl control) {
            // Game cleanup also emits this event when an original controller remains unchanged.
            final Player player = control.player() == null ? null : game.getPlayer(control.player());
            if (player == null || player.isControlled()
                    || player.getController() != accountingPlayers.get(player.getId())) { accountingReceipt.incomplete(); priorityReceipt.incomplete(); }
            if (player != null) {
                final PlayerControllerAi original = accountingPlayers.get(player.getId());
                if (original != null && player.getController() != original) {
                    original.retireCombatCapture(); original.retirePriorityCapture(); original.retireMulliganCapture();
                }
            }
        }
        // Resolve tracker identity before taking our monitor. Tracker emission already holds
        // its own monitor; no collector -> tracker lock edge may exist.
        AiActionReference action = null;
        Map<String, Object> targetChoiceProvenance = null;
        if (event instanceof GameEventSpellAbilityCast cast) {
            final SpellAbilityStackInstance live = findStackItem(cast.si().getId());
            final SpellAbility actual = live == null ? null : live.getSpellAbility();
            if (actual != null && actual.getActivatingPlayer() != null
                    && actual.getActivatingPlayer().getController() instanceof PlayerControllerAi ai) {
                action = ai.getAi().getActionReference(actual);
                targetChoiceProvenance = ai.getAi().getTargetChoiceProvenance(actual);
            }
        } else if (event instanceof GameEventLandPlayed land) {
            final Player player = land.player() == null ? null : game.getPlayer(land.player());
            if (player != null && land.land() != null && player.getController() instanceof PlayerControllerAi ai) {
                action = ai.getAi().getLandActionReference(land.land().getId());
            }
        }
        synchronized (this) { captureGameEvent(event, action, targetChoiceProvenance); }
        if (failure != null) { retireMulliganCaptures(); }
    }

    private void captureGameEvent(final GameEvent event, final AiActionReference action,
            final Map<String, Object> targetChoiceProvenance) {
        if (closed || failure != null) {
            return;
        }
        if (writer == null && !(event instanceof GameEventGameStarted)
                && !(event instanceof GameEventGameOutcome) && !(event instanceof GameEventGameFinished)
                && !(event instanceof GameEventSpellAbilityCast) && !(event instanceof GameEventSpellResolved)
                && !(event instanceof GameEventSpellRemovedFromStack) && !(event instanceof GameEventStackCountered)
                && !(event instanceof GameEventStackRemovalCompleted)
                && !(event instanceof GameEventStartingHandFinalized)
                && !(event instanceof GameEventLandPlayed)) {
            return;
        }
        try {
            if (event instanceof GameEventGameStarted e) {
                gameStarted(e);
            } else if (event instanceof GameEventAttackersDeclared e) {
                attackersDeclared(e);
            } else if (event instanceof GameEventBlockersDeclared e) {
                blockersDeclared(e);
            } else if (event instanceof GameEventManaPool e) {
                manaPoolChanged(e);
            } else if (event instanceof GameEventTurnBegan e) {
                turnBegan(e);
            } else if (event instanceof GameEventTurnPhase e) {
                phaseChanged(e);
            } else if (event instanceof GameEventTurnEnded) {
                turnEnded();
            } else if (event instanceof GameEventSpellAbilityCast e) {
                stackAdded(e, action, targetChoiceProvenance);
            } else if (event instanceof GameEventSpellResolved e) {
                stackResolved(e);
            } else if (event instanceof GameEventSpellRemovedFromStack e) {
                stackRemoved(e);
            } else if (event instanceof GameEventStackCountered e) {
                stackCountered(e);
            } else if (event instanceof GameEventStackRemovalCompleted e) {
                stackActions.remove(e.stackId());
                completedStacks.remove(e.stackId());
            } else if (event instanceof GameEventCardChangeZone e) {
                zoneChange(e);
            } else if (event instanceof GameEventCardDestroyedObserved e) {
                cardDestroyed(e);
            } else if (event instanceof GameEventCardControllerChanged e) {
                cardControllerChanged(e);
            } else if (event instanceof GameEventCardsDiscarded e) {
                cardsDiscarded(e);
            } else if (event instanceof GameEventCardsSacrificed e) {
                cardsSacrificed(e);
            } else if (event instanceof GameEventLandPlayed e) {
                landPlayed(e, action);
            } else if (event instanceof GameEventLibrarySearched e) {
                librarySearched(e);
            } else if (event instanceof GameEventMulligan e) {
                mulligan(e);
            } else if (event instanceof GameEventStartingHandFinalized e) {
                if (writer != null) { startingHandFinalized(e); }
                if (procedureOpen() && e.player() != null && procedurePlayers.contains(e.player().getId())) {
                    writeMulliganProcedure(Map.of("schemaVersion", 1, "kind", "FINAL_HAND_FACT",
                            "playerId", e.player().getId(), "handSize", e.handSize()));
                }
            } else if (event instanceof GameEventCardsDrawn e) {
                cardsDrawn(e);
            } else if (event instanceof GameEventCardsShown e) {
                cardsShown(e);
            } else if (event instanceof GameEventScry e) {
                scry(e);
            } else if (event instanceof GameEventSurveil e) {
                surveil(e);
            } else if (event instanceof GameEventShuffle e) {
                shuffle(e);
            } else if (event instanceof GameEventCardTapped e) {
                cardTapped(e);
            } else if (event instanceof GameEventPlayerLivesChanged e) {
                livesChanged(e);
            } else if (event instanceof GameEventLifePaid e) {
                lifePaid(e);
            } else if (event instanceof GameEventPlayerLost e) {
                playerLost(e);
            } else if (event instanceof GameEventCardCounters e) {
                cardCounters(e);
            } else if (event instanceof GameEventPlayerCounters e) {
                playerCounters(e);
            } else if (event instanceof GameEventPlayerDamaged e) {
                playerDamaged(e);
            } else if (event instanceof GameEventEntityDamaged e) {
                entityDamaged(e);
            } else if (event instanceof GameEventCardAttachment e) {
                attachmentChanged(e);
            } else if (event instanceof GameEventGameOutcome) {
                gameOutcome();
            } else if (event instanceof GameEventGameFinished) {
                write(scoped("GAME_FINISHED", true));
            }
        } catch (IOException | RuntimeException e) {
            // EventBus logs subscriber exceptions and continues dispatching. Retain
            // the failure so a partial trace cannot be reported as successful.
            failure = new IOException("Unable to collect simulation trace event "
                    + event.getClass().getSimpleName(), e);
        }
    }

    @Subscribe
    public synchronized void onAiDecision(final AiDecisionEvent event) {
        if (closed || failure != null) {
            return;
        }
        try {
            final Map<String, Object> record = scoped("AI_DECISION", true);
            record.put("decision", event.data());
            write(record);
            if (Integer.valueOf(2).equals(event.data().get("decisionSchemaVersion"))) {
                priorityReceipt.collectorWrite();
                if (!accountingPlayers.containsKey(event.data().get("playerId"))) { priorityReceipt.incomplete(); }
            }
            if (Integer.valueOf(1).equals(event.data().get("actionExecutionSchemaVersion"))) {
                for (final Object item : (List<?>) event.data().get("selectedActions")) {
                    final Map<?, ?> selected = (Map<?, ?>) item;
                    final Map<String, Object> identity = new LinkedHashMap<>();
                    identity.put("executionSchemaVersion", 1);
                    identity.put("decisionId", event.data().get("decisionId"));
                    identity.put("playerId", event.data().get("playerId"));
                    for (final String key : List.of("actionId", "abilityId", "sourceId", "kind")) {
                        identity.put(key, selected.get(key));
                    }
                    unstartedActions.put((String) selected.get("actionId"), identity);
                }
            }
        } catch (IOException | RuntimeException e) {
            priorityReceipt.incomplete();
            failure = new IOException("Unable to collect simulation trace event AiDecisionEvent", e);
        }
    }

    @Subscribe
    public void onAiChoice(final AiChoiceEvent event) {
        captureAiChoice(event);
        // Failed writes are authoritative for the new family, independent of source event return.
        if (failure != null) { retireMulliganCaptures(); }
    }

    private synchronized void captureAiChoice(final AiChoiceEvent event) {
        if (closed || failure != null) { return; }
        try {
            final boolean started = "STARTED".equals(event.data().get("status"));
            if (started && (!accountingPlayers.containsKey(event.data().get("chooserPlayerId"))
                    || !"AI".equals(event.data().get("chooserKind")))) { accountingReceipt.incomplete(); }
            final Map<String, Object> record = scoped("AI_SUBORDINATE_CHOICE", true);
            record.put("choice", event.data());
            write(record);
            if ("EVIDENCE".equals(event.data().get("status"))) { accountingReceipt.collectorWriteEvidence(); }
            else { accountingReceipt.collectorWrite(started); }
        } catch (IOException | RuntimeException error) {
            failure = new IOException("Unable to collect simulation choice", error);
        }
    }

    @Subscribe
    public synchronized void onAiActionExecution(final AiActionExecutionEvent event) {
        if (closed || failure != null) { return; }
        try {
            final Map<String, Object> record = scoped("AI_ACTION_EXECUTION", true);
            record.put("execution", event.data());
            write(record);
            unstartedActions.remove(event.data().get("actionId"));
        } catch (IOException | RuntimeException e) {
            failure = new IOException("Unable to collect simulation trace event AiActionExecutionEvent", e);
        }
    }

    synchronized void checkHealthy() throws IOException {
        if (failure == null && game.getEventObservationFailure() != null) {
            failure = new IOException("Unable to capture emitted game event", game.getEventObservationFailure());
        }
        if (failure != null) {
            throw failure;
        }
    }

    void executionFinished(final String status, final Throwable error) throws IOException {
        boolean finishing = false;
        try {
            synchronized (this) {
                if (closed) { return; }
                finishing = true;
                try {
                    finishOutput(status, error);
                } finally {
                    // Admission and close share this monitor; an admitted capture completes first.
                    closed = true;
                    if (observation != null) { observation.close(); }
                    abilityToStack.clear();
                    stackActions.clear();
                    completedStacks.clear();
                    unstartedActions.clear();
                    mulligansByPlayer.clear();
                }
            }
        } finally {
            // Never acquire tracker monitors while holding the collector monitor.
            if (finishing) {
                game.setRecordAiDecisions(false);
                retireCombatCaptures();
                retirePriorityCaptures();
                retireMulliganCaptures();
                game.closeEventObservations();
                for (final AiObservationAccounting source : accountingSources) { source.close(); }
                accountingReceipt.close();
                for (final AiPriorityObservationAccounting source : prioritySources) { source.close(); }
                priorityReceipt.close();
            }
        }
        checkHealthy();
    }

    List<Map<String, Object>> accountingSnapshots() {
        final List<Map<String, Object>> snapshots = new ArrayList<>();
        for (final AiObservationAccounting source : accountingSources) { snapshots.add(source.snapshot()); }
        snapshots.add(accountingReceipt.snapshot());
        return snapshots;
    }

    List<AiPriorityObservationAccounting.Snapshot> priorityAccountingSnapshots() {
        final List<AiPriorityObservationAccounting.Snapshot> snapshots = new ArrayList<>();
        for (final AiPriorityObservationAccounting source : prioritySources) { snapshots.add(source.snapshot()); }
        snapshots.add(priorityReceipt.snapshot());
        return snapshots;
    }

    private void finishOutput(final String status, final Throwable error) throws IOException {
        checkHealthy();
        // GAME_FINISHED may precede a late choice/attempt during cancellation. Only this boundary
        // establishes that an action which never started will not be attempted by the game worker.
        for (final Map<String, Object> identity : new ArrayList<>(unstartedActions.values())) {
            identity.put("status", "ABANDONED");
            identity.put("reason", "GAME_EXECUTION_ENDED");
            onAiActionExecution(new AiActionExecutionEvent(identity));
        }
        checkHealthy();
        final Map<String, Object> record = scoped("GAME_EXECUTION_FINISHED", false);
        record.put("status", status);
        if (error != null) {
            final Map<String, Object> errorRef = new LinkedHashMap<>();
            errorRef.put("type", error.getClass().getSimpleName());
            errorRef.put("message", error.getMessage() == null ? "" : error.getMessage());
            record.put("error", errorRef);
        }
        write(record);
        if (writer != null) {
            writer.flush();
        }
        if (decisionWriter != null) {
            decisionWriter.flush();
        }
    }

    synchronized long nextEventIndex() {
        return eventIndex + 1;
    }

    private void gameStarted(final GameEventGameStarted event) throws IOException {
        final var originalProcedurePermission = game.getObservationPermission();
        final Map<String, Object> record = scoped("GAME_STARTED", false);
        record.put("gameType", event.gameType().name());
        if (matchId != null) {
            record.put("matchId", matchId);
            record.put("gameInMatch", gameInMatch);
        }
        if (tournamentRound != null) {
            record.put("tournamentRound", tournamentRound);
        }
        record.put("firstPlayer", playerRef(event.firstTurn()));

        final List<Map<String, Object>> players = new ArrayList<>();
        final Set<Long> knownProcedurePlayers = new HashSet<>();
        for (final Player player : game.getPlayers()) {
            final Map<String, Object> entry = new LinkedHashMap<>();
            final Integer participantId = participantIds.get(player.getRegisteredPlayer().getPlayer());
            if (participantId != null) {
                entry.put("participantId", participantId);
            }
            entry.put("player", playerRef(player.getView()));
            knownProcedurePlayers.add(player.getId());
            players.add(entry);
        }
        record.put("players", players);
        write(record);
        if (procedurePlayers == null) {
            procedurePlayers = Set.copyOf(knownProcedurePlayers);
            procedurePermission = originalProcedurePermission;
        }
    }

    private void attackersDeclared(final GameEventAttackersDeclared event) throws IOException {
        final Map<String, Object> record = scoped("ATTACKERS_DECLARED", true);
        record.put("player", playerRef(event.player()));

        final List<Map<String, Object>> groups = new ArrayList<>();
        for (final Map.Entry<GameEntityView, Collection<CardView>> entry : event.attackersMap().asMap().entrySet()) {
            final Map<String, Object> group = new LinkedHashMap<>();
            group.put("defender", entityRef(entry.getKey()));
            final List<Map<String, Object>> attackers = new ArrayList<>();
            for (final CardView attacker : entry.getValue()) {
                attackers.add(cardRef(attacker));
            }
            group.put("attackers", attackers);
            groups.add(group);
        }
        record.put("groups", groups);
        write(record);
    }

    private void blockersDeclared(final GameEventBlockersDeclared event) throws IOException {
        final Map<String, Object> record = scoped("BLOCKERS_DECLARED", true);
        record.put("defendingPlayer", playerRef(event.defendingPlayer()));

        final List<Map<String, Object>> attackedEntities = new ArrayList<>();
        for (final Map.Entry<GameEntityView, com.google.common.collect.Multimap<CardView, CardView>> entry
                : event.blockers().entrySet()) {
            final Map<String, Object> attacked = new LinkedHashMap<>();
            attacked.put("attackedEntity", entityRef(entry.getKey()));

            final List<Map<String, Object>> blocks = new ArrayList<>();
            for (final Map.Entry<CardView, Collection<CardView>> block
                    : entry.getValue().asMap().entrySet()) {
                final Map<String, Object> blockEntry = new LinkedHashMap<>();
                blockEntry.put("attacker", cardRef(block.getKey()));
                final List<Map<String, Object>> blockers = new ArrayList<>();
                for (final CardView blocker : block.getValue()) {
                    // Forge's GameEventBlockersDeclared uses the attacker itself as a
                    // sentinel when that attacker has no blockers. Preserve the
                    // attacker's entry, but represent the actual blocker set as empty.
                    if (blocker.getId() != block.getKey().getId()) {
                        blockers.add(cardRef(blocker));
                    }
                }
                blockEntry.put("blockers", blockers);
                blocks.add(blockEntry);
            }
            attacked.put("blocks", blocks);
            attackedEntities.add(attacked);
        }
        record.put("attackedEntities", attackedEntities);
        write(record);
    }

    private void manaPoolChanged(final GameEventManaPool event) throws IOException {
        final Map<String, Object> record = scoped("MANA_POOL_CHANGED", true);
        record.put("player", playerRef(event.player()));
        record.put("change", event.mode().name());

        final Player player = findPlayer(event.player().getId());
        final List<Map<String, Object>> mana = new ArrayList<>();
        if (player != null) {
            for (final Mana floating : player.getManaPool()) {
                mana.add(manaRef(floating, null));
            }
        }
        record.put("mana", mana);
        write(record);
    }

    private void turnBegan(final GameEventTurnBegan event) throws IOException {
        final Map<String, Object> record = scoped("TURN_BEGAN", false);
        record.put("turn", event.turnNumber());
        record.put("player", playerRef(event.turnOwner()));
        write(record);
    }

    private void phaseChanged(final GameEventTurnPhase event) throws IOException {
        final Map<String, Object> record = scoped("PHASE_CHANGED", false);
        if (game.getPhaseHandler().getTurn() > 0) {
            record.put("turn", game.getPhaseHandler().getTurn());
        }
        record.put("phase", event.phase().name());
        record.put("player", playerRef(event.playerTurn()));
        write(record);
    }

    private void turnEnded() throws IOException {
        final Map<String, Object> record = scoped("TURN_ENDED", false);
        if (game.getPhaseHandler().getTurn() > 0) {
            record.put("turn", game.getPhaseHandler().getTurn());
        }
        write(record);
    }

    private void stackAdded(final GameEventSpellAbilityCast event, final AiActionReference action,
            final Map<String, Object> targetChoiceProvenance) throws IOException {
        final StackItemView item = event.si();
        final SpellAbilityStackInstance live = findStackItem(item.getId());
        if (action == null) { stackActions.remove(item.getId()); }
        else { stackActions.put(item.getId(), action); }
        completedStacks.remove(item.getId());
        if (writer == null && action == null) { return; }
        final Map<String, Object> record = scoped("STACK_ADDED", true);
        addActionReference(record, action);
        record.put("stackId", item.getId());
        record.put("abilityId", event.sa().getId());
        record.put("kind", event.sa().isSpell() ? "SPELL" : item.isTrigger() ? "TRIGGERED_ABILITY" : "ACTIVATED_ABILITY");
        record.put("copied", false);
        record.put("player", playerRef(item.getActivatingPlayer()));
        record.put("source", cardRef(item.getSourceCard()));
        record.put("finalizedTargets", SimulationTargetSnapshot.capture(live, game.getStack()));
        if (action != null) { record.put("targetChoiceProvenance", targetChoiceProvenance); }
        record.put("finalizedModes", SimulationChoiceSnapshot.modes(live));
        record.put("finalizedX", SimulationChoiceSnapshot.x(live));
        record.put("finalizedPayments", SimulationChoiceSnapshot.payments(live));

        final List<Map<String, Object>> targets = new ArrayList<>();
        if (item.getTargetCards() != null) {
            for (final CardView target : item.getTargetCards()) {
                final Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("type", "CARD");
                ref.put("card", cardRef(target));
                targets.add(ref);
            }
        }
        if (item.getTargetPlayers() != null) {
            for (final PlayerView target : item.getTargetPlayers()) {
                final Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("type", "PLAYER");
                ref.put("player", playerRef(target));
                targets.add(ref);
            }
        }
        if (!targets.isEmpty()) {
            record.put("targets", targets);
        }
        if (event.targetDescription() != null && !event.targetDescription().isEmpty()) {
            record.put("targetDescription", event.targetDescription());
        }

        if (live != null) {
            final SpellAbility sa = live.getSpellAbility();
            record.put("copied", sa.isCopied());
            abilityToStack.put(sa.getId(), item.getId());
            addCastDetails(record, sa);
        } else {
            abilityToStack.put(event.sa().getId(), item.getId());
        }
        write(record);
    }

    private void addCastDetails(final Map<String, Object> record, final SpellAbility sa) {
        final Card host = sa.getHostCard();

        if (sa.isSpell() && !sa.isCopied() && host != null && host.getCastFrom() != null) {
            record.put("castFrom", zoneRef(host.getCastFrom()));
        }

        if (sa.isCopied()) {
            if (sa.isAbility() && sa.getOriginalAbility() != null) {
                record.put("copiedFromAbilityId", sa.getOriginalAbility().getId());
            }
            if (sa.isSpell() && host != null && host.getCopiedPermanent() != null) {
                record.put("copiedFromSource", cardRef(host.getCopiedPermanent().getView()));
            }
        }

        if (!sa.isCopied() && !sa.getPayingMana().isEmpty()) {
            final List<Map<String, Object>> manaSpent = new ArrayList<>();
            for (final Mana mana : sa.getPayingMana()) {
                manaSpent.add(manaRef(mana, sa));
            }
            record.put("manaSpent", manaSpent);
        }

        final Map<String, Object> choices = new LinkedHashMap<>();
        if (sa.getXManaCostPaid() != null) {
            choices.put("x", sa.getXManaCostPaid());
        }
        if (sa.getChosenList() != null && !sa.getChosenList().isEmpty()) {
            final List<Map<String, Object>> modes = new ArrayList<>();
            for (final AbilitySub mode : sa.getChosenList()) {
                final Map<String, Object> modeRef = new LinkedHashMap<>();
                modeRef.put("abilityId", mode.getId());
                modeRef.put("description", mode.getDescription());
                modes.add(modeRef);
            }
            choices.put("modes", modes);
        }
        final List<Map<String, Object>> optionalCosts = new ArrayList<>();
        for (final OptionalCost cost : sa.getOptionalCosts()) {
            final Map<String, Object> costRef = new LinkedHashMap<>();
            costRef.put("type", cost.name());
            costRef.put("name", cost.getName());
            optionalCosts.add(costRef);
        }
        if (!optionalCosts.isEmpty()) {
            choices.put("optionalCosts", optionalCosts);
        }
        if (sa.getAlternativeCost() != null) {
            choices.put("alternativeCost", sa.getAlternativeCost().name());
        }
        if (sa.hasParam("WithoutManaCost")) {
            choices.put("withoutManaCost", true);
        }
        if (!choices.isEmpty()) {
            record.put("choices", choices);
        }
    }

    private void stackResolved(final GameEventSpellResolved event) throws IOException {
        final Long stackId = abilityToStack.get(event.spell().getId());
        final AiActionReference action = stackActions.get(stackId);
        if (writer == null && action == null) { return; }
        final Map<String, Object> record = scoped("STACK_RESOLVED", true);
        addActionReference(record, action);
        record.put("abilityId", event.spell().getId());
        if (stackId != null) {
            record.put("stackId", stackId);
        }
        record.put("source", cardRef(event.spell().getHostCard()));
        record.put("fizzled", event.hasFizzled());
        if (event.stackDescription() != null && !event.stackDescription().isEmpty()) {
            record.put("description", event.stackDescription());
        }
        write(record);
        if (action != null) { completedStacks.add(stackId); }
    }

    private void stackRemoved(final GameEventSpellRemovedFromStack event) throws IOException {
        if (event.sa() == null) {
            // MagicStack.clear emits one bulk removal without an individual ability.
            final List<Map<String, Object>> cleared = new ArrayList<>();
            for (final var entry : stackActions.entrySet()) {
                if (!abilityToStack.containsValue(entry.getKey())) { continue; }
                final Map<String, Object> action = new LinkedHashMap<>();
                action.put("stackId", entry.getKey());
                addActionReference(action, entry.getValue());
                cleared.add(action);
            }
            for (final Long stackId : abilityToStack.values()) {
                stackActions.remove(stackId);
                completedStacks.remove(stackId);
            }
            abilityToStack.clear();
            if (writer == null && cleared.isEmpty()) { return; }
            final Map<String, Object> record = scoped("STACK_CLEARED", true);
            addActionReference(record, null);
            record.put("clearedActions", cleared);
            write(record);
            return;
        }
        final Long mapped = abilityToStack.remove(event.sa().getId());
        final Long stackId = event.stackId() == null ? mapped : event.stackId();
        final AiActionReference action = stackActions.get(stackId);
        if (completedStacks.remove(stackId) || event.disposition() == GameEventSpellRemovedFromStack.Disposition.FINAL) {
            stackActions.remove(stackId);
        }
        if (writer == null && action == null) { return; }
        final Map<String, Object> record = scoped("STACK_REMOVED", true);
        addActionReference(record, action);
        record.put("abilityId", event.sa().getId());
        if (stackId != null) {
            record.put("stackId", stackId);
        }
        record.put("source", cardRef(event.sa().getHostCard()));
        write(record);
    }

    private void stackCountered(final GameEventStackCountered event) throws IOException {
        final AiActionReference action = stackActions.get(event.stackId());
        if (writer == null && action == null) { return; }
        final Map<String, Object> record = scoped("STACK_COUNTERED", true);
        addActionReference(record, action);
        record.put("stackId", event.stackId());
        record.put("abilityId", event.counteredAbility().getId());
        record.put("source", cardRef(event.counteredAbility().getHostCard()));
        record.put("cause", causeRef(event.cause()));
        write(record);
        if (abilityToStack.containsValue(event.stackId())) { completedStacks.add(event.stackId()); }
        else { stackActions.remove(event.stackId()); }
    }

    private void zoneChange(final GameEventCardChangeZone event) throws IOException {
        final Map<String, Object> record = scoped("ZONE_CHANGE", true);
        record.put("card", cardRef(event.card()));
        if (event.from() != null) {
            record.put("from", zoneRef(event.from()));
        }
        if (event.to() != null) {
            record.put("to", zoneRef(event.to()));
            if (event.to().zoneType() == ZoneType.Battlefield) {
                final Map<String, Object> battlefieldState = new LinkedHashMap<>();
                battlefieldState.put("tapped", event.card().isTapped());
                record.put("battlefieldState", battlefieldState);
            }
        }
        write(record);
    }

    private void cardDestroyed(final GameEventCardDestroyedObserved event) throws IOException {
        final Map<String, Object> record = scoped("CARD_DESTROYED", true);
        record.put("card", cardRef(event.card()));
        record.put("owner", playerRef(event.owner()));
        record.put("controller", playerRef(event.controller()));
        if (event.cause() != null) {
            record.put("cause", causeRef(event.cause()));
        }
        write(record);
    }

    private void cardControllerChanged(final GameEventCardControllerChanged event) throws IOException {
        final Map<String, Object> record = scoped("CARD_CONTROLLER_CHANGED", true);
        record.put("card", cardRef(event.card()));
        record.put("oldController", playerRef(event.oldController()));
        record.put("newController", playerRef(event.newController()));
        write(record);
    }

    private void cardsDiscarded(final GameEventCardsDiscarded event) throws IOException {
        final Map<String, Object> record = scoped("CARDS_DISCARDED", true);
        record.put("player", playerRef(event.player()));
        final List<Map<String, Object>> cards = new ArrayList<>();
        for (final CardView card : event.cards()) {
            cards.add(cardRef(card));
        }
        record.put("cards", cards);
        if (event.cause() != null) {
            record.put("cause", causeRef(event.cause()));
        }
        write(record);
    }

    private void cardsSacrificed(final GameEventCardsSacrificed event) throws IOException {
        final Map<String, Object> record = scoped("CARDS_SACRIFICED", true);
        record.put("player", playerRef(event.player()));
        final List<Map<String, Object>> cards = new ArrayList<>();
        for (final CardView card : event.cards()) {
            cards.add(cardRef(card));
        }
        record.put("cards", cards);
        if (event.cause() != null) {
            record.put("cause", causeRef(event.cause()));
        }
        write(record);
    }

    private void landPlayed(final GameEventLandPlayed event, final AiActionReference action) throws IOException {
        if (writer == null && action == null) { return; }
        final Map<String, Object> record = scoped("LAND_PLAYED", true);
        addActionReference(record, action);
        record.put("player", playerRef(event.player()));
        record.put("land", cardRef(event.land()));
        write(record);
    }

    private void librarySearched(final GameEventLibrarySearched event) throws IOException {
        final Map<String, Object> record = scoped("LIBRARY_SEARCHED", true);
        record.put("searcher", playerRef(event.searcher()));
        record.put("libraryOwner", playerRef(event.libraryOwner()));
        write(record);
    }

    private void mulligan(final GameEventMulligan event) throws IOException {
        final int count = mulligansByPlayer.merge(event.player().getId(), 1, Integer::sum);
        final Map<String, Object> record = scoped("MULLIGAN", false);
        record.put("player", playerRef(event.player()));
        record.put("mulligans", count);
        write(record);
    }

    private void startingHandFinalized(final GameEventStartingHandFinalized event) throws IOException {
        final Map<String, Object> record = scoped("STARTING_HAND_FINALIZED", false);
        record.put("player", playerRef(event.player()));
        record.put("mulligans", mulligansByPlayer.getOrDefault(event.player().getId(), 0));
        record.put("handSize", event.handSize());

        final Player player = findPlayer(event.player().getId());
        if (player != null) {
            final List<Map<String, Object>> cards = new ArrayList<>();
            for (final Card card : player.getCardsIn(ZoneType.Hand)) {
                cards.add(cardRef(card.getView()));
            }
            record.put("cards", cards);
        }
        write(record);
    }

    private void cardsDrawn(final GameEventCardsDrawn event) throws IOException {
        final Map<String, Object> record = scoped("CARDS_DRAWN", true);
        record.put("player", playerRef(event.player()));
        final List<Map<String, Object>> cards = new ArrayList<>();
        for (final CardView card : event.cards()) {
            cards.add(cardRef(card));
        }
        record.put("cards", cards);
        write(record);
    }

    private void cardsShown(final GameEventCardsShown event) throws IOException {
        final Map<String, Object> record = scoped("CARDS_SHOWN", true);
        final List<Map<String, Object>> cards = new ArrayList<>();
        for (final CardView card : event.cards()) {
            cards.add(cardRef(card));
        }
        record.put("cards", cards);
        record.put("cardOwner", playerRef(event.cardOwner()));

        final List<Map<String, Object>> viewers = new ArrayList<>();
        for (final PlayerView viewer : event.viewers()) {
            viewers.add(playerRef(viewer));
        }
        record.put("viewers", viewers);
        record.put("visibilityType", event.visibilityType().name());
        write(record);
    }

    private void scry(final GameEventScry event) throws IOException {
        final Map<String, Object> record = scoped("SCRY", true);
        record.put("player", playerRef(event.player()));
        record.put("toTop", event.toTop());
        record.put("toBottom", event.toBottom());
        write(record);
    }

    private void surveil(final GameEventSurveil event) throws IOException {
        final Map<String, Object> record = scoped("SURVEIL", true);
        record.put("player", playerRef(event.player()));
        record.put("toLibrary", event.toLibrary());
        record.put("toGraveyard", event.toGraveyard());
        write(record);
    }

    private void shuffle(final GameEventShuffle event) throws IOException {
        final Map<String, Object> record = scoped("SHUFFLE", true);
        record.put("player", playerRef(event.player()));
        write(record);
    }

    private void cardTapped(final GameEventCardTapped event) throws IOException {
        final Map<String, Object> record = scoped("CARD_TAPPED", true);
        record.put("card", cardRef(event.card()));
        record.put("tapped", event.tapped());
        write(record);
    }

    private void livesChanged(final GameEventPlayerLivesChanged event) throws IOException {
        if (event.oldLives() == event.newLives()) {
            return;
        }
        final boolean gained = event.newLives() > event.oldLives();
        final Map<String, Object> record = scoped(gained ? "LIFE_GAINED" : "LIFE_LOST", true);
        record.put("player", playerRef(event.player()));
        record.put("amount", Math.abs(event.newLives() - event.oldLives()));
        record.put("oldLife", event.oldLives());
        record.put("newLife", event.newLives());
        write(record);
    }

    private void lifePaid(final GameEventLifePaid event) throws IOException {
        final Map<String, Object> record = scoped("LIFE_PAID", true);
        record.put("player", playerRef(event.player()));
        record.put("amount", event.amount());
        record.put("cause", causeRef(event.cause()));
        write(record);
    }

    private void playerLost(final GameEventPlayerLost event) throws IOException {
        final Map<String, Object> record = scoped("PLAYER_LOST", true);
        record.put("player", playerRef(event.player()));
        if (event.lossReason() != null) {
            record.put("lossReason", event.lossReason().name());
        }
        if (event.lossSource() != null && !event.lossSource().isEmpty()) {
            record.put("lossSource", event.lossSource());
        }
        write(record);
    }

    private void cardCounters(final GameEventCardCounters event) throws IOException {
        final Map<String, Object> record = scoped("CARD_COUNTERS_CHANGED", true);
        record.put("card", cardRef(event.card()));
        record.put("counterType", event.type().toString());
        record.put("oldValue", event.oldValue());
        record.put("newValue", event.newValue());
        write(record);
    }

    private void playerCounters(final GameEventPlayerCounters event) throws IOException {
        final Map<String, Object> record = scoped("PLAYER_COUNTERS_CHANGED", true);
        record.put("player", playerRef(event.receiver()));
        record.put("counterType", event.type().toString());
        record.put("oldValue", event.oldValue());
        record.put("newValue", event.oldValue() + event.amount());
        write(record);
    }

    private void playerDamaged(final GameEventPlayerDamaged event) throws IOException {
        final Map<String, Object> record = scoped("PLAYER_DAMAGED", true);
        record.put("player", playerRef(event.target()));
        record.put("source", cardRef(event.source()));
        record.put("amount", event.amount());
        record.put("combat", event.combat());
        record.put("infect", event.infect());
        write(record);
    }

    private void entityDamaged(final GameEventEntityDamaged event) throws IOException {
        final Map<String, Object> record = scoped("ENTITY_DAMAGED", true);
        record.put("target", cardRef(event.target()));
        record.put("targetController", playerRef(event.target().getController()));
        record.put("source", cardRef(event.source()));
        record.put("sourceController", playerRef(event.source().getController()));
        record.put("amount", event.amount());
        record.put("combat", event.combat());
        write(record);
    }

    private void attachmentChanged(final GameEventCardAttachment event) throws IOException {
        final Map<String, Object> record = scoped("ATTACHMENT_CHANGED", true);
        record.put("attachment", cardRef(event.equipment()));
        if (event.oldEntity() != null) {
            record.put("from", entityRef(event.oldEntity()));
        }
        if (event.newTarget() != null) {
            record.put("to", entityRef(event.newTarget()));
        }
        write(record);
    }

    private void gameOutcome() throws IOException {
        if (game.getOutcome() == null) {
            return;
        }
        final Map<String, Object> record = scoped("GAME_OUTCOME", false);
        record.put("endReason", game.getOutcome().getWinCondition().name());
        record.put("draw", game.getOutcome().isDraw());
        record.put("lastTurnNumber", game.getOutcome().getLastTurnNumber());

        final List<Map<String, Object>> winners = new ArrayList<>();
        for (final Player player : game.getPlayers()) {
            if (player.getOutcome() != null && player.getOutcome().hasWon()) {
                final Map<String, Object> winner = new LinkedHashMap<>();
                final Integer participantId = participantIds.get(player.getRegisteredPlayer().getPlayer());
                if (participantId != null) {
                    winner.put("participantId", participantId);
                }
                winner.put("player", playerRef(player.getView()));
                winners.add(winner);
            }
        }
        record.put("winners", winners);
        write(record);
    }

    private Player findPlayer(final long playerId) {
        for (final Player player : game.getPlayers()) {
            if (player.getId() == playerId) {
                return player;
            }
        }
        return null;
    }

    private SpellAbilityStackInstance findStackItem(final long stackId) {
        for (final SpellAbilityStackInstance item : game.getStack()) {
            if (item.getId() == stackId) {
                return item;
            }
        }
        return null;
    }

    private Map<String, Object> scoped(final String type, final boolean includeContext) {
        final Map<String, Object> record = new LinkedHashMap<>();
        record.put("type", type);
        record.put("game", gameNumber);
        record.put("eventIndex", ++eventIndex);
        if (includeContext && game.getPhaseHandler().getTurn() > 0 && game.getPhaseHandler().getPlayerTurn() != null) {
            record.put("turn", game.getPhaseHandler().getTurn());
            if (game.getPhaseHandler().getPhase() != null) {
                record.put("phase", game.getPhaseHandler().getPhase().name());
            }
        }
        return record;
    }

    private void write(final Map<String, Object> record) throws IOException {
        if (writer != null) {
            writer.write(record);
        }
        if (decisionWriter != null && List.of("GAME_STARTED", "AI_DECISION", "AI_ACTION_EXECUTION", "AI_SUBORDINATE_CHOICE", "AI_MULLIGAN_PROCEDURE", "GAME_OUTCOME",
                "GAME_FINISHED", "GAME_EXECUTION_FINISHED").contains(record.get("type"))) {
            decisionWriter.write(record);
        } else if (decisionWriter != null && (record.get("actionId") != null
                || "STACK_CLEARED".equals(record.get("type")) && !((List<?>) record.get("clearedActions")).isEmpty())) {
            // Preserve the existing event and its position without exporting privileged cast details.
            final Map<String, Object> projection = new LinkedHashMap<>();
            for (final String key : List.of("type", "game", "eventIndex", "turn", "phase", "decisionId", "actionId",
                    "stackId", "abilityId", "fizzled", "clearedActions", "finalizedTargets", "finalizedModes", "finalizedX", "finalizedPayments", "targetChoiceProvenance")) {
                if (record.containsKey(key)) { projection.put(key, record.get(key)); }
            }
            decisionWriter.write(projection);
        }
    }

    private static void addActionReference(final Map<String, Object> record, final AiActionReference action) {
        record.put("decisionId", action == null ? null : action.decisionId());
        record.put("actionId", action == null ? null : action.actionId());
    }

    private static Map<String, Object> playerRef(final PlayerView player) {
        if (player == null) {
            return null;
        }
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("id", player.getId());
        ref.put("name", player.getName());
        return ref;
    }

    private static Map<String, Object> causeRef(final forge.game.spellability.SpellAbilityView ability) {
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("abilityId", ability.getId());
        ref.put("source", cardRef(ability.getHostCard()));
        return ref;
    }

    private static Map<String, Object> manaRef(final Mana mana, final SpellAbility paidAbility) {
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("payer", playerRef(mana.getPlayer().getView()));
        ref.put("color", mana.toString());
        ref.put("source", cardRef(mana.getSourceCard().getView()));
        ref.put("snow", mana.isSnow());

        if (mana.getManaAbility() == null) {
            ref.put("manaRestriction", "");
            ref.put("extraManaRestriction", "");
            ref.put("persistent", false);
            ref.put("combatOnly", false);
            ref.put("cannotCounterPaidSpell", false);
            ref.put("addsCounters", false);
            ref.put("addsKeywords", false);
            ref.put("triggersWhenSpent", false);
        } else {
            ref.put("manaRestriction", mana.getManaAbility().getManaRestrictions());
            ref.put("extraManaRestriction", mana.getManaAbility().getExtraManaRestriction());
            ref.put("persistent", mana.isPersistentMana());
            ref.put("combatOnly", mana.isCombatMana());
            ref.put("cannotCounterPaidSpell", paidAbility == null
                    ? mana.getManaAbility().isCannotCounterPaidWith()
                    : mana.addsNoCounterMagic(paidAbility));
            ref.put("addsCounters", mana.addsCounters(paidAbility));
            ref.put("addsKeywords", mana.addsKeywords(paidAbility));
            ref.put("triggersWhenSpent", mana.triggersWhenSpent());
        }
        return ref;
    }

    private static Map<String, Object> cardRef(final CardView card) {
        if (card == null) {
            return null;
        }
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("id", card.getId());
        ref.put("name", card.getName());
        // Minimal views used by detach events can lack game-piece metadata.
        final GamePieceType gamePieceType = card.getGamePieceType();
        if (gamePieceType != null) {
            ref.put("gamePieceType", gamePieceType.name());
        }
        return ref;
    }

    private static Map<String, Object> zoneRef(final ZoneView zone) {
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("zone", zone.zoneType().name());
        ref.put("player", playerRef(zone.player()));
        return ref;
    }

    private static Map<String, Object> zoneRef(final Zone zone) {
        final Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("zone", zone.getZoneType().name());
        ref.put("player", zone.getPlayer() == null ? null : playerRef(zone.getPlayer().getView()));
        return ref;
    }

    private static Map<String, Object> entityRef(final GameEntityView entity) {
        final Map<String, Object> ref = new LinkedHashMap<>();
        if (entity instanceof CardView card) {
            ref.put("type", "CARD");
            ref.put("card", cardRef(card));
        } else if (entity instanceof PlayerView player) {
            ref.put("type", "PLAYER");
            ref.put("player", playerRef(player));
        } else {
            ref.put("type", "ENTITY");
            ref.put("id", entity.getId());
            ref.put("name", entity.getName());
        }
        return ref;
    }
}
