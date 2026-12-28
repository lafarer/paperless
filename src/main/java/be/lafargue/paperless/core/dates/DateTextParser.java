package be.lafargue.paperless.core.dates;

import be.lafargue.paperless.core.text.TextNormalizer;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconnaissance des dates dans une ligne de mots originaux (analyse §7). Correspondance par
 * position dans la liste de mots, comme {@link be.lafargue.paperless.core.definitions.KeywordMatch}
 * — pas de regex sur un texte joint, pour que la tokenisation garantisse elle-même les limites de
 * mot (ce qui exclut naturellement les formats écartés : 8 chiffres collés, chiffres séparés par
 * des espaces — aucun motif ci-dessous ne les reconnaît).
 */
public final class DateTextParser {

    private static final Pattern NUMERIC_FULL = Pattern.compile("(\\d{1,2})([/.-])(\\d{1,2})\\2(\\d{2}|\\d{4})");
    private static final Pattern ISO = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern NUMERIC_MONTH_YEAR = Pattern.compile("(\\d{1,2})([/.-])(\\d{4})");
    private static final Pattern DAY_TOKEN = Pattern.compile("(\\d{1,2})(?:er|,)?");
    private static final Pattern YEAR_TOKEN = Pattern.compile("\\d{4}");
    /** fr, nl, en (« année yyyy » -> dernier jour de l'année). */
    private static final Set<String> YEAR_WORDS = Set.of("annee", "jaar", "year");

    private DateTextParser() {
    }

    public static List<DateSpan> findIn(List<String> originalTokens) {
        List<DateSpan> spans = new ArrayList<>();
        int i = 0;
        while (i < originalTokens.size()) {
            DateSpan span = matchLetteredDayMonthYear(originalTokens, i);
            if (span == null) {
                span = matchEnglishOrder(originalTokens, i);
            }
            if (span == null) {
                span = matchLetteredMonthYear(originalTokens, i);
            }
            if (span == null) {
                span = matchYearWord(originalTokens, i);
            }
            if (span == null) {
                span = matchSingleToken(originalTokens, i);
            }
            if (span != null) {
                spans.add(span);
                i = span.endIndexExclusive();
            } else {
                i++;
            }
        }
        return spans;
    }

    private static DateSpan matchSingleToken(List<String> tokens, int i) {
        String token = tokens.get(i);
        Matcher iso = exactMatch(ISO, token);
        if (iso != null) {
            return dateSpan(i, i + 1, Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)),
                    Integer.parseInt(iso.group(3)));
        }
        Matcher full = exactMatch(NUMERIC_FULL, token);
        if (full != null) {
            int day = Integer.parseInt(full.group(1));
            int month = Integer.parseInt(full.group(3));
            int year = parseYear(full.group(4));
            return dateSpan(i, i + 1, year, month, day);
        }
        Matcher monthYear = exactMatch(NUMERIC_MONTH_YEAR, token);
        if (monthYear != null) {
            int month = Integer.parseInt(monthYear.group(1));
            int year = Integer.parseInt(monthYear.group(3));
            return dateSpan(i, i + 1, year, month, 1);
        }
        return null;
    }

    private static DateSpan matchLetteredDayMonthYear(List<String> tokens, int i) {
        if (i + 2 >= tokens.size()) {
            return null;
        }
        Matcher day = exactMatch(DAY_TOKEN, tokens.get(i));
        Integer month = day == null ? null : MonthNames.monthOf(TextNormalizer.normalizeWord(tokens.get(i + 1)));
        Matcher year = month == null ? null : exactMatch(YEAR_TOKEN, tokens.get(i + 2));
        if (day == null || month == null || year == null) {
            return null;
        }
        return dateSpan(i, i + 3, Integer.parseInt(year.group()), month, Integer.parseInt(day.group(1)));
    }

    private static DateSpan matchEnglishOrder(List<String> tokens, int i) {
        if (i + 2 >= tokens.size()) {
            return null;
        }
        Integer month = MonthNames.monthOf(TextNormalizer.normalizeWord(tokens.get(i)));
        Matcher day = month == null ? null : exactMatch(DAY_TOKEN, tokens.get(i + 1));
        Matcher year = day == null ? null : exactMatch(YEAR_TOKEN, tokens.get(i + 2));
        if (month == null || day == null || year == null) {
            return null;
        }
        return dateSpan(i, i + 3, Integer.parseInt(year.group()), month, Integer.parseInt(day.group(1)));
    }

    private static DateSpan matchLetteredMonthYear(List<String> tokens, int i) {
        if (i + 1 >= tokens.size()) {
            return null;
        }
        Integer month = MonthNames.monthOf(TextNormalizer.normalizeWord(tokens.get(i)));
        Matcher year = month == null ? null : exactMatch(YEAR_TOKEN, tokens.get(i + 1));
        if (month == null || year == null) {
            return null;
        }
        return dateSpan(i, i + 2, Integer.parseInt(year.group()), month, 1);
    }

    /**
     * Comparaison en suffixe, pas en égalité stricte : une élision (« l'année », « d'année ») reste
     * un seul token (l'apostrophe n'est pas une limite de mot à l'extraction), et
     * {@link TextNormalizer#normalizeWord} retire l'apostrophe sans séparer — « l’année » normalise
     * en {@code "lannee"}, pas {@code "l"} + {@code "annee"}.
     */
    private static DateSpan matchYearWord(List<String> tokens, int i) {
        if (i + 1 >= tokens.size()) {
            return null;
        }
        String normalized = TextNormalizer.normalizeWord(tokens.get(i));
        if (YEAR_WORDS.stream().noneMatch(normalized::endsWith)) {
            return null;
        }
        Matcher year = exactMatch(YEAR_TOKEN, tokens.get(i + 1));
        if (year == null) {
            return null;
        }
        int yearValue = Integer.parseInt(year.group());
        return dateSpan(i, i + 2, yearValue, 12, 31);
    }

    private static int parseYear(String group) {
        if (group.length() == 4) {
            return Integer.parseInt(group);
        }
        int twoDigits = Integer.parseInt(group);
        return twoDigits <= 49 ? 2000 + twoDigits : 1900 + twoDigits;
    }

    private static DateSpan dateSpan(int start, int end, int year, int month, int day) {
        try {
            return new DateSpan(LocalDate.of(year, month, day), start, end);
        } catch (DateTimeException invalidCalendarDate) {
            return null;
        }
    }

    private static Matcher exactMatch(Pattern pattern, String token) {
        Matcher matcher = pattern.matcher(token);
        return matcher.matches() ? matcher : null;
    }
}
