package forge.ai;

import forge.game.ObservationPermission;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.player.Player;
import forge.game.player.ResolutionChoice;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.game.zone.ZoneType;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Diagnostic facts for one optional sacrifice. Raw witnesses live only for this effect iteration. */
final class AiOptionalSacrifice extends AiChoiceRecorder.Operation implements ResolutionChoice<CardCollectionView> {
    private final Player chooser;
    private final ObservationPermission control;
    private final Map<Card, Map<String, Object>> witnesses = new IdentityHashMap<>();
    private List<Map<String, Object>> eligible;
    private List<Map<String, Object>> proposed;
    private List<Map<String, Object>> submitted;
    private List<Map<String, Object>> returned;
    private boolean confirmed;
    private String selector;

    static boolean resolving(Player player, SpellAbility ability) {
        var stack = player.getGame().getStack();
        SpellAbility resolving = stack.getResolvingAbility();
        if (!stack.isResolving() || resolving == null) { return false; }
        if (resolving instanceof WrappedAbility wrapped) { resolving = wrapped.getWrappedAbility(); }
        return ability.getRootAbility() == resolving;
    }

    AiOptionalSacrifice(Player chooser, SpellAbility ability, int maximum, CardCollectionView pool) {
        super(chooser);
        this.chooser = chooser;
        control = chooser.getObservationControlPermission();
        start(chooser, ability, "OPTIONAL_PERMANENT_SACRIFICE", () -> {
            var options = new LinkedHashMap<String, Object>();
            options.put("version", 1);
            options.put("affectedPlayerId", chooser.getId());
            var activator = ability.getActivatingPlayer();
            options.put("activatingPlayerId", activator == null ? null : activator.getId());
            options.put("minimum", 0);
            options.put("maximum", maximum);
            eligible = snapshot(pool, true);
            options.put("eligible", eligible);
            return options;
        });
    }

    private List<Map<String, Object>> snapshot(CardCollectionView cards, boolean initial) {
        if (!open() || !control.isOpen() || cards == null || cards.size() > AiTargetChoiceRecorder.MAX_REFERENCES) { return null; }
        var battlefield = chooser.getZone(ZoneType.Battlefield);
        var current = battlefield.getCards(false);
        var result = new ArrayList<Map<String, Object>>();
        for (Card card : cards) {
            if (!open() || !control.isOpen() || result.size() == AiTargetChoiceRecorder.MAX_REFERENCES
                    || card == null || card.isLKI() || card.getGame() != chooser.getGame()
                    || card.getZone() != battlefield || !current.contains(card) || current.get(card) != card
                    || card.isFaceDown() || !card.getView().canBeShownTo(chooser.getView())) { return null; }
            var ref = AiTargetChoiceRecorder.reference(card);
            if (initial) {
                if (witnesses.put(card, ref) != null) { return null; }
            } else if (!ref.equals(witnesses.get(card))) { return null; }
            result.add(ref);
        }
        return result;
    }

    @Override public void confirmed(boolean answer, CardCollectionView pool) {
        capture(() -> {
            if (eligible == null || !eligible.equals(snapshot(pool, false))) { eligible = null; return; }
            confirmed = answer;
            if (!answer) { selector = "SKIPPED"; }
        });
    }

    @Override public void proposed(CardCollectionView selection) {
        capture(() -> {
            if (eligible == null) { return; }
            selector = selection == null ? "NULL_RETURN" : "RETURNED";
            proposed = snapshot(selection, false);
            if (selection != null && proposed == null) { selector = null; }
        });
    }

    @Override public void submitted(CardCollectionView batch) {
        capture(() -> {
            if (selector != null) { submitted = snapshot(batch, false); }
        });
    }

    @Override public void returned(CardCollectionView result) {
        capture(() -> {
            if (submitted == null || result == null || result.size() > AiTargetChoiceRecorder.MAX_REFERENCES) { return; }
            var refs = new ArrayList<Map<String, Object>>();
            for (Card card : result) {
                // A new object with the same ID after a zone move is not proof of correspondence.
                var ref = witnesses.get(card);
                if (!open() || ref == null || !submitted.contains(ref)) { return; }
                refs.add(ref);
            }
            returned = refs;
        });
    }

    @Override Object selection() {
        if (!control.isOpen() || selector == null) { return null; }
        var answer = new LinkedHashMap<String, Object>();
        answer.put("confirmed", confirmed);
        answer.put("selector", selector);
        answer.put("proposed", proposed);
        answer.put("submitted", submitted);
        answer.put("returned", returned);
        return answer;
    }
}
