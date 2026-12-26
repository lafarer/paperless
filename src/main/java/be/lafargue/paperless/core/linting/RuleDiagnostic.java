package be.lafargue.paperless.core.linting;

import java.util.List;

/**
 * Un constat du {@link RuleLinter} (analyse §6.5, architecture §4.6) : un message déjà formé en
 * français, et les identifiants des définitions concernées pour que l'écran puisse construire des
 * liens vers leurs pages d'édition respectives.
 */
public record RuleDiagnostic(String message, List<String> ruleIds, List<String> typeIds, List<String> categoryIds) {

    public RuleDiagnostic {
        if (ruleIds == null) {
            ruleIds = List.of();
        }
        if (typeIds == null) {
            typeIds = List.of();
        }
        if (categoryIds == null) {
            categoryIds = List.of();
        }
    }
}
