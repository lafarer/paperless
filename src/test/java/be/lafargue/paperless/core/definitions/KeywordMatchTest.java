package be.lafargue.paperless.core.definitions;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KeywordMatchTest {

    @Test
    void wholeWordDoesNotMatchInsideALongerWord() {
        KeywordMatch match = new KeywordMatch(List.of("swde"), MatchMode.ANY);

        assertThat(match.isSatisfied(List.of("swde2026"))).isFalse();
        assertThat(match.isSatisfied(List.of("swde", "2026"))).isTrue();
    }

    @Test
    void factureDoesNotMatchInsideFacturation() {
        KeywordMatch match = new KeywordMatch(List.of("facture"), MatchMode.ANY);

        assertThat(match.isSatisfied(List.of("facturation", "mensuelle"))).isFalse();
    }

    @Test
    void multiWordKeywordMatchesContiguousSequence() {
        KeywordMatch match = new KeywordMatch(List.of("borne de recharge"), MatchMode.ANY);

        assertThat(match.isSatisfied(List.of("installation", "borne", "de", "recharge", "garage"))).isTrue();
        assertThat(match.isSatisfied(List.of("borne", "recharge"))).isFalse();
    }

    @Test
    void anyModeIsSatisfiedWhenOneKeywordIsFound() {
        KeywordMatch match = new KeywordMatch(List.of("engie", "electrabel"), MatchMode.ANY);

        assertThat(match.isSatisfied(List.of("facture", "electrabel"))).isTrue();
        assertThat(match.isSatisfied(List.of("facture", "luminus"))).isFalse();
    }

    @Test
    void allModeRequiresEveryKeyword() {
        KeywordMatch match = new KeywordMatch(List.of("engie", "borne de recharge"), MatchMode.ALL);

        assertThat(match.isSatisfied(List.of("engie", "borne", "de", "recharge"))).isTrue();
        assertThat(match.isSatisfied(List.of("engie"))).isFalse();
    }

    @Test
    void emptyKeywordListIsNeverSatisfiedEvenInAllMode() {
        KeywordMatch match = new KeywordMatch(List.of(), MatchMode.ALL);

        assertThat(match.isSatisfied(List.of("n'importe", "quoi"))).isFalse();
    }

    @Test
    void matchedKeywordsReturnsOriginalKeywordText() {
        KeywordMatch match = new KeywordMatch(List.of("Engie", "Luminus"), MatchMode.ANY);

        assertThat(match.matchedKeywords(List.of("facture", "engie"))).containsExactly("Engie");
    }

    @Test
    void matchIsAccentAndCaseInsensitive() {
        KeywordMatch match = new KeywordMatch(List.of("Électricité"), MatchMode.ANY);

        assertThat(match.isSatisfied(List.of("electricite"))).isTrue();
    }
}
