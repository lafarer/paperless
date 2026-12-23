package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Évaluation des règles (analyse §5.3 point 4, §3.4). Filtre par type, puis — s'il reste plus d'un
 * candidat — par catégories demandées entièrement résolues : un candidat seul n'est jamais écarté
 * par ce second filtre, quelles que soient ses catégories (la review demande la valeur manquante).
 */
public final class RuleDetector {

    private RuleDetector() {
    }

    public static RuleProposition detect(String effectiveTypeId, List<Rule> activeRules, List<Type> allTypes,
                                          Set<String> categoryIdsWithResolvedValue) {
        List<RuleCandidate> matchingType = activeRules.stream()
                .filter(Rule::active)
                .filter(rule -> effectiveTypeId != null && rule.typeIds().contains(effectiveTypeId))
                .map(RuleCandidate::new)
                .sorted(Comparator.comparing(candidate -> candidate.rule().name()))
                .toList();

        List<RuleCandidate> candidates = matchingType.size() <= 1 ? matchingType
                : matchingType.stream()
                        .filter(candidate -> RequestedCategories.effectiveFor(candidate.rule(), allTypes).stream()
                                .allMatch(categoryIdsWithResolvedValue::contains))
                        .toList();

        String preselectedRuleId = candidates.size() == 1 ? candidates.getFirst().rule().id() : null;
        return new RuleProposition(candidates, preselectedRuleId);
    }
}
