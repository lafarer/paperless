package be.lafargue.paperless.core.naming;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Slugification d'une partie de nom ou de chemin (analyse §4.1) : minuscules, sans accents,
 * tout ce qui n'est ni lettre ni chiffre devient un tiret, tirets répétés réduits à un seul,
 * tirets de début et de fin retirés.
 */
public final class Slugifier {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern REPEATED_HYPHENS = Pattern.compile("-{2,}");
    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");

    private Slugifier() {
    }

    public static String slugify(String value) {
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
        String withoutAccents = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String lowerCase = withoutAccents.toLowerCase(Locale.ROOT);
        String hyphenated = NON_ALPHANUMERIC.matcher(lowerCase).replaceAll("-");
        String collapsed = REPEATED_HYPHENS.matcher(hyphenated).replaceAll("-");
        return EDGE_HYPHENS.matcher(collapsed).replaceAll("");
    }
}
