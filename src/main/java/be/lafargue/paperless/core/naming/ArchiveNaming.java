package be.lafargue.paperless.core.naming;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Résolution du nom et du chemin d'archivage (analyse §4.2, §4.4). Ne connaît pas le disque : la
 * recherche d'un suffixe libre reçoit en paramètre une fonction « ce nom existe-t-il ? ».
 */
public final class ArchiveNaming {

    public static final Path DEFAULT_PATH = Path.of("divers", "a-classer");

    /** Modèle par défaut global (analyse §4.2). */
    public static final String DEFAULT_NAME_TEMPLATE = "{date}_{type}";

    private static final Pattern TOKEN = Pattern.compile("\\{([a-zA-Z0-9+-]+)}");

    private ArchiveNaming() {
    }

    /**
     * Résout un modèle de nom (parties séparées par {@code _}). Chaque jeton {@code {jeton}}
     * trouvé dans une partie (seul, ou combiné à du texte fixe et/ou d'autres jetons, ex.
     * {@code {annee}-{mois}}) est remplacé par sa valeur dans {@code tokenValues} ; dès qu'un seul
     * jeton d'une partie est inconnu ou sans valeur, la partie entière est traitée comme absente et
     * retirée, comme une valeur facultative manquante (§4.2) — jamais de partie à moitié résolue.
     * Replie sur {@code fallbackStem} si tout est vide.
     */
    public static String resolveBaseName(String template, Map<String, String> tokenValues, String fallbackStem) {
        String joined = resolveTemplate(template, tokenValues, "_");
        return joined.isEmpty() ? Slugifier.slugify(fallbackStem) : joined;
    }

    /** Même mécanique que {@link #resolveBaseName}, pour un chemin (parties séparées par {@code /}). */
    public static String resolvePath(String template, Map<String, String> tokenValues) {
        return resolveTemplate(template, tokenValues, "/");
    }

    /**
     * Résolution du modèle de nom (analyse §4.2, architecture §4.4) : celui de la règle choisie,
     * sinon celui du type effectivement retenu, sinon le modèle par défaut global.
     */
    public static String resolveFileNameTemplate(String ruleTemplate, String typeTemplate) {
        if (ruleTemplate != null && !ruleTemplate.isBlank()) {
            return ruleTemplate;
        }
        if (typeTemplate != null && !typeTemplate.isBlank()) {
            return typeTemplate;
        }
        return DEFAULT_NAME_TEMPLATE;
    }

    /** Noms des jetons {@code {jeton}} présents dans un modèle de nom (parties séparées par {@code _}). */
    public static List<String> tokenNames(String template) {
        return tokenNames(template, "_");
    }

    /** Même mécanique que {@link #tokenNames(String)}, pour un chemin (parties séparées par {@code /}). */
    public static List<String> pathTokenNames(String template) {
        return tokenNames(template, "/");
    }

    /** Tous les jetons {@code {jeton}} d'une partie, qu'elle en contienne un seul ou plusieurs combinés. */
    private static List<String> tokenNames(String template, String delimiter) {
        if (template == null || template.isBlank()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (String part : template.split(Pattern.quote(delimiter))) {
            Matcher matcher = TOKEN.matcher(part);
            while (matcher.find()) {
                names.add(matcher.group(1));
            }
        }
        return names;
    }

    /**
     * Retire les {@code /} de début et de fin d'un chemin ou d'un nom de fichier saisi, et
     * ramène une valeur vide à {@code null} (un champ facultatif laissé vide doit être absent,
     * pas une chaîne vide qui primerait à tort sur le niveau suivant — voir
     * {@link #resolveFileNameTemplate}).
     */
    public static String stripSlashes(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.replaceAll("^/+|/+$", "");
        return stripped.isBlank() ? null : stripped;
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

    private static String resolveTemplate(String template, Map<String, String> tokenValues, String delimiter) {
        return Arrays.stream(template.split(Pattern.quote(delimiter)))
                .map(part -> resolvePart(part, tokenValues))
                .filter(value -> value != null && !value.isBlank())
                .map(Slugifier::slugify)
                .collect(Collectors.joining(delimiter));
    }

    /**
     * Substitue chaque jeton de la partie par sa valeur ; {@code null} dès qu'un seul jeton
     * manque, pour que {@link #resolveTemplate} retire la partie entière plutôt que de la laisser
     * à moitié résolue.
     */
    private static String resolvePart(String part, Map<String, String> tokenValues) {
        Matcher matcher = TOKEN.matcher(part);
        StringBuilder resolved = new StringBuilder();
        int lastEnd = 0;
        while (matcher.find()) {
            String value = tokenValues.get(matcher.group(1));
            if (value == null) {
                return null;
            }
            resolved.append(part, lastEnd, matcher.start()).append(value);
            lastEnd = matcher.end();
        }
        resolved.append(part, lastEnd, part.length());
        return resolved.toString();
    }
}
