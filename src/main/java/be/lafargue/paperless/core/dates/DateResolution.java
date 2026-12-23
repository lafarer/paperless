package be.lafargue.paperless.core.dates;

import java.time.LocalDate;

/**
 * Résout la date effective d'un document (analyse §5.4) : un choix explicite (candidat choisi ou
 * date saisie, {@code chosenDateLabel} nul dans ce second cas) prime toujours sur un recalcul ;
 * sinon la présélection de la détection s'applique. Contrairement à la règle
 * ({@link be.lafargue.paperless.core.detection.RuleResolution}), aucune réconciliation à trois
 * états n'est nécessaire : l'analyse ne décrit qu'un candidat détecté ou une saisie, jamais un
 * choix explicite « aucune date ».
 */
public final class DateResolution {

    private DateResolution() {
    }

    public static DateCandidate effectiveDate(DateProposition proposition, LocalDate chosenDate,
                                               String chosenDateLabel) {
        if (chosenDate != null) {
            return new DateCandidate(chosenDate, chosenDateLabel);
        }
        return proposition.preselected();
    }
}
