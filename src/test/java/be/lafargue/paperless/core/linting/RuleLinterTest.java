package be.lafargue.paperless.core.linting;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleLinterTest {

    private static final Type FACTURE = new Type("facture", "Facture", null,
            new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of(), null, List.of(), true);
    private static final Category VEHICULE = new Category("vehicule", "Véhicule", null, null, true);
    private static final Tag KIA = new Tag("kia-ev6", "Kia EV6", null, "vehicule",
            new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), true);

    @Test
    void noRulesMeansNoDiagnostics() {
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of());

        assertThat(RuleLinter.lint(definitions)).isEmpty();
    }

    @Test
    void totalOverlapBetweenTwoActiveRulesIsReported() {
        Rule a = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Rule b = new Rule("r-b", "Règle B", null, List.of("facture"), List.of("vehicule"), "b/{vehicule}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(KIA), List.of(a, b));

        List<RuleDiagnostic> diagnostics = RuleLinter.lint(definitions);

        assertThat(diagnostics).anyMatch(d -> d.messageKey().equals("lint.overlap")
                && d.ruleIds().containsAll(List.of("r-a", "r-b"))
                && !d.invalidatesDefinition());
    }

    @Test
    void noOverlapWhenCategoriesDiffer() {
        Rule a = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Rule b = new Rule("r-b", "Règle B", null, List.of("facture"), List.of(), "b", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(KIA), List.of(a, b));

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.messageKey().equals("lint.overlap"));
    }

    @Test
    void overlapIsIgnoredWhenOneRuleIsInactive() {
        Rule a = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Rule b = new Rule("r-b", "Règle B", null, List.of("facture"), List.of("vehicule"), "b/{vehicule}", null, null, false);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(KIA), List.of(a, b));

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.messageKey().equals("lint.overlap"));
    }

    @Test
    void ruleCitingADeletedTypeIsReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of("inconnu"), List.of(), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleDeletedType") && d.ruleIds().contains("r-a")
                        && d.invalidatesDefinition());
    }

    @Test
    void ruleCitingADisabledTypeIsReported() {
        Type disabled = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), false);
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of(), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(disabled), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleDisabledType") && d.typeIds().contains("facture")
                        && d.invalidatesDefinition());
    }

    @Test
    void ruleCitingADisabledCategoryIsReported() {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(disabled), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleDisabledCategory") && d.categoryIds().contains("vehicule")
                        && d.invalidatesDefinition());
    }

    @Test
    void typeWithUnknownCategoryTokenIsReported() {
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), "{inconnu}_{date}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(), List.of(), List.of());

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.typeUnknownToken") && d.typeIds().contains("facture"));
    }

    @Test
    void activeRuleWithUnknownCategoryTokenIsReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of(), "a/{inconnu}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleUnknownToken") && d.ruleIds().contains("r-a"));
    }

    @Test
    void inactiveRuleWithUnknownCategoryTokenIsNotReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of(), "a/{inconnu}", null, null, false);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.ruleIds().contains("r-a"));
    }

    @Test
    void additionalCategoryUnusedInPathOrFileNameIsReported() {
        // simule une donnée obsolète : additionalCategoryIds ne correspond plus au chemin/nom.
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(KIA), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleUnusedCategory")
                        && d.categoryIds().contains("vehicule")
                        && !d.invalidatesDefinition());
    }

    @Test
    void additionalCategoryUnusedIsNotReportedWhenCategoryItselfIsDeleted() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .noneMatch(d -> d.messageKey().equals("lint.ruleUnusedCategory"));
    }

    @Test
    void categoryWithoutActiveTagIsReportedOnce() {
        Rule a = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Rule b = new Rule("r-b", "Règle B", null, List.of("facture"), List.of("vehicule"), "b/{vehicule}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(), List.of(a, b));

        List<RuleDiagnostic> diagnostics = RuleLinter.lint(definitions);

        assertThat(diagnostics).filteredOn(d -> d.messageKey().equals("lint.categoryNoActiveTag")).hasSize(1);
        assertThat(diagnostics).filteredOn(d -> d.messageKey().equals("lint.categoryNoActiveTag"))
                .flatExtracting(RuleDiagnostic::ruleIds).containsExactlyInAnyOrder("r-a", "r-b");
        assertThat(diagnostics).filteredOn(d -> d.messageKey().equals("lint.categoryNoActiveTag"))
                .allMatch(RuleDiagnostic::invalidatesDefinition);
    }

    @Test
    void activeRuleWithoutAnyTypeIsReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of(), List.of(), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.ruleNoType") && d.ruleIds().contains("r-a")
                        && d.invalidatesDefinition());
    }

    @Test
    void inactiveRuleWithoutAnyTypeIsNotReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of(), List.of(), "a", null, null, false);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.ruleIds().contains("r-a"));
    }

    @Test
    void categoryWithAnActiveTagIsNotReported() {
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(VEHICULE), List.of(KIA), List.of(rule));

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.messageKey().equals("lint.categoryNoActiveTag"));
    }

    @Test
    void categoryDemandedOnlyByATypeWithoutAnyRuleIsReportedWithoutActiveTag() {
        Type typeDemandingVehicule = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of("vehicule"), "{vehicule}", List.of(), true);
        Definitions definitions = new Definitions(List.of(typeDemandingVehicule), List.of(VEHICULE), List.of(), List.of());

        List<RuleDiagnostic> diagnostics = RuleLinter.lint(definitions);

        assertThat(diagnostics).anyMatch(d -> d.messageKey().equals("lint.categoryNoActiveTag")
                && d.categoryIds().contains("vehicule") && d.invalidatesDefinition());
    }

    @Test
    void categoryDisabledButStillDemandedByAnActiveTypeIsReported() {
        // le type demandeur n'apparaît pas dans typeIds() de ce constat : sinon TypesController
        // escaladerait à tort l'icône "invalide" sur ce type alors que c'est la CATÉGORIE qui est
        // cassée, pas lui (son propre constat existe séparément, voir typeReferencingADisabledCategory...).
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type typeDemandingVehicule = new Type("facture", "Facture", null,
                new KeywordMatch(List.of("facture"), MatchMode.ANY), List.of("vehicule"), "{vehicule}", List.of(), true);
        Definitions definitions = new Definitions(List.of(typeDemandingVehicule), List.of(disabled), List.of(), List.of());

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.categoryDisabledButDemanded") && d.categoryIds().contains("vehicule")
                        && d.invalidatesDefinition());
    }

    @Test
    void categoryDisabledButStillDemandedByAnActiveRuleIsReported() {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of("vehicule"), "a/{vehicule}", null, null, true);
        Definitions definitions = new Definitions(List.of(FACTURE), List.of(disabled), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.categoryDisabledButDemanded") && d.categoryIds().contains("vehicule")
                        && d.ruleIds().contains("r-a") && d.invalidatesDefinition());
    }

    @Test
    void typeReferencingADisabledCategoryIsReported() {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(disabled), List.of(), List.of());

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.typeDisabledCategory") && d.typeIds().contains("facture")
                        && d.categoryIds().contains("vehicule") && d.invalidatesDefinition());
    }

    @Test
    void disabledTypeStillCitedByAnActiveRuleIsReportedOnTheTypeItself() {
        Type disabled = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), false);
        Rule rule = new Rule("r-a", "Règle A", null, List.of("facture"), List.of(), "a", null, null, true);
        Definitions definitions = new Definitions(List.of(disabled), List.of(), List.of(), List.of(rule));

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.typeDisabledButCited") && d.typeIds().contains("facture")
                        && d.ruleIds().contains("r-a") && d.invalidatesDefinition());
    }

    @Test
    void disabledTypeNotCitedByAnyActiveRuleIsNotReportedOnTheTypeItself() {
        Type disabled = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), null, List.of(), false);
        Definitions definitions = new Definitions(List.of(disabled), List.of(), List.of(), List.of());

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.typeIds().contains("facture"));
    }

    @Test
    void activeTagReferencingADeletedCategoryIsReported() {
        Tag orphan = new Tag("kia-ev6", "Kia EV6", null, "inconnue",
                new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(orphan), List.of());

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.tagDeletedCategory") && d.tagIds().contains("kia-ev6")
                        && d.invalidatesDefinition());
    }

    @Test
    void activeTagReferencingADisabledCategoryIsReported() {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Definitions definitions = new Definitions(List.of(), List.of(disabled), List.of(KIA), List.of());

        assertThat(RuleLinter.lint(definitions))
                .anyMatch(d -> d.messageKey().equals("lint.tagDisabledCategory") && d.tagIds().contains("kia-ev6")
                        && d.categoryIds().contains("vehicule") && d.invalidatesDefinition());
    }

    @Test
    void inactiveTagUnderADisabledCategoryIsNotReported() {
        Category disabled = new Category("vehicule", "Véhicule", null, null, false);
        Tag inactiveTag = new Tag("kia-ev6", "Kia EV6", null, "vehicule",
                new KeywordMatch(List.of("kia ev6"), MatchMode.ANY), false);
        Definitions definitions = new Definitions(List.of(), List.of(disabled), List.of(inactiveTag), List.of());

        assertThat(RuleLinter.lint(definitions)).noneMatch(d -> d.tagIds().contains("kia-ev6"));
    }
}
