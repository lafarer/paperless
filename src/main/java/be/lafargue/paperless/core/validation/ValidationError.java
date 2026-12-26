package be.lafargue.paperless.core.validation;

/**
 * Une violation relevée par {@link StaticValidator} (analyse §4.3, architecture §4.5).
 *
 * @param field   champ de formulaire visé (ex. {@code fileNameTemplate}, {@code path})
 * @param message texte affichable tel quel dans l'interface
 */
public record ValidationError(String field, String message) {
}
