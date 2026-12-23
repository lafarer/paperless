package be.lafargue.paperless.core.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Règles de normalisation de l'analyse fonctionnelle §3.6. Cette même fonction doit être
 * réutilisée telle quelle pour normaliser les mots-clés de type et les valeurs de tag (tranche 4
 * et suivantes) : l'exactitude d'une comparaison dépend de cette unicité, pas des règles
 * exactes de suppression choisies ici.
 */
public final class TextNormalizer {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");

    private TextNormalizer() {
    }

    public static String normalizeWord(String word) {
        String decomposed = Normalizer.normalize(word, Normalizer.Form.NFD);
        String withoutAccents = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String lowerCase = withoutAccents.toLowerCase(Locale.ROOT);
        return NON_ALPHANUMERIC.matcher(lowerCase).replaceAll("");
    }
}
