package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.Word;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Libellé d'une date trouvée (analyse §7) : le texte qui précède sur la même ligne depuis
 * {@code fromIndex} (la fin de l'empan précédent sur cette ligne, 0 pour le premier), sinon
 * l'en-tête de colonne juste au-dessus (mots dont le rectangle chevauche horizontalement celui de
 * la date), sinon une chaîne vide. {@code fromIndex} borne la recherche à ce qui sépare deux
 * dates sur une même ligne (ex. « du 01/05/2008 au 01/08/2008 » → libellés « du » et « au »,
 * jamais « du 01/05/2008 au »).
 */
public final class DateLabelFinder {

    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[\\s:,.]+$");

    private DateLabelFinder() {
    }

    public static String findLabel(List<List<Word>> lines, int lineIndex, int fromIndex, DateSpan span) {
        List<Word> line = lines.get(lineIndex);
        String precedingText = joinOriginal(line.subList(fromIndex, span.startIndex()));
        if (!precedingText.isBlank()) {
            return precedingText;
        }
        return findColumnHeader(lines, lineIndex, line, span);
    }

    private static String findColumnHeader(List<List<Word>> lines, int lineIndex, List<Word> line, DateSpan span) {
        NormalizedRect first = line.get(span.startIndex()).rect();
        NormalizedRect last = line.get(span.endIndexExclusive() - 1).rect();
        double spanX0 = first.x0();
        double spanX1 = last.x1();
        for (int above = lineIndex - 1; above >= 0; above--) {
            List<Word> overlapping = lines.get(above).stream()
                    .filter(word -> overlapsHorizontally(word.rect(), spanX0, spanX1))
                    .toList();
            if (!overlapping.isEmpty()) {
                return joinOriginal(overlapping);
            }
        }
        return "";
    }

    private static boolean overlapsHorizontally(NormalizedRect rect, double spanX0, double spanX1) {
        return rect.x0() < spanX1 && rect.x1() > spanX0;
    }

    private static String joinOriginal(List<Word> words) {
        String joined = words.stream().map(Word::original).reduce((a, b) -> a + " " + b).orElse("");
        return TRAILING_PUNCTUATION.matcher(joined).replaceAll("").trim();
    }
}
