package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Rule;

import java.util.Comparator;
import java.util.List;

/**
 * Évaluation des règles (analyse §5.3 point 4). Sans catégorie demandée (tranche 8), la seule
 * condition évaluée ici est le type. Candidates triées par nom, faute de signal de précision tant
 * qu'il n'y a pas de catégorie demandée à départager.
 */
public final class RuleDetector {

    private RuleDetector() {
    }

    public static RuleProposition detect(String effectiveTypeId, List<Rule> activeRules) {
        List<RuleCandidate> candidates = activeRules.stream()
                .filter(Rule::active)
                .filter(rule -> effectiveTypeId != null && rule.typeIds().contains(effectiveTypeId))
                .map(RuleCandidate::new)
                .sorted(Comparator.comparing(candidate -> candidate.rule().name()))
                .toList();

        String preselectedRuleId = candidates.size() == 1 ? candidates.getFirst().rule().id() : null;
        return new RuleProposition(candidates, preselectedRuleId);
    }
}
