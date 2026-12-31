package forge.ai.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import forge.game.Game;
import forge.game.GameType;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

/**
 * Shared pure-Java permitted observation extractor for {@code VALUE_STATE_V1} (F2-E1-T9 / F5-E1-T1).
 *
 * <p>Used identically for offline {@code MAIN2} snapshot capture and live {@link FlatMonteCarloPicker}
 * leaf scoring so train/serve feature definitions cannot diverge. Reads only public table state and
 * the observing player's own private hand and visible/playable exile cards — never opponent hand
 * identities, hidden face-down cards, or any library contents.
 */
public final class ValueStateFeatures {
    public static final String CONTRACT_VERSION = "VALUE_STATE_V1";
    public static final int NUM_SEATS = 4;
    public static final int GLOBAL_FEATURES = 8;
    public static final int OWN_PRIVATE_FEATURES = 8;
    public static final int SEAT_FEATURES = 14;
    public static final int FEATURE_COUNT = GLOBAL_FEATURES + OWN_PRIVATE_FEATURES + NUM_SEATS * SEAT_FEATURES;
    public static final List<String> FEATURE_NAMES = buildFeatureNames();

    private ValueStateFeatures() {
    }

    private static List<String> buildFeatureNames() {
        final List<String> names = new ArrayList<>(FEATURE_COUNT);
        names.add("turn_number");
        names.add("is_own_turn");
        names.add("active_seat_offset");
        names.add("phase_code");
        names.add("alive_players");
        names.add("stack_size");
        names.add("own_hand_nonland_count");
        names.add("own_hand_avg_cmc");
        names.add("own_hand_lands");
        names.add("own_hand_creatures");
        names.add("own_hand_instants_flash");
        names.add("own_hand_sorceries");
        names.add("own_hand_ramp_artifacts_enchantments");
        names.add("own_hand_castable_now");
        names.add("own_exile_visible_count");
        names.add("own_exile_playable_count");
        final String[] seatSuffixes = {
            "in_game",
            "life",
            "max_cmd_dmg_taken",
            "poison",
            "hand_size",
            "graveyard_size",
            "lands_total",
            "untapped_mana_sources",
            "nonland_permanents",
            "creature_count",
            "creature_power_sum",
            "creature_toughness_sum",
            "evasion_power_sum",
            "commanders_in_play"
        };
        for (int k = 0; k < NUM_SEATS; k++) {
            for (final String suffix : seatSuffixes) {
                names.add("s" + k + "_" + suffix);
            }
        }
        return Collections.unmodifiableList(names);
    }

    /** Returns true iff {@code game} is a supported 4-player Commander game containing {@code observer}. */
    public static boolean isSupported(final Game game, final Player observer) {
        if (game == null || observer == null || game.getRules() == null
                || !game.getRules().hasAppliedVariant(GameType.Commander)) {
            return false;
        }
        final var players = game.getRegisteredPlayers();
        return players.size() == NUM_SEATS && players.contains(observer);
    }

    /** Returns the 4 registered seats ordered clockwise starting at {@code observer}, or null if unsupported. */
    public static Player[] relativeSeats(final Game game, final Player observer) {
        if (!isSupported(game, observer)) {
            return null;
        }
        final var players = game.getRegisteredPlayers();
        final int offset = players.indexOf(observer);
        final Player[] ordered = new Player[NUM_SEATS];
        for (int k = 0; k < NUM_SEATS; k++) {
            ordered[k] = players.get((offset + k) % NUM_SEATS);
        }
        return ordered;
    }

