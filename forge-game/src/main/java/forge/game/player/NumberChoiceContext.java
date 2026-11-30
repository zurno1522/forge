package forge.game.player;

import forge.game.spellability.SpellAbility;

/** Received native request arguments; no policy, validation or retained observation state. */
public record NumberChoiceContext(Origin origin, SpellAbility ability, Player chooser,
        int minimum, int maximum) {
    public enum Origin { DRAW_UPTO }
}
