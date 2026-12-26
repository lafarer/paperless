package be.lafargue.paperless.storage;

import java.time.LocalDate;
import java.util.List;

/**
 * Une ligne de {@code historique.jsonl} (architecture §6.4, §8, D11). {@code originPath} et
 * {@code archivePath} sont des {@code String}, pas des {@code java.nio.file.Path}, pour la même
 * raison que {@link StoredAnalysis#relativePath()} : la sérialisation par défaut d'un {@code Path}
 * résoudrait un chemin relatif en URI absolue liée au répertoire courant de la JVM.
 *
 * @param recordedUsageIds identifiants de définitions (type, règle, catégories, tags) réellement
 *                          passés à {@code UsageStore.recordUsed} au moment de l'archivage — rejoués
 *                          en sens inverse ({@code UsageStore.decrement}) si l'archivage est annulé,
 *                          sans dépendre des définitions encore en vigueur plus tard
 */
public record ArchivingEntry(
        String id,
        String originPath,
        String archivePath,
        String contentHash,
        LocalDate archivedAt,
        boolean cancelled,
        List<String> recordedUsageIds) {

    public ArchivingEntry withCancelled() {
        return new ArchivingEntry(id, originPath, archivePath, contentHash, archivedAt, true, recordedUsageIds);
    }
}
