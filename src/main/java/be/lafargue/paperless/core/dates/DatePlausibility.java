package be.lafargue.paperless.core.dates;

import java.time.LocalDate;

/** Contrôle de plausibilité d'une date trouvée (analyse §7) : entre 1950 et deux ans après aujourd'hui. */
public final class DatePlausibility {

    private static final LocalDate EARLIEST = LocalDate.of(1950, 1, 1);

    private DatePlausibility() {
    }

    public static boolean isPlausible(LocalDate date, LocalDate today) {
        LocalDate latest = today.plusYears(2);
        return !date.isBefore(EARLIEST) && !date.isAfter(latest);
    }
}
