package be.lafargue.paperless.core.definitions;

/**
 * Un type de document (analyse §3.1). Catégories demandées et nom de fichier spécifique
 * arrivent avec la tranche Catégories demandées (8) — pas encore de cas réel ici.
 */
public record Type(String id, String name, String description, KeywordMatch keywords, boolean active) {
}
