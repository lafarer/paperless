package be.lafargue.paperless.core.dates;

import java.time.LocalDate;
import java.util.Map;

/** Jetons de nommage dérivés de la date retenue, toutes orthographes équivalentes (analyse §4.3). */
public final class DateTokens {

    private DateTokens() {
    }

    public static Map<String, String> tokensFor(LocalDate date) {
        if (date == null) {
            return Map.of();
        }
        String isoDate = date.toString();
        String year = String.format("%04d", date.getYear());
        String previousYear = String.format("%04d", date.getYear() - 1);
        String nextYear = String.format("%04d", date.getYear() + 1);
        String month = String.format("%02d", date.getMonthValue());
        String day = String.format("%02d", date.getDayOfMonth());

        return Map.ofEntries(
                Map.entry("date", isoDate),
                Map.entry("datum", isoDate),
                Map.entry("annee", year),
                Map.entry("year", year),
                Map.entry("jaar", year),
                Map.entry("annee-1", previousYear),
                Map.entry("year-1", previousYear),
                Map.entry("jaar-1", previousYear),
                Map.entry("annee+1", nextYear),
                Map.entry("year+1", nextYear),
                Map.entry("jaar+1", nextYear),
                Map.entry("mois", month),
                Map.entry("month", month),
                Map.entry("maand", month),
                Map.entry("jour", day),
                Map.entry("day", day),
                Map.entry("dag", day));
    }
}
