package forge.game.mulligan;

import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.event.MulliganObservationContext;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

public class HoustonMulligan extends AbstractMulligan {

    private static final int TUCK_COUNT = 3;

    @Override
    public int handSizeAfterNextMulligan() {
        return player.getMaxHandSize();
    }

    public HoustonMulligan(Player p, boolean firstMullFree) {
        super(p, firstMullFree);
    }

    public int tuckCardsDuringMulligan() {
        return TUCK_COUNT;
    }

    public void beforeFirstMulligan() {
        player.drawCards(TUCK_COUNT);
    }

    @Override
    public void keep() {
        super.keep();
        CardCollection hand = new CardCollection(player.getCardsIn(ZoneType.Hand));
        final forge.game.player.PlayerController controller = player.getController();
        final int cardsToReturn = tuckCardsDuringMulligan();
        final var request = observationRequest(MulliganDecisionRequest.Kind.BOTTOM,
                MulliganDecisionRequest.Origin.HOUSTON_KEEP_BOTTOM, cardsToReturn, hand);
        final var observationGame = player.getGame();
        try {
            final var selected = controller.tuckCardsViaMulliganWithContext(hand, cardsToReturn, request);
            for (final Card c : selected) {
                final var returned = player.getGame().getAction().moveToLibrary(c, -1, null);
                MulliganObservationSupport.emit(observationGame, request, r -> new MulliganObservationContext.MoveReturned(r, c, returned));
            }
        } catch (RuntimeException | Error failure) {
            MulliganObservationSupport.failed(observationGame, request, failure); throw failure;
        }
        MulliganObservationSupport.emit(observationGame, request, MulliganObservationContext.BatchIterated::new);
    }

    @Override
    public boolean canMulligan() {
        return false;
    }
}
