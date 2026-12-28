package be.lafargue.paperless.core.dates;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DateTextParserTest {

    @ParameterizedTest
    @CsvSource({
            // Numérique jj/mm/aaaa, séparateurs / . -, jour et mois sur 1 ou 2 chiffres (§7)
            "17/04/2023, 2023-04-17",
            "2.4.2008, 2008-04-02",
            // Année sur 2 chiffres : bascule 00-49 -> 20xx, 50-99 -> 19xx
            "31/01/00, 2000-01-31",
            "03.05.22, 2022-05-03",
            "01/01/49, 2049-01-01",
            "01/01/50, 1950-01-01",
            // ISO
            "2023-04-17, 2023-04-17",
            // Jour, mois en lettres, année (fr, nl, abrégé ou non, ordinal)
            "'17 avril 2023', 2023-04-17",
            "'1er mars 2003', 2003-03-01",
            "'17 mrt 2023', 2023-03-17",
            // Ordre anglais
            "'April 17, 2023', 2023-04-17",
            // Mois et année -> jour 01
            "03/2003, 2003-03-01",
            "'mars 2003', 2003-03-01",
            "'maart 2003', 2003-03-01",
            // Mot "année"/"jaar"/"year" et année -> dernier jour de l'année
            "'annee 2026', 2026-12-31",
            "'année 2026', 2026-12-31",
            "'jaar 2026', 2026-12-31",
            "'year 2026', 2026-12-31",
            // Élision : un seul token à l'extraction (l'apostrophe n'est pas une limite de mot)
            "'l’année 2020', 2020-12-31",
            "'l''année 2020', 2020-12-31",
            "'d’année 2020', 2020-12-31",
    })
    void findsExpectedDate(String line, String expectedIsoDate) {
        List<DateSpan> spans = DateTextParser.findIn(tokens(line));

        assertThat(spans).extracting(DateSpan::date).containsExactly(LocalDate.parse(expectedIsoDate));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "20230417",       // 8 chiffres collés
            "04/17/2023",     // ordre américain : jour (04) avant mois (17) donne un mois invalide
            "03 05 22",       // chiffres séparés par des espaces
            "31/02/2023",     // date qui n'existe pas
    })
    void rejectsExcludedAndInvalidFormats(String line) {
        assertThat(DateTextParser.findIn(tokens(line))).isEmpty();
    }

    @Test
    void duAndAuGiveTwoSeparateSpans() {
        List<DateSpan> spans = DateTextParser.findIn(tokens("du 01/05/2008 au 01/08/2008"));

        assertThat(spans).extracting(DateSpan::date)
                .containsExactly(LocalDate.of(2008, 5, 1), LocalDate.of(2008, 8, 1));
    }

    private static List<String> tokens(String line) {
        return Arrays.asList(line.split("\\s+"));
    }
}
