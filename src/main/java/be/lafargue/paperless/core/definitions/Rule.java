package be.lafargue.paperless.core.definitions;

import java.util.List;

/**
 * Une règle (analyse §3.4). Catégories demandées non représentées ici — elles n'ont de sens
 * qu'avec les tags (tranche Catégories demandées, 8).
 *
 * @param typeIds            un ou plusieurs ; la règle s'applique dès que le document a l'un de
 *                            ces types
 * @param path                modèle de chemin (texte fixe et jetons, ex. {@code {type}})
 * @param fileNameTemplate    facultatif, remplace le modèle de nom du type retenu
 * @param preferredDateLabel  facultatif, oriente la présélection de la date (tranche Dates, 6) —
 *                            sans effet avant cette tranche
 */
public record Rule(String id, String name, String description, List<String> typeIds, String path,
                    String fileNameTemplate, String preferredDateLabel, boolean active) {
}
