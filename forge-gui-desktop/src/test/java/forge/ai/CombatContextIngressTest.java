package forge.ai;

import forge.game.Game;
import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.combat.Combat;
import forge.game.combat.CombatDamageRequest;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.combat.CombatOrderingRequest;
import forge.game.event.Event;
import forge.game.event.GameEventAttackersDeclared;
import forge.game.event.GameEventBlockersDeclared;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.gamesimulationtests.util.PlayerControllerForTests;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Compatibility and actual phase ingress, with real legacy implementations rather than mocked selectors. */
public class CombatContextIngressTest extends AITest {
    private static class LegacyPolicy extends PlayerControllerForTests {
        final Card attacker, blocker;
        final Player defender;
        int calls;
        String method;
        List<Object> arguments;
        Throwable failure;
        boolean nullDamage;
        final Map<Card, Integer> damageResult = new LinkedHashMap<>();

        LegacyPolicy(Game game, Player chooser, Card attacker, Card blocker, Player defender) {
            super(game, chooser, chooser.getLobbyPlayer());
            this.attacker = attacker;
            this.blocker = blocker;
            this.defender = defender;
            damageResult.put(null, 1);
        }

        private void enter(String actual, Object... args) {
            calls++;
            method = actual;
            arguments = Arrays.asList(args);
            if (failure instanceof RuntimeException runtime) { throw runtime; }
            if (failure instanceof Error error) { throw error; }
        }

        @Override public void declareAttackers(Player subject, Combat combat) {
            enter("attack", subject, combat);
            combat.addAttacker(attacker, defender);
        }
        @Override public void declareBlockers(Player subject, Combat combat) {
            enter("block", subject, combat);
            combat.addBlocker(attacker, blocker);
        }
        @Override public CardCollection orderBlockers(Card subject, CardCollection offered) {
            enter("orderBlockers", subject, offered);
            offered.remove(0);
            return offered;
        }
        @Override public CardCollection orderAttackers(Card subject, CardCollection offered) {
            enter("orderAttackers", subject, offered);
            offered.remove(0);
            return offered;
        }
        @Override public CardCollection orderBlocker(Card subject, Card added, CardCollection prior) {
            enter("insert", subject, added, prior);
            prior.add(added);
            return prior;
        }
        @Override public Map<Card, Integer> assignCombatDamage(Card subject, CardCollectionView offered,
                CardCollectionView remaining, int damage, GameEntity defender, boolean overrideOrder) {
            enter("damage", subject, offered, remaining, damage, defender, overrideOrder);
            return nullDamage ? null : damageResult;
        }
    }

    private static final class PhasePolicy extends LegacyPolicy {
        final List<CombatDeclarationRequest> requests = new ArrayList<>();
        PhasePolicy(Game game, Player chooser, Card attacker, Card blocker, Player defender) {
            super(game, chooser, attacker, blocker, defender);
        }
        @Override public void declareAttackersWithContext(Player subject, Combat combat, CombatDeclarationRequest request) {
            Assert.assertSame(request.subject(), subject);
            Assert.assertSame(request.combat(), combat);
            requests.add(request);
            super.declareAttackersWithContext(subject, combat, request);
        }
        @Override public void declareBlockersWithContext(Player subject, Combat combat, CombatDeclarationRequest request) {
            Assert.assertSame(request.subject(), subject);
            Assert.assertSame(request.combat(), combat);
            requests.add(request);
            super.declareBlockersWithContext(subject, combat, request);
        }
    }

    @DataProvider public Object[][] forwarding() {
        final List<Object[]> cases = new ArrayList<>();
        for (String method : List.of("attack", "block", "orderBlockers", "orderAttackers", "insert", "damage")) {
            for (boolean metadata : List.of(false, true)) {
                for (boolean fail : List.of(false, true)) { cases.add(new Object[] { method, metadata, fail }); }
            }
        }
        return cases.toArray(Object[][]::new);
    }

