package be.lafargue.paperless.core.naming;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.detection.TagChoice;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CategoryTokensTest {

    private final Category vehicule = new Category("vehicule", "Véhicule", null, null, true);
    private final Category personne = new Category("personne", "Personne", null, null, true);
    private final Tag kia = new Tag("kia-ev6", "Kia EV6", null, "vehicule",
            new KeywordMatch(List.of("kia"), MatchMode.ANY), true);

    @Test
    void tokenNameIsTheSlugifiedCategoryName() {
        Map<String, TagChoice> choices = Map.of("vehicule", TagChoice.ofTag("kia-ev6"));

        Map<String, String> tokens = CategoryTokens.tokensFor(List.of(vehicule), List.of(kia), choices);

        assertThat(tokens).containsEntry("vehicule", "Kia EV6");
    }

    @Test
    void freeTextChoiceIsUsedAsIs() {
        Map<String, TagChoice> choices = Map.of("vehicule", TagChoice.ofFreeText("Tesla Model 3"));

        Map<String, String> tokens = CategoryTokens.tokensFor(List.of(vehicule), List.of(kia), choices);

        assertThat(tokens).containsEntry("vehicule", "Tesla Model 3");
    }

    @Test
    void categoryWithoutAnEffectiveChoiceIsAbsent() {
        Map<String, String> tokens = CategoryTokens.tokensFor(List.of(vehicule, personne), List.of(kia), Map.of());

        assertThat(tokens).isEmpty();
    }
}
