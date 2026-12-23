package be.lafargue.paperless.core.dates;

import java.time.LocalDate;

/** Une date trouvée dans une ligne de mots, avec son empan (analyse §7). */
public record DateSpan(LocalDate date, int startIndex, int endIndexExclusive) {
}