    @Test(dataProvider = "forwarding", groups = {"UnitTest", "fast"})
    public void defaultsPreserveLegacyVirtualDispatchMutationsAliasesAndExceptions(
            String method, boolean mismatchedMetadata, boolean fail) {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final Card attacker = addCardToZone("Grizzly Bears", ai, ZoneType.Battlefield);
        final Card blocker = addCardToZone("Runeclaw Bear", other, ZoneType.Battlefield);
        final Card added = addCardToZone("Llanowar Elves", other, ZoneType.Battlefield);
        final Combat combat = new Combat(ai);
        if (method.equals("block")) { combat.addAttacker(attacker, other); }
        final LegacyPolicy policy = new LegacyPolicy(game, ai, attacker, blocker, other);
        final CardCollection offered = method.equals("insert") ? new CardCollection(blocker)
                : new CardCollection(List.of(blocker, added));
        final int originalSize = offered.size();
        final CardCollection remaining = new CardCollection(attacker);
        final Throwable failure = method.equals("damage") ? new AssertionError("native error") : new IllegalStateException("native failure");
        if (fail) { policy.failure = failure; }
        // Invalid metadata is intentionally opaque to the compatibility entry, not a rules gate.
        final CombatDeclarationRequest declaration = mismatchedMetadata
                ? new CombatDeclarationRequest(null, other, other, null) : null;
        final CardCollection unreadableMetadata = new CardCollection() {
            @Override public int size() { throw new AssertionError("No request-side size query"); }
            @Override public boolean isEmpty() { throw new AssertionError("No request-side emptiness query"); }
            @Override public Iterator<Card> iterator() { throw new AssertionError("No request-side traversal or copy"); }
        };
        final CombatOrderingRequest ordering = mismatchedMetadata
                ? new CombatOrderingRequest(null, other, null, null, unreadableMetadata, null) : null;
        final CombatDamageRequest allocation = mismatchedMetadata
                ? new CombatDamageRequest(null, other, null, null, unreadableMetadata, unreadableMetadata,
                        Integer.MIN_VALUE, null, true, null) : null;
        final Object[] returned = new Object[1];
        final Runnable callback = () -> {
            switch (method) {
                case "attack" -> policy.declareAttackersWithContext(ai, combat, declaration);
                case "block" -> policy.declareBlockersWithContext(other, combat, declaration);
                case "orderBlockers" -> returned[0] = policy.orderBlockersWithContext(attacker, offered, ordering);
                case "orderAttackers" -> returned[0] = policy.orderAttackersWithContext(blocker, offered, ordering);
                case "insert" -> returned[0] = policy.orderBlockerWithContext(attacker, added, offered, ordering);
                case "damage" -> returned[0] = policy.assignCombatDamageWithContext(attacker, offered, remaining, -3, other, false, allocation);
                default -> throw new AssertionError(method);
            }
        };

        if (fail) { Assert.assertSame(Assert.expectThrows(failure.getClass(), callback::run), failure); }
        else { callback.run(); }

        Assert.assertEquals(policy.calls, 1);
        Assert.assertEquals(policy.method, method);
        Assert.assertSame(policy.arguments.get(0), method.equals("attack") ? ai : method.equals("block") ? other
                : method.equals("orderAttackers") ? blocker : attacker);
        if (mismatchedMetadata) {
            Assert.assertSame(ordering.receivedOrder(), unreadableMetadata);
            Assert.assertSame(allocation.opposition(), unreadableMetadata);
            Assert.assertSame(allocation.remaining(), unreadableMetadata);
        }
        if (fail) { Assert.assertEquals(offered.size(), originalSize, "Compatibility code mutated native input before the callback failed"); }
        else if (method.equals("attack")) { Assert.assertTrue(combat.getAttackers().contains(attacker)); }
        else if (method.equals("block")) { Assert.assertTrue(combat.getBlockers(attacker).contains(blocker)); }
        else if (method.startsWith("order")) {
            Assert.assertSame(returned[0], offered);
            Assert.assertEquals(offered, new CardCollection(added));
            Assert.assertSame(policy.arguments.get(1), offered);
        } else if (method.equals("insert")) {
            Assert.assertSame(returned[0], offered);
            Assert.assertSame(policy.arguments.get(1), added);
            Assert.assertSame(policy.arguments.get(2), offered);
            Assert.assertEquals(offered, new CardCollection(List.of(blocker, added)));
        } else {
            Assert.assertSame(returned[0], policy.damageResult);
            Assert.assertSame(policy.arguments.get(1), offered);
            Assert.assertSame(policy.arguments.get(2), remaining);
            Assert.assertEquals(policy.arguments.get(3), -3);
            Assert.assertSame(policy.arguments.get(4), other);
            Assert.assertEquals(policy.arguments.get(5), false);
        }
        game.closeEventObservations();
    }

    @DataProvider public Object[][] declarationRoles() { return new Object[][] { {false}, {true} }; }

