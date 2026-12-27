package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TypeResolutionTest {

    private final Type facture = new Type("facture", "Facture", null,
            new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);

    @Test
    void explicitChoiceTakesPriorityOverDetection() {
        assertThat(TypeResolution.effectiveTypeId(List.of("facture"), List.of(facture), "autre-id"))
                .isEqualTo("autre-id");
    }

    @Test
    void fallsBackToDetectionWhenNoChoiceMade() {
        assertThat(TypeResolution.effectiveTypeId(List.of("facture"), List.of(facture), null))
                .isEqualTo("facture");
    }

    @Test
    void nullWhenNoChoiceAndNoDetectionMatch() {
        assertThat(TypeResolution.effectiveTypeId(List.of("bonjour"), List.of(facture), null))
                .isNull();
    }
}
