package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TypeDetectorTest {

    @Test
    void noActiveTypeMatchesGivesEmptyProposition() {
        Type facture = type("facture", "Facture", List.of("facture"), true);

        TypeProposition proposition = TypeDetector.detect(List.of("bonjour"), List.of(facture));

        assertThat(proposition.candidates()).isEmpty();
        assertThat(proposition.preselectedTypeId()).isNull();
    }

    @Test
    void inactiveTypeIsIgnoredEvenIfItsKeywordsMatch() {
        Type facture = type("facture", "Facture", List.of("facture"), false);

        TypeProposition proposition = TypeDetector.detect(List.of("facture"), List.of(facture));

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void typeWithMoreMatchedKeywordsIsPreselected() {
        Type facture = type("facture", "Facture", List.of("facture"), true);
        Type factureEnergie = type("facture-energie", "Facture énergie", List.of("facture", "kwh"), true);

        TypeProposition proposition = TypeDetector.detect(List.of("facture", "kwh"), List.of(facture, factureEnergie));

        assertThat(proposition.preselectedTypeId()).isEqualTo("facture-energie");
        assertThat(proposition.candidates()).extracting(c -> c.type().id())
                .containsExactly("facture-energie", "facture");
    }

    @Test
    void tieOnKeywordCountIsBrokenByName() {
        Type zebra = type("zebra", "Zebra", List.of("facture"), true);
        Type alpha = type("alpha", "Alpha", List.of("facture"), true);

        TypeProposition proposition = TypeDetector.detect(List.of("facture"), List.of(zebra, alpha));

        assertThat(proposition.preselectedTypeId()).isEqualTo("alpha");
    }

    private static Type type(String id, String name, List<String> keywords, boolean active) {
        return new Type(id, name, null, new KeywordMatch(keywords, MatchMode.ANY), List.of(), null, List.of(), active);
    }
}
