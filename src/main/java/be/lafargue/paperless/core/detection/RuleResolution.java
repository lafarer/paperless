package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Rule;

import java.util.List;

/**
 * Résout la règle effective d'un document (analyse §5.4) : trois états distincts pour le choix
 * persisté — « aucune règle » prime toujours ; un choix hors candidates (recherche libre) prime
 * toujours tant que la règle existe encore ; un choix parmi les candidates ne reste valable que
 * tant qu'il en fait encore partie après recalcul, sinon la détection reprend la main.
 */
public final class RuleResolution {

    private RuleResolution() {
    }

    public static String effectiveRuleId(RuleProposition proposition, String chosenRuleId,
                                          boolean chosenRuleIsFreeChoice, boolean noRuleChosen, List<Rule> allRules) {
        if (noRuleChosen) {
            return null;
        }
        if (chosenRuleId != null) {
            if (chosenRuleIsFreeChoice) {
                boolean stillExists = allRules.stream().anyMatch(rule -> rule.id().equals(chosenRuleId));
                return stillExists ? chosenRuleId : proposition.preselectedRuleId();
            }
            boolean stillCandidate = proposition.candidates().stream()
                    .anyMatch(candidate -> candidate.rule().id().equals(chosenRuleId));
            return stillCandidate ? chosenRuleId : proposition.preselectedRuleId();
        }
        return proposition.preselectedRuleId();
    }
}
