package forge.view;

import forge.ai.AITest;
import forge.deck.Deck;
import forge.deck.DeckSection;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

public class CommanderPodInspectionTest extends AITest {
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
