package forge.ai.simulation;

import java.util.ArrayList;
import java.util.Arrays;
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
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * Shared pure-Java permitted observation extractor for {@code VALUE_STATE_V1} (72 features) and
 * {@code VALUE_STATE_V2} (116 features) (F2-E1-T9 / F2-E1-T10 / F5-E1-T1).
 *
 * <p>Used identically for offline {@code MAIN2} snapshot capture and live {@link FlatMonteCarloPicker}
 * leaf scoring so train/serve feature definitions cannot diverge. Reads only public table state and
 * the observing player's own private hand and visible/playable exile cards — never opponent hand
 * identities, hidden face-down cards, or any library contents.
 */
public final class ValueStateFeatures {
    public static final String CONTRACT_VERSION_V1 = "VALUE_STATE_V1";
    public static final String CONTRACT_VERSION_V2 = "VALUE_STATE_V2";
    public static final String CONTRACT_VERSION = CONTRACT_VERSION_V2;

    public static final int NUM_SEATS = 4;
    public static final int GLOBAL_FEATURES = 8;
    public static final int OWN_PRIVATE_FEATURES = 8;
    public static final int SEAT_FEATURES_V1 = 14;
    public static final int SEAT_FEATURES_V2_EXTRA = 7;
    public static final int RELATIVE_FEATURES_V2 = 16;

    public static final int V1_FEATURE_COUNT = GLOBAL_FEATURES + OWN_PRIVATE_FEATURES + NUM_SEATS * SEAT_FEATURES_V1;
    public static final int V2_FEATURE_COUNT = V1_FEATURE_COUNT + NUM_SEATS * SEAT_FEATURES_V2_EXTRA + RELATIVE_FEATURES_V2;
    public static final int FEATURE_COUNT = V2_FEATURE_COUNT;

    public static final List<String> V1_FEATURE_NAMES = buildV1FeatureNames();
    public static final List<String> V2_FEATURE_NAMES = buildV2FeatureNames();
    public static final List<String> FEATURE_NAMES = V2_FEATURE_NAMES;

    private ValueStateFeatures() {
    }

    private static List<String> buildV1FeatureNames() {
        final List<String> names = new ArrayList<>(V1_FEATURE_COUNT);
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
        final String[] seatSuffixesV1 = {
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
            for (final String suffix : seatSuffixesV1) {
                names.add("s" + k + "_" + suffix);
            }
        }
        return Collections.unmodifiableList(names);
    }

    private static List<String> buildV2FeatureNames() {
        final List<String> names = new ArrayList<>(V2_FEATURE_COUNT);
        names.addAll(V1_FEATURE_NAMES);
        final String[] seatSuffixesV2 = {
            "cmd_casts",
            "nonland_mv_sum",
            "mana_rocks_dorks",
            "noncreature_permanents",
            "creatures_with_counters",
            "untapped_blocker_power",
            "untapped_tap_abilities"
        };
        for (int k = 0; k < NUM_SEATS; k++) {
            for (final String suffix : seatSuffixesV2) {
                names.add("s" + k + "_" + suffix);
            }
        }
        names.add("opp_max_life");
        names.add("opp_min_alive_life");
        names.add("opp_sum_life");
        names.add("opp_max_power");
        names.add("opp_sum_power");
        names.add("opp_max_evasion_power");
        names.add("opp_max_nonland_mv");
        names.add("opp_max_noncreature_permanents");
        names.add("opp_max_hand_size");
        names.add("opp_cmd_in_play_sum");
        names.add("s0_life_minus_opp_max");
        names.add("s0_power_minus_opp_max");
        names.add("s0_nonland_mv_minus_opp_max");
        names.add("s0_lands_minus_opp_max");
        names.add("s0_hand_minus_opp_max");
        names.add("s0_life_share");
        return Collections.unmodifiableList(names);
    }

