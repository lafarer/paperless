package be.lafargue.paperless.core.naming;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SlugifierTest {

    @Test
    void lowercasesAndReplacesSpaces() {
        assertThat(Slugifier.slugify("RC Familiale")).isEqualTo("rc-familiale");
    }

    @Test
    void replacesSpecialCharactersAndCollapsesRepeatedHyphens() {
        assertThat(Slugifier.slugify("Garage Dupont & Fils")).isEqualTo("garage-dupont-fils");
    }

    @Test
    void stripsAccentsAndDiacriticsIncludingEnDash() {
        assertThat(Slugifier.slugify("Électricité – Été")).isEqualTo("electricite-ete");
    }

    @Test
    void trimsLeadingAndTrailingHyphens() {
        assertThat(Slugifier.slugify("  -Bonjour-  ")).isEqualTo("bonjour");
    }

    @Test
    void emptyValueStaysEmpty() {
        assertThat(Slugifier.slugify("")).isEmpty();
    }
}
