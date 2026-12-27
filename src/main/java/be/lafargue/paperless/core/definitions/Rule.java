package be.lafargue.paperless.core.definitions;

import java.util.List;

/**
 * Une règle (analyse §3.4).
 *
 * @param typeIds              un ou plusieurs ; la règle s'applique dès que le document a l'un de
 *                             ces types
 * @param additionalCategoryIds catégories demandées ajoutées librement, en plus de celles héritées
 *                             (lecture seule) des types de {@code typeIds} — voir
 *                             {@link RequestedCategories#effectiveFor(Rule, List)}
 * @param path                 modèle de chemin (texte fixe et jetons, ex. {@code {type}})
 * @param fileNameTemplate     facultatif, remplace le modèle de nom du type retenu
 * @param preferredDateLabels  libellés préférés pour la présélection de la date, dans l'ordre de
 *                             précédence ; prime sur {@link Type#preferredDateLabels()} du type
 *                             retenu dès que non vide (même précédence que
 *                             {@link be.lafargue.paperless.core.naming.ArchiveNaming#resolveFileNameTemplate},
 *                             tranche Dates, 6)
 */
public record Rule(String id, String name, String description, List<String> typeIds,
                    List<String> additionalCategoryIds, String path, String fileNameTemplate,
                    List<String> preferredDateLabels, boolean active) {

    public Rule {
        if (additionalCategoryIds == null) {
            additionalCategoryIds = List.of();
        }
        if (preferredDateLabels == null) {
            preferredDateLabels = List.of();
        }
    }
}
