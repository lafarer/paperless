package be.lafargue.paperless.inbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IgnoreMatcherTest {

    private final IgnoreMatcher matcher = new IgnoreMatcher(
            List.of(".*", "._*", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini"));

    @ParameterizedTest
    @ValueSource(strings = {".DS_Store", "._Resource", "@eaDir", "#recycle", "Thumbs.db", "desktop.ini"})
    void matchesDefaultPatterns(String name) {
        assertThat(matcher.isIgnored(name)).isTrue();
    }

    @Test
    void doesNotMatchAnOrdinaryFile() {
        assertThat(matcher.isIgnored("facture-engie.pdf")).isFalse();
    }

    @Test
    void emptyPatternListIgnoresNothing() {
        IgnoreMatcher empty = new IgnoreMatcher(List.of());

        assertThat(empty.isIgnored(".DS_Store")).isFalse();
    }

    @Test
    void trimsSurroundingWhitespaceInPatterns() {
        IgnoreMatcher trimmed = new IgnoreMatcher(List.of("  Thumbs.db  ", " @eaDir "));

        assertThat(trimmed.isIgnored("Thumbs.db")).isTrue();
        assertThat(trimmed.isIgnored("@eaDir")).isTrue();
    }
}