    /**
     * Extracts the 72-element {@code VALUE_STATE_V1} vector from {@code observer}'s strictly permitted view,
     * or returns {@code null} if the game is outside the supported 4-player Commander contract.
     */
    public static double[] extract(final Game game, final Player observer) {
        final Player[] seats = relativeSeats(game, observer);
        if (seats == null) {
            return null;
        }
        final double[] f = new double[FEATURE_COUNT];
        final var ph = game.getPhaseHandler();
        final Player active = ph.getPlayerTurn();

        int activeOffset = 0;
        int alive = 0;
        for (int k = 0; k < NUM_SEATS; k++) {
            if (seats[k].isInGame()) {
                alive++;
            }
            if (seats[k].equals(active)) {
                activeOffset = k;
            }
        }

        // Compute observer's battlefield mana source count for own_hand_castable_now.
        int ownManaSources = 0;
        if (observer.isInGame()) {
            for (final Card c : observer.getCardsIn(ZoneType.Battlefield)) {
                if (c.isLand() || !c.getManaAbilities().isEmpty()) {
                    ownManaSources++;
                }
            }
        }

        // Observer's own hand (private to observer only).
        int handLands = 0;
        int handNonlands = 0;
        int handCreatures = 0;
        int handInstantsFlash = 0;
        int handSorceries = 0;
        int handArtifactsEnchPw = 0;
        int handCastableNow = 0;
        double handNonlandCmcSum = 0.0;
        if (observer.isInGame()) {
            final CardCollectionView ownHand = observer.getCardsIn(ZoneType.Hand);
            for (final Card c : ownHand) {
                if (c.isLand()) {
                    handLands++;
                    continue;
                }
                handNonlands++;
                final int cmc = Math.max(0, c.getCMC());
                handNonlandCmcSum += cmc;
                if (cmc <= ownManaSources) {
                    handCastableNow++;
                }
                if (c.isCreature()) {
                    handCreatures++;
                }
                if (c.isInstant() || c.hasKeyword(Keyword.FLASH)) {
                    handInstantsFlash++;
                }
                if (c.isSorcery()) {
                    handSorceries++;
                }
                if (c.isArtifact() || c.isEnchantment() || c.isPlaneswalker()) {
                    handArtifactsEnchPw++;
                }
            }
        }

        // Observer's exile cards visible and playable by observer (e.g., Yasmin Khan impulse exile, foretell, plot).
        int ownExileVisible = 0;
        int ownExilePlayable = 0;
        if (observer.isInGame()) {
            for (final Card c : observer.getCardsIn(ZoneType.Exile)) {
                if (!c.getView().canBeShownTo(observer.getView())) {
                    continue;
                }
                ownExileVisible++;
                if (isExilePlayableBy(c, observer)) {
                    ownExilePlayable++;
                }
            }
        }

        // Global table context (0..7)
        f[0] = clamp(ph.getTurn(), 0, 100);
        f[1] = observer.equals(active) ? 1.0 : 0.0;
        f[2] = activeOffset;
        f[3] = phaseCode(ph.getPhase());
        f[4] = alive;
        f[5] = game.getStack().size();
        f[6] = handNonlands;
        f[7] = handNonlands > 0 ? handNonlandCmcSum / handNonlands : 0.0;

        // Observer-private hand & exile summary (8..15)
        f[8] = handLands;
        f[9] = handCreatures;
        f[10] = handInstantsFlash;
        f[11] = handSorceries;
        f[12] = handArtifactsEnchPw;
        f[13] = handCastableNow;
        f[14] = ownExileVisible;
        f[15] = ownExilePlayable;

        // Per-seat public summary (16..71)
        for (int k = 0; k < NUM_SEATS; k++) {
            final Player seat = seats[k];
            if (!seat.isInGame()) {
                continue; // all 14 features remain 0.0 for eliminated seats
            }
            final int base = GLOBAL_FEATURES + OWN_PRIVATE_FEATURES + k * SEAT_FEATURES;
            int lands = 0;
            int untappedMana = 0;
            int nonlandPerms = 0;
            int creatures = 0;
            int powerSum = 0;
            int toughnessSum = 0;
            int evasionPowerSum = 0;
            int commandersInPlay = 0;
            for (final Card c : seat.getCardsIn(ZoneType.Battlefield)) {
                final boolean isLand = c.isLand();
                if (isLand) {
                    lands++;
                } else {
                    nonlandPerms++;
                }
                if (!c.isTapped() && (isLand || !c.getManaAbilities().isEmpty())) {
                    untappedMana++;
                }
                if (c.isCreature()) {
                    creatures++;
                    final int power = Math.max(0, c.getNetPower());
                    final int toughness = Math.max(0, c.getNetToughness());
                    powerSum += power;
                    toughnessSum += toughness;
                    if (hasEvasion(c)) {
                        evasionPowerSum += power;
                    }
                }
                // Count live battlefield objects directly: Player.getCommanders() retains pre-zone-change
                // Card references after Command -> Stack -> Battlefield casts create new Card instances.
                if (c.isCommander()) {
                    commandersInPlay++;
                }
            }
            f[base] = 1.0;
            f[base + 1] = clamp(seat.getLife(), -20, 200);
            f[base + 2] = clamp(maxCommanderDamage(seat), 0, 40);
            f[base + 3] = clamp(seat.getPoisonCounters(), 0, 20);
            f[base + 4] = seat.getCardsIn(ZoneType.Hand).size();
            f[base + 5] = seat.getCardsIn(ZoneType.Graveyard).size();
            f[base + 6] = lands;
            f[base + 7] = untappedMana;
            f[base + 8] = nonlandPerms;
            f[base + 9] = creatures;
            f[base + 10] = powerSum;
            f[base + 11] = toughnessSum;
            f[base + 12] = evasionPowerSum;
            f[base + 13] = commandersInPlay;
        }
        return f;
    }

    private static boolean isExilePlayableBy(final Card card, final Player observer) {
        if (!card.mayPlay(observer).isEmpty()) {
            return true;
        }
        return (card.isForetold() || card.isPlotted()) && !card.enteredThisTurn();
    }

    private static boolean hasEvasion(final Card c) {
        return c.hasKeyword(Keyword.FLYING)
                || c.hasKeyword(Keyword.TRAMPLE)
                || c.hasKeyword(Keyword.MENACE)
                || c.hasKeyword(Keyword.SHADOW);
    }

    private static int maxCommanderDamage(final Player seat) {
        int max = 0;
        for (final Map.Entry<Card, Integer> entry : seat.getCommanderDamage()) {
            final Integer dmg = entry.getValue();
            if (dmg != null && dmg > max) {
                max = dmg;
            }
        }
        return max;
    }

    private static double phaseCode(final PhaseType phase) {
        if (phase == null || phase.isBefore(PhaseType.MAIN1)) {
            return 0.0;
        }
        if (phase == PhaseType.MAIN1) {
            return 1.0;
        }
        if (phase.isBefore(PhaseType.MAIN2)) {
            return 2.0;
        }
        if (phase == PhaseType.MAIN2) {
            return 3.0;
        }
        return 4.0;
    }

    private static double clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }
}
