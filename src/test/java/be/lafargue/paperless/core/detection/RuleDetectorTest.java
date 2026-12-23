package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Rule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleDetectorTest {

    @Test
    void singleMatchingActiveRuleIsPreselected() {
        Rule rule = rule("r-facture", "Facture Engie", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule));

        assertThat(proposition.preselectedRuleId()).isEqualTo("r-facture");
        assertThat(proposition.candidates()).hasSize(1);
    }

    @Test
    void multipleMatchingRulesYieldNoPreselection() {
        Rule a = rule("r-a", "Alpha", List.of("facture"), true);
        Rule b = rule("r-b", "Beta", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(a, b));

        assertThat(proposition.preselectedRuleId()).isNull();
        assertThat(proposition.candidates()).extracting(c -> c.rule().id()).containsExactly("r-a", "r-b");
    }

    @Test
    void inactiveRuleIsIgnored() {
        Rule rule = rule("r-facture", "Facture", List.of("facture"), false);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule));

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void ruleNotCoveringTypeIsNotACandidate() {
        Rule rule = rule("r-facture", "Facture", List.of("autre-type"), true);

        RuleProposition proposition = RuleDetector.detect("facture", List.of(rule));

        assertThat(proposition.candidates()).isEmpty();
    }

    @Test
    void nullEffectiveTypeYieldsNoCandidates() {
        Rule rule = rule("r-facture", "Facture", List.of("facture"), true);

        RuleProposition proposition = RuleDetector.detect(null, List.of(rule));

        assertThat(proposition.candidates()).isEmpty();
    }

    private static Rule rule(String id, String name, List<String> typeIds, boolean active) {
        return new Rule(id, name, null, typeIds, "divers", null, null, active);
    }
}
