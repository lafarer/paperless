package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Page;
import be.lafargue.paperless.core.text.Word;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DateDetectorTest {

    private static final LocalDate TODAY = LocalDate.of(2024, 1, 1);

    @Test
    void labelIsTextPrecedingOnTheSameLine() {
        ExtractedText text = singlePage(
                word("Date:", 0.10, 0.00, 0.20, 0.02),
                word("17/04/2023", 0.25, 0.00, 0.40, 0.02));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.candidates())
                .containsExactly(new DateCandidate(LocalDate.of(2023, 4, 17), "Date"));
    }

    @Test
    void labelFallsBackToColumnHeaderAboveWhenNothingPrecedesOnTheLine() {
        ExtractedText text = singlePage(
                word("Date", 0.30, 0.00, 0.40, 0.02),
                word("17/04/2023", 0.30, 0.05, 0.42, 0.07));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.candidates())
                .containsExactly(new DateCandidate(LocalDate.of(2023, 4, 17), "Date"));
    }

    @Test
    void dateOutsideThePlausibleRangeIsDiscarded() {
        ExtractedText text = singlePage(word("17/04/1900", 0.10, 0.00, 0.25, 0.02));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void identicalDateAndLabelFoundTwiceIsKeptOnce() {
        ExtractedText text = new ExtractedText(List.of(
                new Page(1, false, List.of(
                        word("Date:", 0.10, 0.00, 0.20, 0.02),
                        word("17/04/2023", 0.25, 0.00, 0.40, 0.02))),
                new Page(2, false, List.of(
                        word("Date:", 0.10, 0.00, 0.20, 0.02),
                        word("17/04/2023", 0.25, 0.00, 0.40, 0.02)))));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.candidates())
                .containsExactly(new DateCandidate(LocalDate.of(2023, 4, 17), "Date"));
    }

    @Test
    void preselectionPrefersTheRulesPreferredLabelOverAnythingElse() {
        ExtractedText text = singlePage(
                word("Echeance:", 0.10, 0.00, 0.22, 0.02),
                word("17/04/2023", 0.25, 0.00, 0.40, 0.02),
                word("Periode", 0.10, 0.05, 0.20, 0.07),
                word("du", 0.21, 0.05, 0.24, 0.07),
                word("01/05/2023", 0.26, 0.05, 0.41, 0.07));

        DateProposition proposition = DateDetector.detect(text, "Période du", TODAY);

        assertThat(proposition.preselected())
                .isEqualTo(new DateCandidate(LocalDate.of(2023, 5, 1), "Periode du"));
    }

    @Test
    void preselectionFallsBackToALabelResemblingAnIssueDateWhenNoPreferredLabelMatches() {
        ExtractedText text = singlePage(
                word("Echeance:", 0.10, 0.00, 0.22, 0.02),
                word("17/04/2023", 0.25, 0.00, 0.40, 0.02),
                word("Date:", 0.10, 0.05, 0.20, 0.07),
                word("01/05/2023", 0.25, 0.05, 0.40, 0.07));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.preselected())
                .isEqualTo(new DateCandidate(LocalDate.of(2023, 5, 1), "Date"));
    }

    @Test
    void preselectionFallsBackToTheFirstDateOfTheDocumentOtherwise() {
        ExtractedText text = singlePage(
                word("Echeance:", 0.10, 0.00, 0.22, 0.02),
                word("17/04/2023", 0.25, 0.00, 0.40, 0.02),
                word("Periode", 0.10, 0.05, 0.20, 0.07),
                word("du", 0.21, 0.05, 0.24, 0.07),
                word("01/05/2023", 0.26, 0.05, 0.41, 0.07));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.preselected())
                .isEqualTo(new DateCandidate(LocalDate.of(2023, 4, 17), "Echeance"));
    }

    @Test
    void highlightsCarryOneRectPerWordOfTheMatchedSpan() {
        ExtractedText text = singlePage(
                word("Date:", 0.10, 0.00, 0.20, 0.02),
                word("17/04/2023", 0.25, 0.00, 0.40, 0.02));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.highlights()).containsExactly(
                new DateHighlight(LocalDate.of(2023, 4, 17), "Date", 1, new NormalizedRect(0.25, 0.00, 0.40, 0.02)));
    }

    @Test
    void highlightsCoverEveryWordOfAMultiTokenSpan() {
        ExtractedText text = singlePage(
                word("Le", 0.05, 0.00, 0.09, 0.02),
                word("17", 0.10, 0.00, 0.14, 0.02),
                word("avril", 0.15, 0.00, 0.25, 0.02),
                word("2023", 0.26, 0.00, 0.34, 0.02));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.highlights()).containsExactly(
                new DateHighlight(LocalDate.of(2023, 4, 17), "Le", 1, new NormalizedRect(0.10, 0.00, 0.14, 0.02)),
                new DateHighlight(LocalDate.of(2023, 4, 17), "Le", 1, new NormalizedRect(0.15, 0.00, 0.25, 0.02)),
                new DateHighlight(LocalDate.of(2023, 4, 17), "Le", 1, new NormalizedRect(0.26, 0.00, 0.34, 0.02)));
    }

    @Test
    void identicalDateFoundOnTwoPagesHighlightsBothOccurrences() {
        ExtractedText text = new ExtractedText(List.of(
                new Page(1, false, List.of(
                        word("Date:", 0.10, 0.00, 0.20, 0.02),
                        word("17/04/2023", 0.25, 0.00, 0.40, 0.02))),
                new Page(2, false, List.of(
                        word("Date:", 0.10, 0.00, 0.20, 0.02),
                        word("17/04/2023", 0.25, 0.00, 0.40, 0.02)))));

        DateProposition proposition = DateDetector.detect(text, null, TODAY);

        assertThat(proposition.candidates())
                .containsExactly(new DateCandidate(LocalDate.of(2023, 4, 17), "Date"));
        assertThat(proposition.highlights()).containsExactly(
                new DateHighlight(LocalDate.of(2023, 4, 17), "Date", 1, new NormalizedRect(0.25, 0.00, 0.40, 0.02)),
                new DateHighlight(LocalDate.of(2023, 4, 17), "Date", 2, new NormalizedRect(0.25, 0.00, 0.40, 0.02)));
    }

    private static ExtractedText singlePage(Word... words) {
        return new ExtractedText(List.of(new Page(1, false, List.of(words))));
    }

    private static Word word(String original, double x0, double y0, double x1, double y1) {
        return new Word(original, original.toLowerCase(), new NormalizedRect(x0, y0, x1, y1), 1.0);
    }
}
