package be.lafargue.paperless.core.definitions;

/**
 * Un tag (analyse §3.3). Catégories demandées d'une règle (tranche 8) non représentées ici.
 */
public record Tag(String id, String name, String description, String categoryId,
                   KeywordMatch searchValues, boolean active) {
}
