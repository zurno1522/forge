package forge.game.mulligan;

import forge.game.GameLogEntryType;
import forge.game.event.GameEventAddLog;
import forge.game.event.GameEventStartingHandFinalized;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.Localizer;

public abstract class AbstractMulligan {
    Player player;
    int timesMulliganed = 0;
    boolean firstMulliganFree = false;
    boolean kept = false;

    // Set only by the service that selected the effective built-in rule, not inferred from a global later.
    private forge.MulliganDefs.MulliganRule observationRule;
    private Player observationFirstPlayer;

    final void initializeObservation(forge.MulliganDefs.MulliganRule rule, Player firstPlayer) {
        observationRule = rule;
        observationFirstPlayer = firstPlayer;
    }

    final MulliganProcedure observationProcedure() {
        return observationRule == null ? null : new MulliganProcedure(observationRule, this, player,
                observationFirstPlayer, firstMulliganFree, timesMulliganed);
    }

    /** Fixed field identity only: no virtual rule/count/card query or inferred startup provenance. */
    public final boolean matchesObservationProcedure(final MulliganProcedure procedure) {
        return procedure != null && procedure.ruleInstance() == this && observationRule != null
                && procedure.rule() == observationRule && procedure.subject() == player
                && procedure.firstPlayer() == observationFirstPlayer
                && procedure.firstMulliganFree() == firstMulliganFree && procedure.timesMulliganed() == timesMulliganed;
    }

    final MulliganDecisionRequest observationRequest(MulliganDecisionRequest.Kind kind,
            MulliganDecisionRequest.Origin origin, int cardsToReturn,
            forge.game.card.CardCollectionView hand) {
        final MulliganProcedure procedure = observationProcedure();
        return procedure == null ? null : new MulliganDecisionRequest(kind, origin, procedure, player, cardsToReturn, hand);
    }

    public AbstractMulligan(Player p, boolean firstMullFree) {
        player = p;
        firstMulliganFree = firstMullFree;
    }

    public Player getPlayer() { return player; }

    public void beforeFirstMulligan() {}
    public abstract boolean canMulligan();
    public abstract int handSizeAfterNextMulligan();

    public int tuckCardsDuringMulligan() {
        return 0;
    }

    public void mulligan() {
        CardCollection toMulligan = new CardCollection(player.getCardsIn(ZoneType.Hand));
        if (toMulligan.isEmpty()) return;
        revealPreMulligan(toMulligan);
        for (final Card c : toMulligan) {
            player.getGame().getAction().moveToLibrary(c, null);
        }
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
        player.shuffle(null);
        timesMulliganed++;
        mulliganDraw();
        player.onMulliganned();
    }

    public void keep() {
        kept = true;
    }

    public boolean hasKept() {
        return kept;
    }

    public void revealPreMulligan(CardCollection toMulligan) {}

    public void mulliganDraw() {
        player.drawCards(handSizeAfterNextMulligan());
    }

    public void afterMulligan() {
        final int handSize = player.getZone(ZoneType.Hand).size();
        player.getGame().fireEvent(new GameEventAddLog(GameLogEntryType.MULLIGAN, Localizer.getInstance().getMessage("lblPlayerKeepNCardsHand", player.getName(), String.valueOf(handSize))));
        player.getGame().fireEvent(new GameEventStartingHandFinalized(player, handSize));
    }
}
