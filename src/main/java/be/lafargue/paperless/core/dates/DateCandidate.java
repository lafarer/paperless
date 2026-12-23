package be.lafargue.paperless.core.dates;

import java.time.LocalDate;

/** Une date trouvée dans le document, avec son libellé (analyse §7). */
public record DateCandidate(LocalDate date, String label) {
}
