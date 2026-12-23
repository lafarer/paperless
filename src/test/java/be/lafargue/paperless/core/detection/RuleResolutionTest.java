package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Rule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleResolutionTest {

    private final Rule ruleA = rule("r-a", "Alpha");
    private final Rule ruleB = rule("r-b", "Beta");

    @Test
    void noRuleChosenAlwaysWinsEvenWithACandidate() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA)), "r-a");

        String effective = RuleResolution.effectiveRuleId(proposition, null, false, true, List.of(ruleA));

        assertThat(effective).isNull();
    }

    @Test
    void choiceAmongCandidatesStaysValidAfterRecalculation() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA), new RuleCandidate(ruleB)), null);

        String effective = RuleResolution.effectiveRuleId(proposition, "r-b", false, false, List.of(ruleA, ruleB));

        assertThat(effective).isEqualTo("r-b");
    }

    @Test
    void choiceDroppedFromCandidatesFallsBackToDetection() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA)), "r-a");

        String effective = RuleResolution.effectiveRuleId(proposition, "r-b", false, false, List.of(ruleA, ruleB));

        assertThat(effective).isEqualTo("r-a");
    }

    @Test
    void freeChoiceOutsideCandidatesAlwaysPrimes() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA)), "r-a");

        String effective = RuleResolution.effectiveRuleId(proposition, "r-b", true, false, List.of(ruleA, ruleB));

        assertThat(effective).isEqualTo("r-b");
    }

    @Test
    void freeChoiceOfADeletedRuleFallsBackToDetection() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA)), "r-a");

        String effective = RuleResolution.effectiveRuleId(proposition, "r-deleted", true, false, List.of(ruleA));

        assertThat(effective).isEqualTo("r-a");
    }

    @Test
    void noChoiceYetUsesPreselection() {
        RuleProposition proposition = new RuleProposition(List.of(new RuleCandidate(ruleA)), "r-a");

        String effective = RuleResolution.effectiveRuleId(proposition, null, false, false, List.of(ruleA));

        assertThat(effective).isEqualTo("r-a");
    }

    private static Rule rule(String id, String name) {
        return new Rule(id, name, null, List.of("facture"), List.of(), "divers", null, null, true);
    }
}
