package forge.view;

import forge.StaticData;
import forge.ai.AITest;
import forge.card.CardDb;
import forge.deck.Deck;
import forge.deck.DeckSection;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

public class CommanderPodInspectionTest extends AITest {
    @Test(groups = {"UnitTest"})
    public void printingInventorySeparatesEditionsAndSectionsWhileKeepingDeckIdentity() {
        final Deck deck = new Deck();
        final var first = StaticData.instance().getCommonCards().getCard("Forest", "M10", 1);
        final var second = StaticData.instance().getCommonCards().getCard("Forest", "M11", 1).getFoiled();
        deck.getMain().add(second, 2);
        deck.getMain().add(first, 3);
        deck.getOrCreate(DeckSection.Sideboard).add(second);
        final var prints = CommanderBenchmarkChild.resolvedPrintings(deck);
        Assert.assertEquals(prints.get("Main").size(), 2);
        Assert.assertTrue(prints.get("Main").contains(Map.of("request", CardDb.CardRequest.compose(first),
                "artIndex", first.getArtIndex(), "count", 3)));
        Assert.assertTrue(prints.get("Main").contains(Map.of("request", CardDb.CardRequest.compose(second),
                "artIndex", second.getArtIndex(), "count", 2)));
        Assert.assertEquals(prints.get("Sideboard"), List.of(Map.of("request", CardDb.CardRequest.compose(second),
                "artIndex", second.getArtIndex(), "count", 1)));
        Assert.assertEquals(SimulationTraceRun.deckSnapshot(deck).get("Main"), List.of(Map.of("name", "Forest", "count", 5)));
    }

    @Test(groups = {"UnitTest"})
    public void partnerPodUses98CardMainAndReportsSizeAndFormatFailuresIndependently() {
        final Deck deck = new Deck();
        deck.getOrCreate(DeckSection.Commander).add("The Thirteenth Doctor", 1);
        deck.getOrCreate(DeckSection.Commander).add("Yasmin Khan", 1);
        deck.getMain().add("Forest", 98);
        final var legal = CommanderBenchmarkChild.inspectFormat(deck);
        Assert.assertNull(legal.get("deckConformanceProblem"));
        Assert.assertEquals(legal.get("cardsOutsideFormat"), List.of());
        Assert.assertEquals(legal.get("mainCount"), 98);
        Assert.assertEquals(legal.get("commanders"), 2);

        deck.getMain().add("Mana Crypt", 1);
        final var problems = CommanderBenchmarkChild.inspectFormat(deck);
        Assert.assertNotNull(problems.get("deckConformanceProblem"), "99 main cards with two commanders");
        Assert.assertEquals(problems.get("cardsOutsideFormat"), List.of("Mana Crypt"));
    }
}
