package be.lafargue.paperless.core.detection;

import java.util.List;

/** Résultat de l'évaluation des règles (analyse §5.3 point 4). {@code preselectedRuleId} est nul si aucune
 * règle n'est valide, ou si plusieurs le sont (l'utilisateur choisit alors). */
public record RuleProposition(List<RuleCandidate> candidates, String preselectedRuleId) {
}
