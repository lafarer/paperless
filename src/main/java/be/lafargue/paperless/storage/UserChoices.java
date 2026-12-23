package be.lafargue.paperless.storage;

import java.time.LocalDate;

/**
 * Choix faits dans la review (analyse §5.4), persistés avec l'analyse. Le choix de règle a trois
 * états distincts : pas encore choisi (tous les champs liés à nul/faux, la détection a la main),
 * choisi parmi les candidates détectées (reste valable tant qu'il en fait encore partie),
 * choisi en dehors des candidates par recherche libre ({@code chosenRuleIsFreeChoice}, prime
 * toujours sans être revérifié), ou explicitement « aucune règle » ({@code noRuleChosen}, prime
 * même s'il ne reste qu'une seule candidate après recalcul).
 *
 * <p>Le choix de date n'a que deux états (analyse §5.4, §7) : pas encore choisi
 * ({@code chosenDate} nul), ou choisi, qu'il s'agisse d'un candidat détecté ({@code chosenDateLabel}
 * renseigné) ou d'une saisie libre ({@code chosenDateLabel} nul) — les deux priment toujours sur un
 * recalcul, sans la réconciliation à trois états de la règle.
 */
public record UserChoices(String chosenTypeId, String chosenRuleId, boolean chosenRuleIsFreeChoice,
                           boolean noRuleChosen, LocalDate chosenDate, String chosenDateLabel) {

    public static UserChoices empty() {
        return new UserChoices(null, null, false, false, null, null);
    }

    public UserChoices withChosenTypeId(String chosenTypeId) {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel);
    }

    public UserChoices withChosenRuleId(String chosenRuleId, boolean isFreeChoice) {
        return new UserChoices(chosenTypeId, chosenRuleId, isFreeChoice, false, chosenDate, chosenDateLabel);
    }

    public UserChoices withNoRuleChosen() {
        return new UserChoices(chosenTypeId, null, false, true, chosenDate, chosenDateLabel);
    }

    public UserChoices withRuleChoiceReset() {
        return new UserChoices(chosenTypeId, null, false, false, chosenDate, chosenDateLabel);
    }

    public UserChoices withChosenDate(LocalDate chosenDate, String chosenDateLabel) {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel);
    }

    public UserChoices withDateChoiceReset() {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, null, null);
    }
}
