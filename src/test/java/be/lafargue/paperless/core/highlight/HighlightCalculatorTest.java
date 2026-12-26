package be.lafargue.paperless.core.highlight;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.PageRect;
import be.lafargue.paperless.core.text.Word;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HighlightCalculatorTest {

    @Test
    void singleWordKeywordIsHighlighted() {
        ExtractedText text = singlePage(
                word("Facture", 0.10, 0.00, 0.25, 0.02),
                word("totale", 0.26, 0.00, 0.35, 0.02));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("facture"));

        assertThat(rects).containsExactly(new PageRect(1, new NormalizedRect(0.10, 0.00, 0.25, 0.02)));
    }

    @Test
    void multiWordKeywordHighlightsEveryWordOfThePhrase() {
        ExtractedText text = singlePage(
                word("borne", 0.10, 0.00, 0.18, 0.02),
                word("de", 0.19, 0.00, 0.22, 0.02),
                word("recharge", 0.23, 0.00, 0.35, 0.02));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("borne de recharge"));

        assertThat(rects).containsExactly(
                new PageRect(1, new NormalizedRect(0.10, 0.00, 0.18, 0.02)),
                new PageRect(1, new NormalizedRect(0.19, 0.00, 0.22, 0.02)),
                new PageRect(1, new NormalizedRect(0.23, 0.00, 0.35, 0.02)));
    }

    @Test
    void noMatchProducesNoRects() {
        ExtractedText text = singlePage(word("Facture", 0.10, 0.00, 0.25, 0.02));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("devis"));

        assertThat(rects).isEmpty();
    }

    @Test
    void substringIsNotAMatch() {
        ExtractedText text = singlePage(word("facturation", 0.10, 0.00, 0.30, 0.02));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("facture"));

        assertThat(rects).isEmpty();
    }

    @Test
    void matchesAreFoundOnEveryPageIndependently() {
        ExtractedText text = new ExtractedText(List.of(
                new Page(1, false, List.of(word("Facture", 0.10, 0.00, 0.25, 0.02))),
                new Page(2, false, List.of(word("Facture", 0.12, 0.00, 0.27, 0.02)))));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("facture"));

        assertThat(rects).containsExactly(
                new PageRect(1, new NormalizedRect(0.10, 0.00, 0.25, 0.02)),
                new PageRect(2, new NormalizedRect(0.12, 0.00, 0.27, 0.02)));
    }

    @Test
    void aPhraseSplitAcrossTwoPagesIsNotHighlighted() {
        ExtractedText text = new ExtractedText(List.of(
                new Page(1, false, List.of(word("borne", 0.10, 0.00, 0.18, 0.02))),
                new Page(2, false, List.of(
                        word("de", 0.10, 0.00, 0.13, 0.02),
                        word("recharge", 0.14, 0.00, 0.26, 0.02)))));

        List<PageRect> rects = HighlightCalculator.forKeywords(text, List.of("borne de recharge"));

        assertThat(rects).isEmpty();
    }

    private static ExtractedText singlePage(Word... words) {
        return new ExtractedText(List.of(new Page(1, false, List.of(words))));
    }

    private static Word word(String original, double x0, double y0, double x1, double y1) {
        return new Word(original, original.toLowerCase(), new NormalizedRect(x0, y0, x1, y1), 1.0);
    }
}
