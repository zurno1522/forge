package forge.game.mulligan;

import java.util.List;

import com.google.common.collect.Lists;

import forge.MulliganDefs;
import forge.StaticData;
import forge.game.Game;
import forge.game.GameType;
import forge.game.event.MulliganObservationContext;
import forge.game.player.Player;

public class MulliganService {
    Player firstPlayer;
    Game game;
    List<AbstractMulligan> mulligans = Lists.newArrayList();

    public MulliganService(Player player) {
        firstPlayer = player;
        game = firstPlayer.getGame();
    }

    public void perform() {
        initializeMulligans();
        runPlayerMulligans();
        runPostMulligans();
    }

    private void initializeMulligans() {
        List<Player> whoCanMulligan = Lists.newArrayList(game.getPlayers());
        int offset = whoCanMulligan.indexOf(firstPlayer);

        for (int i = 0; i < offset; i++) {
            whoCanMulligan.add(whoCanMulligan.remove(0));
        }

        boolean firstMullFree = game.getPlayers().size() > 2 || game.getRules().hasAppliedVariant(GameType.Brawl);

        for (Player player : whoCanMulligan) {
            MulliganDefs.MulliganRule rule = StaticData.instance().getMulliganRule();
            AbstractMulligan mulligan;
            switch (rule) {
                case Original:
                    mulligan = new OriginalMulligan(player, firstMullFree);
                    break;
                case Paris:
                    mulligan = new ParisMulligan(player, firstMullFree);
                    break;
                case Vancouver:
                    mulligan = new VancouverMulligan(player, firstMullFree);
                    break;
                case London:
                    mulligan = new LondonMulligan(player, firstMullFree);
                    break;
                case Houston:
                    mulligan = new HoustonMulligan(player, firstMullFree);
                    break;
                default:
                    mulligan = new VancouverMulligan(player, firstMullFree);
                    rule = MulliganDefs.MulliganRule.Vancouver;
                    break;
            }

            mulligan.initializeObservation(rule, firstPlayer);
            mulligans.add(mulligan);
            mulligan.beforeFirstMulligan();
        }
    }

    private void runPlayerMulligans() {
        boolean allKept;
        do {
            allKept = true;
            for (AbstractMulligan mulligan : mulligans) {
                if (mulligan.hasKept()) {
                    continue;
                }

                Player p = mulligan.getPlayer();

                boolean keep = true;
                MulliganDecisionRequest request = null;
                if (mulligan.canMulligan()) {
                    // Keep native receiver-before-count evaluation and the original short circuit.
                    final forge.game.player.PlayerController controller = p.getController();
                    final int cardsToReturn = mulligan.tuckCardsDuringMulligan();
                    request = mulligan.observationRequest(MulliganDecisionRequest.Kind.KEEP,
                            MulliganDecisionRequest.Origin.SERVICE_KEEP, cardsToReturn, null);
                    try { keep = controller.mulliganKeepHandWithContext(firstPlayer, cardsToReturn, request); }
                    catch (RuntimeException | Error failure) { MulliganObservationSupport.failed(game, request, failure); throw failure; }
                } else {
                    MulliganObservationSupport.forced(game, mulligan.observationProcedure());
                }

                if (game.isGameOver()) {
                    // conceded during mulligan prompt
                    MulliganObservationSupport.emit(game, request,
                            r -> new MulliganObservationContext.Close(r, MulliganObservationContext.CloseOutcome.CANCELLED));
                    return;
                }

                if (keep) {
                    try { mulligan.keep(); }
                    catch (RuntimeException | Error failure) { MulliganObservationSupport.failed(game, request, failure); throw failure; }
                    MulliganObservationSupport.emit(game, request, MulliganObservationContext.KeepApplied::new);
                    continue;
                }

                allKept = false;
                // This closes selection before redraw may ask an independent London bottom question.
                MulliganObservationSupport.emit(game, request, MulliganObservationContext.MulliganSelected::new);
                mulligan.mulligan();
            }
        } while (!allKept);
    }

    private void runPostMulligans() {
        for (AbstractMulligan mulligan : mulligans) {
            mulligan.afterMulligan();
        }
    }
}
