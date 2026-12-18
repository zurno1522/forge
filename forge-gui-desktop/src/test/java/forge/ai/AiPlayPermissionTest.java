package forge.ai;

import forge.game.Game;
import forge.game.GameEntityCounterTable;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CounterEnumType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.annotations.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

public class AiPlayPermissionTest extends AITest {
    private Card exileWithYasmin(Player ai) {
        Card yasmin = addCard("Yasmin Khan", ai);
        addCards("Island", 4, ai);
        addCard("Mountain", ai);
        addCardToZone("The Twelfth Doctor", ai, ZoneType.Library);
        ai.getGame().getAction().checkStateEffects(true);
        SpellAbility dig = yasmin.getSpellAbilities().stream()
                .filter(sa -> sa.isActivatedAbility() && sa.hasParam("DigNum")).findFirst().orElseThrow();
        dig.setActivatingPlayer(ai);
        AbilityUtils.resolve(dig);
        ai.getGame().getAction().checkStateEffects(true);
        Card doctor = ai.getCardsIn(ZoneType.Exile).getFirst();
        assertEquals(doctor.getName(), "The Twelfth Doctor");
        return doctor;
    }

    private Card addDiscount(Player ai) {
        Card discount = addCard("As Foretold", ai);
        discount.addCounterInternal(CounterEnumType.TIME, 5, ai, false, new GameEntityCounterTable(), null);
        return discount;
    }

    private List<SpellAbility> candidates(Card card, Player ai) {
        List<SpellAbility> available = ComputerUtilAbility.getSpellAbilities(new CardCollection(card), ai);
        return ComputerUtilAbility.getOriginalAndAltCostAbilities(available, ai);
    }

    @Test
    public void commanderEffectOffersEachPartnerOnceAndDoesNotGrantOtherCards() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card doctor = addCardToZone("The Thirteenth Doctor", ai, ZoneType.Command);
        Card yasmin = addCardToZone("Yasmin Khan", ai, ZoneType.Command);
        Card other = addCardToZone("The Twelfth Doctor", ai, ZoneType.Command);
        ai.addCommander(doctor);
        ai.addCommander(yasmin);
        addCards("Island", 3, ai);
        addCard("Forest", ai);
        addCard("Mountain", ai);
        game.getAction().checkStateEffects(true);

        CardCollection command = new CardCollection(List.of(doctor, yasmin, other));
        List<SpellAbility> available = ComputerUtilAbility.getSpellAbilities(command, ai);
        List<SpellAbility> casts = ComputerUtilAbility.getOriginalAndAltCostAbilities(available, ai);
        assertEquals(casts.stream().map(SpellAbility::getHostCard).toList(), List.of(doctor, yasmin));
        assertTrue(casts.stream().allMatch(SpellAbility::canPlay));
    }

    @Test
    public void oneExilePermissionYieldsOneCast() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card doctor = exileWithYasmin(ai);
        List<SpellAbility> casts = candidates(doctor, ai);
        assertEquals(casts.size(), 1, casts.toString());
        SpellAbility spell = casts.get(0);
        assertNotNull(spell.getMayPlay());
        assertTrue(spell.canPlay());
        assertEquals(spell.getPayCosts().getTotalMana().getCMC(), 5);
    }

    @Test
    public void handSpellStillExpandsItsCheaperAlternativeFirst() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card discount = addDiscount(ai);
        Card doctor = addCardToZone("The Twelfth Doctor", ai, ZoneType.Hand);
        game.getAction().checkStateEffects(true);
        List<SpellAbility> casts = candidates(doctor, ai);
        assertEquals(casts.stream().map(sa -> sa.getPayCosts().getTotalMana().getCMC()).toList(), List.of(0, 5));
        assertSame(casts.get(0).getMayPlay().getHostCard(), discount);
    }

    @Test
    public void independentDiscountRemainsAvailableAlongsideExilePermission() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card discount = addDiscount(ai);
        Card doctor = exileWithYasmin(ai);
        List<SpellAbility> grants = ComputerUtilAbility.getSpellAbilities(new CardCollection(doctor), ai);
        // MayPlay permissions come from a map. Exercise paid-first input explicitly.
        grants.sort(Comparator.comparingInt((SpellAbility sa) -> sa.getPayCosts().getTotalMana().getCMC()).reversed());
        List<SpellAbility> casts = ComputerUtilAbility.getOriginalAndAltCostAbilities(grants, ai);
        assertEquals(casts.stream().map(sa -> sa.getPayCosts().getTotalMana().getCMC()).toList(),
                List.of(0, 5), casts.toString());
        assertTrue(casts.stream().allMatch(SpellAbility::canPlay));
        assertSame(casts.get(0).getMayPlay().getHostCard(), discount);
    }

    @Test
    public void sameCostFromTwoSeparatePermanentsRetainsBothOncePerTurnChoices() {
        Player ai = initAndCreateGame().getPlayers().get(1);
        Card first = addDiscount(ai);
        Card second = addDiscount(ai);
        List<SpellAbility> casts = candidates(exileWithYasmin(ai), ai);
        assertEquals(casts.stream().map(sa -> sa.getPayCosts().getTotalMana().getCMC()).toList(), List.of(0, 0, 5));
        assertEquals(casts.stream().limit(2).map(sa -> sa.getMayPlay().getHostCard()).collect(Collectors.toSet()),
                Set.of(first, second));
    }
}