    /** Returns the canonical ordered feature list for a supported contract version, or throws if unsupported. */
    public static List<String> featureNamesForContract(final String contractVersion) {
        if (CONTRACT_VERSION_V2.equals(contractVersion)) {
            return V2_FEATURE_NAMES;
        }
        if (CONTRACT_VERSION_V1.equals(contractVersion)) {
            return V1_FEATURE_NAMES;
        }
        throw new IllegalArgumentException("Unsupported featureContract: " + contractVersion);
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
     * Extracts features for the requested contract version ({@code VALUE_STATE_V1} or {@code VALUE_STATE_V2}),
     * or returns {@code null} if the game is outside the supported 4-player Commander contract.
     */
    public static double[] extractForContract(final String contractVersion, final Game game, final Player observer) {
        if (CONTRACT_VERSION_V2.equals(contractVersion)) {
            return extract(game, observer);
        }
        if (CONTRACT_VERSION_V1.equals(contractVersion)) {
            return extractV1(game, observer);
        }
        throw new IllegalArgumentException("Unsupported featureContract: " + contractVersion);
    }

    /** Extracts the 72-element {@code VALUE_STATE_V1} prefix for backward compatibility with V1 checkpoints. */
    public static double[] extractV1(final Game game, final Player observer) {
        final double[] full = extract(game, observer);
        return full == null ? null : Arrays.copyOf(full, V1_FEATURE_COUNT);
    }

    /**
     * Extracts the 116-element {@code VALUE_STATE_V2} vector from {@code observer}'s strictly permitted view,
     * or returns {@code null} if the game is outside the supported 4-player Commander contract.
     */
    public static double[] extract(final Game game, final Player observer) {
        final Player[] seats = relativeSeats(game, observer);
        if (seats == null) {
            return null;
        }
        final double[] f = new double[V2_FEATURE_COUNT];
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

        // Per-seat public V1 summary (16..71) + V2 combat & non-combat engine summary (72..99)
        final boolean[] seatAlive = new boolean[NUM_SEATS];
        final double[] seatLife = new double[NUM_SEATS];
        final double[] seatHand = new double[NUM_SEATS];
        final double[] seatLands = new double[NUM_SEATS];
        final double[] seatPower = new double[NUM_SEATS];
        final double[] seatEvasion = new double[NUM_SEATS];
        final double[] seatCmdsInPlay = new double[NUM_SEATS];
        final double[] seatNonlandMv = new double[NUM_SEATS];
        final double[] seatNoncreature = new double[NUM_SEATS];

        for (int k = 0; k < NUM_SEATS; k++) {
            final Player seat = seats[k];
            if (!seat.isInGame()) {
                continue; // all V1 and V2 per-seat features remain 0.0 for eliminated seats
            }
            seatAlive[k] = true;
            final int baseV1 = GLOBAL_FEATURES + OWN_PRIVATE_FEATURES + k * SEAT_FEATURES_V1;
            final int baseV2 = V1_FEATURE_COUNT + k * SEAT_FEATURES_V2_EXTRA;

            int lands = 0;
            int untappedMana = 0;
            int nonlandPerms = 0;
            int creatures = 0;
            int powerSum = 0;
            int toughnessSum = 0;
            int evasionPowerSum = 0;
            int commandersInPlay = 0;
            int nonlandMvSum = 0;
            int manaRocksDorks = 0;
            int noncreaturePerms = 0;
            int creaturesWithCounters = 0;
            int untappedBlockerPower = 0;
            int untappedTapAbilities = 0;

            for (final Card c : seat.getCardsIn(ZoneType.Battlefield)) {
                final boolean isLand = c.isLand();
                final boolean hasManaAbility = !c.getManaAbilities().isEmpty();
                final boolean tapped = c.isTapped();
                if (isLand) {
                    lands++;
                } else {
                    nonlandPerms++;
                    nonlandMvSum += Math.max(0, c.getCMC());
                    if (hasManaAbility) {
                        manaRocksDorks++;
                    }
                    if (!c.isCreature()) {
                        noncreaturePerms++;
                    }
                    if (!tapped && (!c.isCreature() || !c.isSick()) && hasNonManaTapAbility(c)) {
                        untappedTapAbilities++;
                    }
                }
                if (!tapped && (isLand || hasManaAbility)) {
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
                    if (c.hasCounters()) {
                        creaturesWithCounters++;
                    }
                    if (!tapped) {
                        untappedBlockerPower += power;
                    }
                }
                // Count live battlefield objects directly: Player.getCommanders() retains pre-zone-change
                // Card references after Command -> Stack -> Battlefield casts create new Card instances.
                if (c.isCommander()) {
                    commandersInPlay++;
                }
            }

            final double clampedLife = clamp(seat.getLife(), -20, 200);
            final double handSize = seat.getCardsIn(ZoneType.Hand).size();
            final double clampedNonlandMv = clamp(nonlandMvSum, 0, 200);

            // V1 block (14 features)
            f[baseV1] = 1.0;
            f[baseV1 + 1] = clampedLife;
            f[baseV1 + 2] = clamp(maxCommanderDamage(seat), 0, 40);
            f[baseV1 + 3] = clamp(seat.getPoisonCounters(), 0, 20);
            f[baseV1 + 4] = handSize;
            f[baseV1 + 5] = seat.getCardsIn(ZoneType.Graveyard).size();
            f[baseV1 + 6] = lands;
            f[baseV1 + 7] = untappedMana;
            f[baseV1 + 8] = nonlandPerms;
            f[baseV1 + 9] = creatures;
            f[baseV1 + 10] = powerSum;
            f[baseV1 + 11] = toughnessSum;
            f[baseV1 + 12] = evasionPowerSum;
            f[baseV1 + 13] = commandersInPlay;

            // V2 per-seat combat + non-combat engine block (7 features)
            f[baseV2] = clamp(seat.getTotalCommanderCast(), 0, 20);
            f[baseV2 + 1] = clampedNonlandMv;
            f[baseV2 + 2] = manaRocksDorks;
            f[baseV2 + 3] = noncreaturePerms;
            f[baseV2 + 4] = creaturesWithCounters;
            f[baseV2 + 5] = untappedBlockerPower;
            f[baseV2 + 6] = untappedTapAbilities;

            seatLife[k] = clampedLife;
            seatHand[k] = handSize;
            seatLands[k] = lands;
            seatPower[k] = powerSum;
            seatEvasion[k] = evasionPowerSum;
            seatCmdsInPlay[k] = commandersInPlay;
            seatNonlandMv[k] = clampedNonlandMv;
            seatNoncreature[k] = noncreaturePerms;
        }

        // Permutation-invariant opponent & table-relative standing (100..115)
        double oppMaxLife = 0.0;
        double oppMinAliveLife = 0.0;
        double oppSumLife = 0.0;
        double oppSumPosLife = 0.0;
        double oppMaxPower = 0.0;
        double oppSumPower = 0.0;
        double oppMaxEvasion = 0.0;
        double oppMaxNonlandMv = 0.0;
        double oppMaxNoncreature = 0.0;
        double oppMaxHand = 0.0;
        double oppMaxLands = 0.0;
        double oppCmdInPlaySum = 0.0;
        boolean anyAliveOpp = false;
        for (int k = 1; k < NUM_SEATS; k++) {
            if (!seatAlive[k]) {
                continue;
            }
            if (!anyAliveOpp) {
                oppMaxLife = seatLife[k];
                oppMinAliveLife = seatLife[k];
                oppMaxPower = seatPower[k];
                oppMaxEvasion = seatEvasion[k];
                oppMaxNonlandMv = seatNonlandMv[k];
                oppMaxNoncreature = seatNoncreature[k];
                oppMaxHand = seatHand[k];
                oppMaxLands = seatLands[k];
                anyAliveOpp = true;
            } else {
                oppMaxLife = Math.max(oppMaxLife, seatLife[k]);
                oppMinAliveLife = Math.min(oppMinAliveLife, seatLife[k]);
                oppMaxPower = Math.max(oppMaxPower, seatPower[k]);
                oppMaxEvasion = Math.max(oppMaxEvasion, seatEvasion[k]);
                oppMaxNonlandMv = Math.max(oppMaxNonlandMv, seatNonlandMv[k]);
                oppMaxNoncreature = Math.max(oppMaxNoncreature, seatNoncreature[k]);
                oppMaxHand = Math.max(oppMaxHand, seatHand[k]);
                oppMaxLands = Math.max(oppMaxLands, seatLands[k]);
            }
            oppSumLife += seatLife[k];
            oppSumPosLife += Math.max(0.0, seatLife[k]);
            oppSumPower += seatPower[k];
            oppCmdInPlaySum += seatCmdsInPlay[k];
        }

        final double s0PosLife = seatAlive[0] ? Math.max(0.0, seatLife[0]) : 0.0;
        final double totalPosLife = s0PosLife + oppSumPosLife;
        final int relBase = V1_FEATURE_COUNT + NUM_SEATS * SEAT_FEATURES_V2_EXTRA;
        f[relBase] = oppMaxLife;
        f[relBase + 1] = oppMinAliveLife;
        f[relBase + 2] = oppSumLife;
        f[relBase + 3] = oppMaxPower;
        f[relBase + 4] = oppSumPower;
        f[relBase + 5] = oppMaxEvasion;
        f[relBase + 6] = oppMaxNonlandMv;
        f[relBase + 7] = oppMaxNoncreature;
        f[relBase + 8] = oppMaxHand;
        f[relBase + 9] = oppCmdInPlaySum;
        f[relBase + 10] = seatLife[0] - oppMaxLife;
        f[relBase + 11] = seatPower[0] - oppMaxPower;
        f[relBase + 12] = seatNonlandMv[0] - oppMaxNonlandMv;
        f[relBase + 13] = seatLands[0] - oppMaxLands;
        f[relBase + 14] = seatHand[0] - oppMaxHand;
        f[relBase + 15] = totalPosLife > 0.0 ? s0PosLife / totalPosLife : 0.0;
        return f;
    }

    private static boolean hasNonManaTapAbility(final Card card) {
        for (final SpellAbility sa : card.getSpellAbilities()) {
            if (sa.isActivatedAbility() && !sa.isManaAbility()
                    && sa.getPayCosts() != null && sa.getPayCosts().hasTapCost()) {
                return true;
            }
        }
        return false;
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
