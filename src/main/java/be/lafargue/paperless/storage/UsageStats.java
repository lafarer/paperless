package be.lafargue.paperless.storage;

import java.time.LocalDate;

/**
 * Statistiques d'utilisation d'une définition (type, catégorie, tag ou règle), analyse §3.7.
 */
public record UsageStats(String definitionId, LocalDate createdAt, LocalDate lastUsedAt, int usageCount) {
}
