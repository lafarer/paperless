package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.TextNormalizer;

import java.util.HashMap;
import java.util.Map;

/** Noms de mois en français, néerlandais et anglais, abrégés compris (analyse §7). */
public final class MonthNames {

    private static final Map<String, Integer> BY_NORMALIZED_NAME = buildMap();

    private MonthNames() {
    }

    /** {@code null} si {@code normalizedToken} n'est le nom (ou l'abréviation) d'aucun mois connu. */
    public static Integer monthOf(String normalizedToken) {
        return BY_NORMALIZED_NAME.get(normalizedToken);
    }

    private static Map<String, Integer> buildMap() {
        Map<String, Integer> map = new HashMap<>();
        put(map, 1, "janvier", "jan", "januari", "january");
        put(map, 2, "fevrier", "fev", "februari", "feb", "february");
        put(map, 3, "mars", "mar", "maart", "mrt", "march");
        put(map, 4, "avril", "avr", "april", "apr");
        put(map, 5, "mai", "mei", "may");
        put(map, 6, "juin", "jun", "juni", "june");
        put(map, 7, "juillet", "juil", "jul", "juli", "july");
        put(map, 8, "aout", "aug", "augustus", "august");
        put(map, 9, "septembre", "sept", "sep", "september");
        put(map, 10, "octobre", "oct", "oktober", "october");
        put(map, 11, "novembre", "nov", "november");
        put(map, 12, "decembre", "dec", "december");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Integer> map, int month, String... names) {
        for (String name : names) {
            map.put(TextNormalizer.normalizeWord(name), month);
        }
    }
}
