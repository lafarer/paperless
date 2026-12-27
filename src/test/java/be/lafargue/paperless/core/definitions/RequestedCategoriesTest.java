package be.lafargue.paperless.core.definitions;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RequestedCategoriesTest {

    @Test
    void unionsInheritedAndAdditionalWithoutDuplicates() {
        Type facture = type("facture", "vehicule", "personne");
        Rule rule = rule(List.of("facture"), List.of("personne", "habitation"));

        assertThat(RequestedCategories.effectiveFor(rule, List.of(facture)))
                .containsExactlyInAnyOrder("vehicule", "personne", "habitation");
    }

    @Test
    void categoryOfATypeNotInTheRulesTypeIdsIsIgnored() {
        Type facture = type("facture", "vehicule");
        Type fiche = type("fiche-de-paie", "emetteur");
        Rule rule = rule(List.of("facture"), List.of());

        assertThat(RequestedCategories.effectiveFor(rule, List.of(facture, fiche))).containsExactly("vehicule");
    }

    @Test
    void ruleWithNoMatchingTypeOnlyKeepsItsOwnAdditions() {
        Rule rule = rule(List.of("inconnu"), List.of("personne"));

        assertThat(RequestedCategories.effectiveFor(rule, List.of())).containsExactly("personne");
    }

    private static Type type(String id, String... requestedCategoryIds) {
        return new Type(id, id, null, null, List.of(requestedCategoryIds), null, List.of(), true);
    }

    private static Rule rule(List<String> typeIds, List<String> additionalCategoryIds) {
        return new Rule("r", "Règle", null, typeIds, additionalCategoryIds, "divers", null, null, true);
    }
}
