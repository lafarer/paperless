package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RuleDetectorTest {

    @Test
    void singleMatchingActiveRuleIsPreselected() {
        Rule rule = rule("r-facture", "Facture Engie", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule), List.of(), Set.of());

        assertThat(proposition.preselectedRuleId()).isEqualTo("r-facture");
        assertThat(proposition.candidates()).hasSize(1);
    }

    @Test
    void multipleMatchingRulesYieldNoPreselection() {
        Rule a = rule("r-a", "Alpha", List.of("facture"), true);
        Rule b = rule("r-b", "Beta", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(a, b), List.of(), Set.of());

        assertThat(proposition.preselectedRuleId()).isNull();
        assertThat(proposition.candidates()).extracting(c -> c.rule().id()).containsExactly("r-a", "r-b");
    }

    @Test
    void inactiveRuleIsIgnored() {
        Rule rule = rule("r-facture", "Facture", List.of("facture"), false);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule), List.of(), Set.of());

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void ruleNotCoveringTypeIsNotACandidate() {
        Rule rule = rule("r-facture", "Facture", List.of("autre-type"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule), List.of(), Set.of());

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void nullEffectiveTypeYieldsNoCandidates() {
        Rule rule = rule("r-facture", "Facture", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect(null, List.of(rule), List.of(), Set.of());

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void singleCandidateIsNeverExcludedEvenWithAnUnresolvedCategory() {
        Rule rule = ruleWithCategories("r-vehicule", "Facture véhicule", List.of("facture"), List.of("vehicule"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule), List.of(), Set.of());

        assertThat(proposition.candidates()).hasSize(1);
        assertThat(proposition.preselectedRuleId()).isEqualTo("r-vehicule");
    }

    @Test
    void amongSeveralCandidatesOnlyTheOneWithAResolvedCategoryRemains() {
        Rule vehicule = ruleWithCategories("r-vehicule", "Facture véhicule", List.of("facture"), List.of("vehicule"), true);
        Rule habitation = ruleWithCategories("r-habitation", "Facture habitation", List.of("facture"),
                List.of("habitation"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(vehicule, habitation), List.of(),
                Set.of("habitation"));

        assertThat(proposition.candidates()).extracting(c -> c.rule().id()).containsExactly("r-habitation");
        assertThat(proposition.preselectedRuleId()).isEqualTo("r-habitation");
    }

    @Test
    void whenNoCandidateHasAResolvedCategoryNoneArePreselected() {
        Rule vehicule = ruleWithCategories("r-vehicule", "Facture véhicule", List.of("facture"), List.of("vehicule"), true);
        Rule habitation = ruleWithCategories("r-habitation", "Facture habitation", List.of("facture"),
                List.of("habitation"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(vehicule, habitation), List.of(),
                Set.of());

        assertThat(proposition.candidates()).isEmpty();
        assertThat(proposition.preselectedRuleId()).isNull();
    }

    @Test
    void inheritedCategoryFromTheSelectedTypeCountsTowardsTheFilter() {
        Type facture = new Type("facture", "Facture", null, null, List.of("vehicule"), null, List.of(), true);
        Rule rule = rule("r-facture", "Facture", List.of("facture"), true);
        Rule other = rule("r-autre", "Autre", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule, other), List.of(facture), Set.of());

        assertThat(proposition.candidates()).isEmpty();
    }

    private static Rule rule(String id, String name, List<String> typeIds, boolean active) {
        return new Rule(id, name, null, typeIds, List.of(), "divers", null, null, active);
    }

    private static Rule ruleWithCategories(String id, String name, List<String> typeIds,
                                            List<String> additionalCategoryIds, boolean active) {
        return new Rule(id, name, null, typeIds, additionalCategoryIds, "divers", null, null, active);
    }
}
