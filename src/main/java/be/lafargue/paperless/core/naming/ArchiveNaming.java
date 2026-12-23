package be.lafargue.paperless.core.naming;

import java.nio.file.Path;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Résolution du nom et du chemin d'archivage (analyse §4.2, §4.4). Ne connaît pas le disque : la
 * recherche d'un suffixe libre reçoit en paramètre une fonction « ce nom existe-t-il ? ».
 */
public final class ArchiveNaming {

    public static final Path DEFAULT_PATH = Path.of("divers", "a-classer");

    private ArchiveNaming() {
    }

    /**
     * Modèle par défaut global {@code {date}_{type}_{emetteur}}, parties vides retirées. Tant
     * qu'aucune des trois n'est renseignée (avant les tranches Types/Dates/Catégories), on replie
     * sur {@code fallbackStem} (le nom de fichier d'origine, sans extension) plutôt que de
     * produire un nom vide.
     */
    public static String resolveBaseName(String date, String type, String emetteur, String fallbackStem) {
        String joined = Stream.of(date, type, emetteur)
                .filter(value -> value != null && !value.isBlank())
                .map(Slugifier::slugify)
                .collect(Collectors.joining("_"));
        return joined.isEmpty() ? Slugifier.slugify(fallbackStem) : joined;
    }

    public static String uniqueFileName(String baseName, String extension, Predicate<String> fileNameExists) {
        String candidate = baseName + "." + extension;
        int suffix = 2;
        while (fileNameExists.test(candidate)) {
            candidate = baseName + "_" + suffix + "." + extension;
            suffix++;
        }
        return candidate;
    }
}
