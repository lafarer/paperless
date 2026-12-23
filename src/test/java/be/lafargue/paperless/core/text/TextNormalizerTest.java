package be.lafargue.paperless.core.text;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class TextNormalizerTest {

    @ParameterizedTest
    @CsvSource({
            "ÉLECTRICITÉ, electricite",
            "electricite, electricite",
            "Électricité, electricite",
            "Été, ete",
            "SWDE, swde",
            "l'été, lete",
            "garage-dupont, garagedupont",
            "100%, 100",
            "déjà-vu!, dejavu",
    })
    void normalizesAccordingToAnalyseRules(String input, String expected) {
        assertThat(TextNormalizer.normalizeWord(input)).isEqualTo(expected);
    }
}
