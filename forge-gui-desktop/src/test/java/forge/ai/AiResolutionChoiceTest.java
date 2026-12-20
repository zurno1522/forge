package forge.ai;

import forge.deck.Deck;
import forge.game.Game;
import forge.game.GameRules;
import forge.game.GameStage;
import forge.game.GameType;
import forge.game.Match;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.phase.PhaseType;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.player.RegisteredPlayer;
import forge.game.spellability.SpellAbility;
import org.mockito.Mockito;
import forge.game.ability.AbilityFactory;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.DataProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AiResolutionChoiceTest extends AITest {
    private static final String FANDANIEL = "Fandaniel, Telophoroi Ascian";

    private List<Map<String, Object>> record(Game game) {
        List<Map<String, Object>> events = new ArrayList<>();
        game.observeEventEmission(e -> {
            if (e instanceof AiChoiceEvent c) { events.add(c.data()); }
        });
        game.setRecordAiDecisions(true);
        return events;
    }

    private List<Map<String, Object>> starts(List<Map<String, Object>> events) {
        return events.stream().filter(e -> "RESOLUTION_CHOICE".equals(e.get("choiceType"))).toList();
    }

    private Map<?, ?> answer(List<Map<String, Object>> events, Map<String, Object> start) {
        var rows = events.stream().filter(e -> start.get("choiceId").equals(e.get("choiceId"))).toList();
        Assert.assertEquals(rows.size(), 2);
        Assert.assertEquals(rows.get(1).get("status"), "COMPLETED");
        return (Map<?, ?>) rows.get(1).get("selection");
    }

    @DataProvider public Object[][] captureModes() { return new Object[][] {{true}, {false}}; }

    @Test(dataProvider = "captureModes", groups = {"UnitTest", "fast"})
    public void oneFandanielTriggerThreeDifferentOpportunities(boolean enabled) {
        var players = new ArrayList<RegisteredPlayer>();
        for (String name : List.of("safe", "source", "lethal", "empty")) {
            players.add(new RegisteredPlayer(new Deck()).setPlayer(new LobbyPlayerAi(name, null)));
        }
        var rules = new GameRules(GameType.Constructed);
        Game game = new Game(players, rules, new Match(rules, players, "Fandaniel"));
        game.setAge(GameStage.Play);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, game.getPlayers().get(1));
        game.getPhaseHandler().onStackResolved();
        Player empty = game.getPlayers().get(3);
        empty.setLife(20, null);
        Player source = game.getPlayers().get(1);
        Player safe = game.getPlayers().get(0);
        Player lethal = game.getPlayers().get(2);
        for (Player p : game.getPlayers()) {
            p.setTeam(Math.toIntExact(p.getId()));
            fillLibrary(p, 15);
        }
        safe.setLife(13, null);
        lethal.setLife(8, null);
        Card host = addCard(FANDANIEL, source);
        for (int i = 0; i < 4; i++) { addCardToZone("Ponder", source, ZoneType.Graveyard); }
        Card kept = addCard("Grizzly Bears", safe);
        Card given = addCard("Runeclaw Bear", lethal);
        var events = record(game);
        game.setRecordAiDecisions(enabled);
        playUntilNextTurn(game);
        Assert.assertEquals(empty.getLife(), 12);
        Assert.assertFalse(host.getRemembered().iterator().hasNext());
        Assert.assertEquals(safe.getLife(), 5);
        Assert.assertEquals(lethal.getLife(), 8);
        Assert.assertTrue(kept.isInPlay());
        Assert.assertTrue(lethal.getZone(ZoneType.Graveyard).contains(given));
        var starts = starts(events);
        if (!enabled) { Assert.assertTrue(events.isEmpty()); return; }
        Assert.assertEquals(starts.size(), 3);
        var noCards = starts.stream().filter(e -> e.get("chooserPlayerId").equals(empty.getId())).findFirst().orElseThrow();
        Assert.assertEquals(((Map<?, ?>) noCards.get("options")).get("eligible"), List.of());
        Assert.assertEquals(answer(events, noCards).get("proposed"), List.of());
        Assert.assertNotEquals(starts.get(0).get("choiceId"), starts.get(1).get("choiceId"));
        Assert.assertNotNull(starts.get(0).get("resolvingAbilityId"));
        Assert.assertEquals(starts.get(0).get("resolvingAbilityId"), starts.get(1).get("resolvingAbilityId"));
        for (Player p : List.of(safe, lethal)) {
            var start = starts.stream().filter(e -> e.get("chooserPlayerId").equals(p.getId())).findFirst().orElseThrow();
            Assert.assertEquals(start.get("stage"), "RESOLUTION");
            var options = (Map<?, ?>) start.get("options");
            Assert.assertEquals(options.get("activatingPlayerId"), source.getId());
            Assert.assertEquals(options.get("affectedPlayerId"), p.getId());
            var eligible = (List<?>) options.get("eligible");
            Assert.assertEquals(eligible.size(), 1);
            Assert.assertEquals(((Map<?, ?>) eligible.get(0)).get("id"), (p == safe ? kept : given).getId());
            var result = answer(events, start);
            Assert.assertEquals(result.get("confirmed"), true);
            Assert.assertEquals(result.get("selector"), "RETURNED");
            Assert.assertEquals(result.get("proposed"), p == safe ? List.of() : eligible);
            Assert.assertEquals(result.get("submitted"), result.get("proposed"));
            if (p == safe) { Assert.assertEquals(result.get("returned"), List.of()); }
        }
        Assert.assertNull(game.getEventObservationFailure());
    }
    private SpellAbility sacrifice(Player player) {
        var ability = AbilityFactory.getAbility("AB$ Sacrifice | Cost$ 0 | Defined$ You | SacValid$ Creature | Optional$ True",
                addCard("Forest", player));
        ability.setActivatingPlayer(player);
        return ability;
    }

    private void resolve(Game game, SpellAbility ability) {
        game.getStack().addAndUnfreeze(ability);
        game.getStack().resolveStack();
    }

    @Test(groups = {"UnitTest", "fast"})
    public void braidsAsksAgainForEachOpponentWithoutBorrowingParent() {
        Game game = initAndCreateThreePlayerGame();
        for (Player p : game.getPlayers()) {
            p.setTeam(Math.toIntExact(p.getId()));
            fillLibrary(p, 15);
        }
        Player source = game.getPlayers().get(1);
        addCard("Braids, Arisen Nightmare", source);
        addCard("Ichor Wellspring", source);
        var events = record(game);
        playUntilNextTurn(game);
        var starts = starts(events);
        Assert.assertEquals(starts.size(), 3);
        Assert.assertEquals(starts.get(0).get("chooserPlayerId"), source.getId());
        Assert.assertEquals(starts.stream().map(e -> e.get("chooserPlayerId")).distinct().count(), 3L);
        for (var start : starts) {
            Assert.assertNull(start.get("parentChoiceId"));
            Assert.assertEquals(start.get("resolvingAbilityId"), starts.get(0).get("resolvingAbilityId"));
            Assert.assertNotNull(answer(events, start));
        }
    }

    @Test(groups = {"UnitTest", "fast"})
    public void giantOpportunityWithInsufficientFoodStillCreatesThreeFood() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        Card giant = addCardToZone("Giant Opportunity", player, ZoneType.Hand);
        var spell = giant.getSpellAbilities().get(0);
        spell.setActivatingPlayer(player);
        var events = record(game);
        resolve(game, spell);
        var battlefield = player.getCardsIn(ZoneType.Battlefield);
        Assert.assertEquals(battlefield.size(), 3);
        for (Card food : battlefield) { Assert.assertTrue(food.isToken() && food.getType().hasSubtype("Food")); }
        Assert.assertTrue(starts(events).isEmpty());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void hiddenMemberWithholdsTheEntirePoolAndAnswer() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        addCard("Grizzly Bears", player);
        Assert.assertTrue(addCard("Runeclaw Bear", player).turnFaceDown(true));
        var events = record(game);
        resolve(game, sacrifice(player));
        var start = starts(events).get(0);
        Assert.assertNull(((Map<?, ?>) start.get("options")).get("eligible"));
        Assert.assertNull(answer(events, start));
        Assert.assertNull(game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void hiddenSourceDoesNotDiscloseEvenTheChoiceFamily() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        var ability = sacrifice(player);
        Assert.assertTrue(ability.getHostCard().turnFaceDown(true));
        var events = record(game);
        game.getStack().addAndUnfreeze(ability);
        long resolvingId = game.getStack().peekAbility().getId();
        game.getStack().resolveStack();
        Assert.assertTrue(starts(events).isEmpty());
        var start = events.stream().filter(e -> "MASKED_CHOICE".equals(e.get("choiceType"))
                && e.get("abilityId").equals(resolvingId)).findFirst().orElseThrow();
        Assert.assertEquals(start.get("options"), Map.of("coverage", "MASKED"));
        Assert.assertEquals(((Map<?, ?>) start.get("entryLocation")).get("reason"), "HIDDEN");
        Assert.assertNull(answer(events, start));
    }

    @Test(groups = {"UnitTest", "fast"})
    public void declineSkipsSelectorButApplicationStillReceivesAnEmptyBatch() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        var events = record(game);
        var pool = new CardCollection(addCard("Grizzly Bears", player));
        var observer = new AiOptionalSacrifice(player, sacrifice(player), 1, pool);
        observer.confirmed(false, pool);
        observer.submitted(CardCollection.EMPTY);
        observer.returned(CardCollection.EMPTY);
        observer.finish(true);
        var result = answer(events, starts(events).get(0));
        Assert.assertEquals(result.get("confirmed"), false);
        Assert.assertEquals(result.get("selector"), "SKIPPED");
        Assert.assertNull(result.get("proposed"));
        Assert.assertEquals(result.get("submitted"), List.of());
        Assert.assertEquals(result.get("returned"), List.of());
    }

    @DataProvider public Object[][] lostBindings() {
        return new Object[][] {{"REENTER"}, {"FOREIGN"}, {"CONTROL"}, {"FAILURE"}};
    }

    @Test(dataProvider = "lostBindings", groups = {"UnitTest", "fast"})
    public void adapterRequiresCurrentWitnessesThroughoutSelection(String change) {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        Card bear = addCard("Grizzly Bears", player);
        var pool = new CardCollection(bear);
        var events = record(game);
        var observer = new AiOptionalSacrifice(player, sacrifice(player), 1, pool);
        observer.confirmed(true, pool);
        var failure = new IllegalStateException("projection failure");
        CardCollectionView proposal = pool;
        switch (change) {
            case "REENTER" -> {
                Card moved = game.getAction().moveTo(player.getZone(ZoneType.Exile), bear, null);
                Card back = game.getAction().moveTo(player.getZone(ZoneType.Battlefield), moved, null);
                Assert.assertEquals(back.getId(), bear.getId());
                proposal = new CardCollection(back);
            }
            case "FOREIGN" -> {
                Card other = addCard("Grizzly Bears", initAndCreateGame().getPlayers().get(1));
                Assert.assertEquals(other.getId(), bear.getId());
                proposal = new CardCollection(other);
            }
            case "CONTROL" -> {
                var other = game.getPlayers().get(0);
                player.addController(100L, other, other.getController(), false);
                player.removeController(100L, false);
            }
            case "FAILURE" -> {
                proposal = Mockito.mock(CardCollectionView.class);
                Mockito.when(proposal.size()).thenThrow(failure);
            }
        }
        observer.proposed(proposal);
        observer.finish(true);
        Assert.assertNull(answer(events, starts(events).get(0)));
        Assert.assertSame(game.getEventObservationFailure(), change.equals("FAILURE") ? failure : null);
    }

    @Test(dataProvider = "captureModes", groups = {"UnitTest", "fast"})
    public void interruptedProjectionCannotDropAnOpenTerminalOrResumeWithPartialFacts(boolean clearBeforeFinish) {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        var pool = new CardCollection(addCard("Grizzly Bears", player));
        var events = record(game);
        var observer = new AiOptionalSacrifice(player, sacrifice(player), 1, pool);
        try {
            Thread.currentThread().interrupt();
            observer.confirmed(true, pool);
            Assert.assertTrue(Thread.currentThread().isInterrupted());
            if (clearBeforeFinish) { Thread.interrupted(); }
            observer.proposed(pool);
            observer.submitted(pool);
            observer.returned(pool);
            observer.finish(true);
            Assert.assertEquals(Thread.currentThread().isInterrupted(), !clearBeforeFinish);
        } finally { Thread.interrupted(); }
        Assert.assertNull(answer(events, starts(events).get(0)));
        Assert.assertNull(game.getEventObservationFailure());
    }

    @Test(groups = {"UnitTest", "fast"})
    public void recordingClosedAndReopenedDuringStartNeverPublishesAnOldTerminal() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        var events = record(game);
        game.observeEventEmission(e -> {
            if (e instanceof AiChoiceEvent c && "RESOLUTION_CHOICE".equals(c.data().get("choiceType"))) {
                game.setRecordAiDecisions(false);
                game.setRecordAiDecisions(true);
            }
        });
        resolve(game, sacrifice(player));
        var id = starts(events).get(0).get("choiceId");
        Assert.assertEquals(events.stream().filter(e -> id.equals(e.get("choiceId"))).count(), 1L);
    }

    @Test(groups = {"UnitTest", "fast"})
    public void replacedControllerThrowsOnceAndOriginalFailureEscapes() {
        Game game = initAndCreateGame();
        Player player = game.getPlayers().get(1);
        var failure = new IllegalArgumentException("original callback");
        var replacement = new PlayerControllerAi(game, player, player.getLobbyPlayer()) {
            int calls;
            @Override public boolean confirmAction(SpellAbility sa, PlayerActionConfirmMode mode, String message,
                    List<String> options, Card card, Map<String, Object> params) {
                calls++;
                throw failure;
            }
        };
        var events = record(game);
        game.observeEventEmission(e -> {
            if (e instanceof AiChoiceEvent c && "RESOLUTION_CHOICE".equals(c.data().get("choiceType"))) {
                player.addController(101L, player, replacement, false);
            }
        });
        Assert.assertSame(Assert.expectThrows(IllegalArgumentException.class, () -> resolve(game, sacrifice(player))), failure);
        Assert.assertEquals(replacement.calls, 1);
        var id = starts(events).get(0).get("choiceId");
        var end = events.stream().filter(e -> id.equals(e.get("choiceId")) && "ERROR".equals(e.get("status"))).findFirst().orElseThrow();
        Assert.assertNull(end.get("selection"));
    }
}