    @Test(dataProvider = "declarationRoles", groups = {"UnitTest", "fast"})
    public void actualPhaseActionsCarryFreshRequestsWithActualChooserAndSubject(boolean delegated) {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final Card attacker = addCardToZone("Grizzly Bears", ai, ZoneType.Battlefield);
        final Card blocker = addCardToZone("Runeclaw Bear", other, ZoneType.Battlefield);
        attacker.setSickness(false);
        final PhasePolicy own = new PhasePolicy(game, ai, attacker, blocker, other);
        final PhasePolicy opponent = new PhasePolicy(game, other, attacker, blocker, other);
        ai.addController(1L, ai, own, false);
        other.addController(1L, other, opponent, false);
        if (delegated) {
            ai.addDeclaresAttackers(1L, other);
            other.addDeclaresBlockers(1L, ai);
        }
        final List<Event> events = new ArrayList<>();
        game.setRecordAiDecisions(true);
        game.observeEventEmission(events::add);

        Assert.assertTrue(game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS, null));
        final Combat combat = game.getCombat();
        Assert.assertTrue(game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_BLOCKERS, null));

        final PhasePolicy attackPolicy = delegated ? opponent : own, blockPolicy = delegated ? own : opponent;
        Assert.assertEquals(attackPolicy.requests.size(), 1);
        Assert.assertEquals(blockPolicy.requests.size(), 1);
        final CombatDeclarationRequest attack = attackPolicy.requests.get(0), block = blockPolicy.requests.get(0);
        Assert.assertNotSame(attack, block);
        Assert.assertEquals(attack.origin(), CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION);
        Assert.assertEquals(block.origin(), CombatDeclarationRequest.Origin.PHASE_BLOCK_DECLARATION);
        Assert.assertSame(attack.chooser(), delegated ? other : ai);
        Assert.assertSame(block.chooser(), delegated ? ai : other);
        Assert.assertSame(attack.subject(), ai);
        Assert.assertSame(block.subject(), other);
        Assert.assertSame(attack.combat(), combat);
        Assert.assertSame(block.combat(), combat);
        Assert.assertEquals(own.calls, 1);
        Assert.assertEquals(opponent.calls, 1);
        Assert.assertTrue(combat.getAttackers().contains(attacker));
        Assert.assertTrue(combat.getBlockers(attacker).contains(blocker));
        Assert.assertEquals(events.stream().filter(e -> e instanceof GameEventAttackersDeclared || e instanceof GameEventBlockersDeclared)
                .map(Object::getClass).toList(), List.of(GameEventAttackersDeclared.class, GameEventBlockersDeclared.class));
        Assert.assertTrue(events.stream().noneMatch(e -> e instanceof AiChoiceEvent || e instanceof AiDecisionEvent));
        Assert.assertNull(game.getEventObservationFailure());
        // Plain effect/helper calls do not inherit the last phase request.
        final Combat predicted = new Combat(ai);
        predicted.addAttacker(attacker, other);
        blockPolicy.declareBlockers(other, predicted);
        Assert.assertEquals(blockPolicy.requests.size(), 1);
        Assert.assertEquals(blockPolicy.calls, 2);
        game.closeEventObservations();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void nativeAiInsertionKeepsItsReceivedOrderAndDamageNullIsNotNormalized() {
        final Game game = initAndCreateGame();
        final Player ai = game.getPlayers().get(1), other = game.getPlayers().get(0);
        final Card attacker = addCardToZone("Shivan Dragon", ai, ZoneType.Battlefield);
        final Card first = addCardToZone("Grizzly Bears", other, ZoneType.Battlefield);
        final Card second = addCardToZone("Runeclaw Bear", other, ZoneType.Battlefield);
        final Card added = addCardToZone("Llanowar Elves", other, ZoneType.Battlefield);
        final CardCollection prior = new CardCollection(List.of(second, first));
        final CombatOrderingRequest request = new CombatOrderingRequest(
                CombatOrderingRequest.Origin.PHASE_BLOCKER_INSERTION, ai, attacker, new Combat(ai), prior, added);
        final CardCollection ordered = ai.getController().orderBlockerWithContext(attacker, added, prior, request);
        Assert.assertSame(request.receivedOrder(), prior);
        Assert.assertEquals(prior, new CardCollection(List.of(second, first)));
        Assert.assertEquals(ordered.size(), 3);
        Assert.assertTrue(ordered.contains(added));
        final CardCollection oldRelativeOrder = new CardCollection(ordered);
        oldRelativeOrder.remove(added);
        Assert.assertEquals(oldRelativeOrder, prior);
        final LegacyPolicy policy = new LegacyPolicy(game, ai, attacker, first, other);
        policy.nullDamage = true;
        Assert.assertNull(policy.assignCombatDamageWithContext(attacker, prior, null, 0, null, true, null));
        Assert.assertEquals(policy.calls, 1);
        game.closeEventObservations();
    }
}
