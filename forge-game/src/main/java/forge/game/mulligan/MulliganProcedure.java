package forge.game.mulligan;

import forge.MulliganDefs.MulliganRule;
import forge.game.player.Player;

/** Borrowed native procedure fields at one source point; construction performs no reads or validation. */
public record MulliganProcedure(MulliganRule rule, AbstractMulligan ruleInstance, Player subject,
        Player firstPlayer, boolean firstMulliganFree, int timesMulliganed) { }
