package be.lafargue.paperless.core.text;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GarbledTextDetectorTest {

    @ParameterizedTest
    @ValueSource(strings = {"a1b2", "a.1.b.2", "a1b2c3"})
    void wordWithThreeOrMoreAlternationsIsSuspect(String word) {
        assertThat(GarbledTextDetector.isSuspectWord(word)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a1b", "bonjour", "123456789", "swde", "FR7612345"})
    void wordWithFewerThanThreeAlternationsIsNotSuspect(String word) {
        assertThat(GarbledTextDetector.isSuspectWord(word)).isFalse();
    }

    @Test
    void emptyPageIsNeverGarbled() {
        assertThat(GarbledTextDetector.isPageGarbled(List.of())).isFalse();
    }

    @Test
    void belowAbsoluteFloorIsNotGarbledEvenIfRatioWouldPass() {
        List<String> words = pageOf(2, 50);

        assertThat(GarbledTextDetector.isPageGarbled(words)).isFalse();
    }

    @Test
    void atExactlyBothThresholdsIsGarbled() {
        List<String> words = pageOf(3, 100);

        assertThat(GarbledTextDetector.isPageGarbled(words)).isTrue();
    }

    @Test
    void aboveAbsoluteFloorButBelowRatioIsNotGarbled() {
        List<String> words = pageOf(3, 200);

        assertThat(GarbledTextDetector.isPageGarbled(words)).isFalse();
    }

    @Test
    void aboveBothThresholdsIsGarbled() {
        List<String> words = pageOf(6, 200);

        assertThat(GarbledTextDetector.isPageGarbled(words)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5.042]", "motif{N100-AM", "8:00|", "{1"})
    void wordWithNoiseCharacterGluedToAlphanumericIsSuspect(String word) {
        assertThat(GarbledTextDetector.hasGluedNoiseCharacter(word)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bonjour", "FR7612345", "|", "]", "{}"})
    void wordWithoutGluedAlphanumericAndNoiseIsNotSuspect(String word) {
        assertThat(GarbledTextDetector.hasGluedNoiseCharacter(word)).isFalse();
    }

    @Test
    void pageWithASingleGluedNoiseWordIsGarbledEvenBelowRatioThreshold() {
        List<String> words = new ArrayList<>();
        words.add("5.042]");
        for (int i = 0; i < 100; i++) {
            words.add("bonjour");
        }

        assertThat(GarbledTextDetector.isPageGarbled(words)).isTrue();
    }

    @Test
    void pageWithOnlyIsolatedPunctuationTokensIsNotGarbled() {
        List<String> words = new ArrayList<>();
        words.add("|");
        words.add("]");
        for (int i = 0; i < 100; i++) {
            words.add("bonjour");
        }

        assertThat(GarbledTextDetector.isPageGarbled(words)).isFalse();
    }

    private static List<String> pageOf(int suspectCount, int totalCount) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < suspectCount; i++) {
            words.add("a1b2");
        }
        for (int i = suspectCount; i < totalCount; i++) {
            words.add("bonjour");
        }
        return words;
    }
}
