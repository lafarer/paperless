package be.lafargue.paperless.core.dates;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DateTokensTest {

    @Test
    void nullDateGivesNoTokens() {
        assertThat(DateTokens.tokensFor(null)).isEmpty();
    }

    @Test
    void everySpellingIsPopulated() {
        Map<String, String> tokens = DateTokens.tokensFor(LocalDate.of(2026, 1, 5));

        assertThat(tokens).containsEntry("date", "2026-01-05");
        assertThat(tokens).containsEntry("datum", "2026-01-05");
        assertThat(tokens).containsEntry("annee", "2026");
        assertThat(tokens).containsEntry("year", "2026");
        assertThat(tokens).containsEntry("jaar", "2026");
        assertThat(tokens).containsEntry("annee-1", "2025");
        assertThat(tokens).containsEntry("year-1", "2025");
        assertThat(tokens).containsEntry("jaar-1", "2025");
        assertThat(tokens).containsEntry("annee+1", "2027");
        assertThat(tokens).containsEntry("year+1", "2027");
        assertThat(tokens).containsEntry("jaar+1", "2027");
        assertThat(tokens).containsEntry("mois", "01");
        assertThat(tokens).containsEntry("month", "01");
        assertThat(tokens).containsEntry("maand", "01");
        assertThat(tokens).containsEntry("jour", "05");
        assertThat(tokens).containsEntry("day", "05");
        assertThat(tokens).containsEntry("dag", "05");
    }
}
