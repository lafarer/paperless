package be.lafargue.paperless.storage;

import be.lafargue.paperless.core.detection.TagChoice;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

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
 *
 * <p>Le choix de tag, par catégorie ({@code tagChoices}, clé = id de catégorie), suit la même forme
 * à deux états que la date : une entrée absente de la map veut dire « pas encore choisi » ; une
 * entrée présente ({@link TagChoice}, tag retenu ou saisie libre) prime toujours sur un recalcul.
 */
public record UserChoices(String chosenTypeId, String chosenRuleId, boolean chosenRuleIsFreeChoice,
                           boolean noRuleChosen, LocalDate chosenDate, String chosenDateLabel,
                           Map<String, TagChoice> tagChoices) {

    public static UserChoices empty() {
        return new UserChoices(null, null, false, false, null, null, Map.of());
    }

    public UserChoices withChosenTypeId(String chosenTypeId) {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel, tagChoices);
    }

    public UserChoices withChosenRuleId(String chosenRuleId, boolean isFreeChoice) {
        return new UserChoices(chosenTypeId, chosenRuleId, isFreeChoice, false, chosenDate, chosenDateLabel,
                tagChoices);
    }

    public UserChoices withNoRuleChosen() {
        return new UserChoices(chosenTypeId, null, false, true, chosenDate, chosenDateLabel, tagChoices);
    }

    public UserChoices withRuleChoiceReset() {
        return new UserChoices(chosenTypeId, null, false, false, chosenDate, chosenDateLabel, tagChoices);
    }

    public UserChoices withChosenDate(LocalDate chosenDate, String chosenDateLabel) {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel, tagChoices);
    }

    public UserChoices withDateChoiceReset() {
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, null, null,
                tagChoices);
    }

    public TagChoice tagChoice(String categoryId) {
        return tagChoices().getOrDefault(categoryId, TagChoice.empty());
    }

    public UserChoices withTagChoice(String categoryId, TagChoice choice) {
        Map<String, TagChoice> updated = new HashMap<>(tagChoices());
        updated.put(categoryId, choice);
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel, Map.copyOf(updated));
    }

    public UserChoices withTagChoiceReset(String categoryId) {
        Map<String, TagChoice> updated = new HashMap<>(tagChoices());
        updated.remove(categoryId);
        return new UserChoices(chosenTypeId, chosenRuleId, chosenRuleIsFreeChoice, noRuleChosen, chosenDate,
                chosenDateLabel, Map.copyOf(updated));
    }

    public Map<String, TagChoice> tagChoices() {
        return tagChoices != null ? tagChoices : Map.of();
    }
}
