package be.lafargue.paperless.storage;

import be.lafargue.paperless.core.detection.TagChoice;
import be.lafargue.paperless.core.text.ExtractedText;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * Forme persistée dans {@code analyses/<sha256>.json}. Jackson 3 tolère par défaut un champ
 * manquant à la lecture et un champ inconnu dans le JSON (voir {@link JsonAnalysisStore}), ce qui
 * permet d'ajouter ce genre de champ sans migration.
 *
 * <p>{@code relativePath} est un {@code String}, pas un {@code java.nio.file.Path} : la
 * sérialisation Jackson par défaut d'un {@code Path} passe par {@code toUri()}, qui résout un
 * chemin relatif en URI absolue liée au répertoire courant de la JVM — faux et non portable ici,
 * où ce chemin doit rester relatif à la racine de l'inbox.
 *
 * @param extractedText null tant que {@code status != EXTRACTED}
 * @param extractedAt   null tant que {@code status != EXTRACTED}
 * @param errorMessage  non-null seulement si {@code status == ERROR}
 * @param choices       choix faits dans la review (analyse §5.4) ; l'accesseur ne retourne jamais
 *                      nul (voir ci-dessous), même si un fichier plus ancien ne porte pas ce champ
 */
public record StoredAnalysis(
        int version,
        String relativePath,
        String contentHash,
        AnalysisStatus status,
        ExtractedText extractedText,
        Instant extractedAt,
        String errorMessage,
        UserChoices choices) {

    public UserChoices choices() {
        return choices != null ? choices : UserChoices.empty();
    }

    public String chosenTypeId() {
        return choices().chosenTypeId();
    }

    public String chosenRuleId() {
        return choices().chosenRuleId();
    }

    public boolean chosenRuleIsFreeChoice() {
        return choices().chosenRuleIsFreeChoice();
    }

    public boolean noRuleChosen() {
        return choices().noRuleChosen();
    }

    public LocalDate chosenDate() {
        return choices().chosenDate();
    }

    public String chosenDateLabel() {
        return choices().chosenDateLabel();
    }

    public StoredAnalysis withChosenTypeId(String chosenTypeId) {
        return withChoices(choices().withChosenTypeId(chosenTypeId));
    }

    public StoredAnalysis withChosenRuleId(String chosenRuleId, boolean isFreeChoice) {
        return withChoices(choices().withChosenRuleId(chosenRuleId, isFreeChoice));
    }

    public StoredAnalysis withNoRuleChosen() {
        return withChoices(choices().withNoRuleChosen());
    }

    public StoredAnalysis withRuleChoiceReset() {
        return withChoices(choices().withRuleChoiceReset());
    }

    public StoredAnalysis withChosenDate(LocalDate chosenDate, String chosenDateLabel) {
        return withChoices(choices().withChosenDate(chosenDate, chosenDateLabel));
    }

    public StoredAnalysis withDateChoiceReset() {
        return withChoices(choices().withDateChoiceReset());
    }

    public Map<String, TagChoice> tagChoices() {
        return choices().tagChoices();
    }

    public TagChoice tagChoice(String categoryId) {
        return choices().tagChoice(categoryId);
    }

    public StoredAnalysis withTagChoice(String categoryId, TagChoice choice) {
        return withChoices(choices().withTagChoice(categoryId, choice));
    }

    public StoredAnalysis withTagChoiceReset(String categoryId) {
        return withChoices(choices().withTagChoiceReset(categoryId));
    }

    private StoredAnalysis withChoices(UserChoices choices) {
        return new StoredAnalysis(version, relativePath, contentHash, status, extractedText, extractedAt,
                errorMessage, choices);
    }
}
