package forge.game.mulligan;

import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.event.MulliganObservationContext;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

public class LondonMulligan extends AbstractMulligan {
    public LondonMulligan(Player p, boolean firstMullFree) {
        super(p, firstMullFree);
    }

    @Override
    public boolean canMulligan() {
        return !kept && tuckCardsDuringMulligan() <= player.getMaxHandSize();
    }

    @Override
    public int handSizeAfterNextMulligan() {
        return player.getMaxHandSize();
    }

    @Override
    public void mulliganDraw() {
        player.drawCards(handSizeAfterNextMulligan());
        int tuckingCards = tuckCardsDuringMulligan();
        CardCollection hand = new CardCollection(player.getCardsIn(ZoneType.Hand));

        final var controller = player.getController();
        final var request = observationRequest(MulliganDecisionRequest.Kind.BOTTOM,
                MulliganDecisionRequest.Origin.LONDON_REDRAW_BOTTOM, tuckingCards, hand);
        final var observationGame = player.getGame();
        try {
            final var selected = controller.tuckCardsViaMulliganWithContext(hand, tuckingCards, request);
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
    public int tuckCardsDuringMulligan() {
        if (timesMulliganed == 0) {
            return 0;
        }

        int extraCard = firstMulliganFree ? 1 : 0;
        return timesMulliganed - extraCard;
    }
}
