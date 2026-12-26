package be.lafargue.paperless.core.linting;

import java.util.List;

/**
 * Un constat du {@link RuleLinter} (analyse §6.5, architecture §4.6) : une clé de message (bundle
 * {@code messages*.properties}, résolue côté web — le cœur ne dépend pas de Spring) + ses
 * arguments, et les identifiants des définitions concernées pour que l'écran puisse construire des
 * liens vers leurs pages d'édition respectives.
 *
 * @param invalidatesDefinition vrai si ce constat rend une définition active (règle, type,
 *                              catégorie ou tag) structurellement inutilisable (elle ne pourra
 *                              jamais être sélectionnée, ou jamais automatiquement) — remonté en
 *                              plus comme icône/bandeau sur les définitions concernées, par
 *                              opposition à un constat purement informatif (recouvrement,
 *                              catégorie demandée mais inutilisée dans le chemin/nom)
 */
public record RuleDiagnostic(String messageKey, List<Object> messageArgs, List<String> ruleIds, List<String> typeIds,
                              List<String> categoryIds, List<String> tagIds, boolean invalidatesDefinition) {

    public RuleDiagnostic {
        if (messageArgs == null) {
            messageArgs = List.of();
        }
        if (ruleIds == null) {
            ruleIds = List.of();
        }
        if (typeIds == null) {
            typeIds = List.of();
        }
        if (categoryIds == null) {
            categoryIds = List.of();
        }
        if (tagIds == null) {
            tagIds = List.of();
        }
    }
}
