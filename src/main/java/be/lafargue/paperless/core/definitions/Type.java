package be.lafargue.paperless.core.definitions;

import java.util.List;

/**
 * Un type de document (analyse §3.1).
 *
 * @param requestedCategoryIds catégories que ce type demande habituellement ; alimentent les
 *                             jetons de {@code fileNameTemplate} et sont proposées en lecture
 *                             seule à toute règle qui sélectionne ce type (tranche 8)
 * @param fileNameTemplate     facultatif, remplace pour ce type le modèle par défaut global
 * @param preferredDateLabels  libellés préférés pour la présélection de la date, dans l'ordre de
 *                             précédence ; repli quand la règle retenue n'en a aucun (voir
 *                             {@link Rule#preferredDateLabels()})
 */
public record Type(String id, String name, String description, KeywordMatch keywords,
                    List<String> requestedCategoryIds, String fileNameTemplate,
                    List<String> preferredDateLabels, boolean active) {

    public Type {
        if (requestedCategoryIds == null) {
            requestedCategoryIds = List.of();
        }
        if (preferredDateLabels == null) {
            preferredDateLabels = List.of();
        }
    }
}
