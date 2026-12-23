package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TagDetectorTest {

    @Test
    void singleMatchingActiveTagIsPreselected() {
        Category personne = category("personne", "Personne");
        Tag jean = tag("t-jean", "Jean", "personne", List.of("jean"), true);

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("jean"),
                List.of(personne), List.of(jean));

        assertThat(propositions).hasSize(1);
        assertThat(propositions.getFirst().preselectedTagId()).isEqualTo("t-jean");
        assertThat(propositions.getFirst().candidates()).hasSize(1);
    }

    @Test
    void multipleMatchingTagsInTheSameCategoryYieldNoPreselection() {
        Category personne = category("personne", "Personne");
        Tag jean = tag("t-jean", "Jean", "personne", List.of("jean"), true);
        Tag jeanne = tag("t-jeanne", "Jeanne", "personne", List.of("jean"), true);

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("jean"),
                List.of(personne), List.of(jean, jeanne));

        assertThat(propositions.getFirst().preselectedTagId()).isNull();
        assertThat(propositions.getFirst().candidates()).extracting(c -> c.tag().id())
                .containsExactly("t-jean", "t-jeanne");
    }

    @Test
    void inactiveTagIsIgnored() {
        Category personne = category("personne", "Personne");
        Tag jean = tag("t-jean", "Jean", "personne", List.of("jean"), false);

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("jean"),
                List.of(personne), List.of(jean));

        assertThat(propositions.getFirst().candidates()).isEmpty();
    }

    @Test
    void tagOfAnotherCategoryIsNotACandidate() {
        Category personne = category("personne", "Personne");
        Tag kia = tag("t-kia", "Kia EV6", "vehicule", List.of("kia"), true);

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("kia"),
                List.of(personne), List.of(kia));

        assertThat(propositions.getFirst().candidates()).isEmpty();
    }

    @Test
    void inactiveCategoryIsNotProposed() {
        Category personne = new Category("personne", "Personne", null, null, false);

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("jean"),
                List.of(personne), List.of());

        assertThat(propositions).isEmpty();
    }

    @Test
    void categoryWithoutAnyActiveTagIsStillProposed() {
        Category personne = category("personne", "Personne");

        List<CategoryTagProposition> propositions = TagDetector.detectByCategory(List.of("jean"),
                List.of(personne), List.of());

        assertThat(propositions).hasSize(1);
        assertThat(propositions.getFirst().candidates()).isEmpty();
        assertThat(propositions.getFirst().preselectedTagId()).isNull();
    }

    private static Category category(String id, String name) {
        return new Category(id, name, null, null, true);
    }

    private static Tag tag(String id, String name, String categoryId, List<String> searchValues, boolean active) {
        return new Tag(id, name, null, categoryId, new KeywordMatch(searchValues, MatchMode.ANY), active);
    }
}
