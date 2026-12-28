package be.lafargue.paperless.storage;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public interface UsageStore {

    /** Enregistre la création d'une définition, aujourd'hui, si elle n'a pas déjà une entrée. */
    void recordCreated(String definitionId);

    /** Marque une utilisation aujourd'hui : incrémente le compteur, crée l'entrée si absente. */
    void recordUsed(String definitionId);

    /** Remet le compteur et la dernière utilisation à zéro ; garde la date de création. */
    void reset(String definitionId);

    /**
     * Inverse de {@link #recordUsed}, pour un archivage annulé (tranche 13) : baisse le compteur
     * d'une unité, jamais sous zéro. Ne recalcule pas la dernière utilisation (hors de portée sans
     * tout l'historique des usages, pas de cas réel qui le justifie). Sans effet si la définition
     * n'a aucune entrée.
     */
    void decrement(String definitionId);

    /** Supprime toute trace de la définition (appelé quand la définition elle-même est supprimée). */
    void delete(String definitionId);

    /**
     * Déplace l'entrée vers un nouvel identifiant (renommage avec recalcul d'id, §3.1-§3.4 de
     * l'analyse) : {@code createdAt}/{@code lastUsedAt}/{@code usageCount} conservés. Sans effet
     * si {@code oldId} n'a aucune entrée.
     */
    void rename(String oldId, String newId);

    Optional<UsageStats> find(String definitionId);

    Map<String, UsageStats> all();

    /** Dernière utilisation la plus récente d'abord, jamais utilisé en dernier (analyse §6.3). */
    default <T> List<T> sortByLastUsed(List<T> items, Function<T, String> idOf) {
        return items.stream()
                .sorted((a, b) -> {
                    LocalDate lastUsedA = find(idOf.apply(a)).map(UsageStats::lastUsedAt).orElse(null);
                    LocalDate lastUsedB = find(idOf.apply(b)).map(UsageStats::lastUsedAt).orElse(null);
                    if (lastUsedA == null && lastUsedB == null) {
                        return 0;
                    }
                    if (lastUsedA == null) {
                        return 1;
                    }
                    if (lastUsedB == null) {
                        return -1;
                    }
                    return lastUsedB.compareTo(lastUsedA);
                })
                .toList();
    }
}
