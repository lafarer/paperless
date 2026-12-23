package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TagResolutionTest {

    private final Category personne = new Category("personne", "Personne", null, null, true);
    private final Tag jean = new Tag("t-jean", "Jean", null, "personne", new KeywordMatch(List.of("jean"), MatchMode.ANY), true);

    @Test
    void noChoiceYetUsesPreselection() {
        CategoryTagProposition proposition = new CategoryTagProposition(personne,
                List.of(new TagCandidate(jean, List.of("jean"))), "t-jean");

        TagChoice effective = TagResolution.effectiveChoice(proposition, TagChoice.empty());

        assertThat(effective).isEqualTo(TagChoice.ofTag("t-jean"));
    }

    @Test
    void noChoiceAndNoPreselectionIsEmpty() {
        CategoryTagProposition proposition = new CategoryTagProposition(personne, List.of(), null);

        TagChoice effective = TagResolution.effectiveChoice(proposition, TagChoice.empty());

        assertThat(effective).isEqualTo(TagChoice.empty());
    }

    @Test
    void explicitTagChoicePrimesOverPreselection() {
        CategoryTagProposition proposition = new CategoryTagProposition(personne,
                List.of(new TagCandidate(jean, List.of("jean"))), "t-jean");

        TagChoice effective = TagResolution.effectiveChoice(proposition, TagChoice.ofTag("t-autre"));

        assertThat(effective).isEqualTo(TagChoice.ofTag("t-autre"));
    }

    @Test
    void explicitFreeTextPrimesOverPreselection() {
        CategoryTagProposition proposition = new CategoryTagProposition(personne,
                List.of(new TagCandidate(jean, List.of("jean"))), "t-jean");

        TagChoice effective = TagResolution.effectiveChoice(proposition, TagChoice.ofFreeText("Jeanne"));

        assertThat(effective).isEqualTo(TagChoice.ofFreeText("Jeanne"));
    }

    @Test
    void explicitChoiceStillPrimesEvenIfNoLongerACandidateAfterRecalculation() {
        CategoryTagProposition proposition = new CategoryTagProposition(personne, List.of(), null);

        TagChoice effective = TagResolution.effectiveChoice(proposition, TagChoice.ofTag("t-jean"));

        assertThat(effective).isEqualTo(TagChoice.ofTag("t-jean"));
    }
}
