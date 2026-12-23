package be.lafargue.paperless.storage;

/**
 * Choix faits dans la review (analyse §5.4), persistés avec l'analyse. Le choix de règle a trois
 * états distincts : pas encore choisi (tous les champs liés à nul/faux, la détection a la main),
 * choisi parmi les candidates détectées (reste valable tant qu'il en fait encore partie),
 * choisi en dehors des candidates par recherche libre ({@code chosenRuleIsFreeChoice}, prime
 * toujours sans être revérifié), ou explicitement « aucune règle » ({@code noRuleChosen}, prime
 * même s'il ne reste qu'une seule candidate après recalcul).
 */
public record UserChoices(String chosenTypeId, String chosenRuleId, boolean chosenRuleIsFreeChoice,
                           boolean noRuleChosen) {

    public static UserChoices empty() {
        return new UserChoices(null, null, false, false);
    }

    public UserChoices withChosenTypeId(String chosenTypeId) {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen);
    }

    public UserChoices withChosenRuleId(String chosenRuleId, boolean isFreeChoice) {
        return new UserChoices(chosenTypeId, chosenRuleId, isFreeChoice, false);
    }

    public UserChoices withNoRuleChosen() {
        return new UserChoices(chosenTypeId, null, false, true);
    }

    public UserChoices withRuleChoiceReset() {
        return new UserChoices(chosenTypeId, null, false, false);
    }
}
