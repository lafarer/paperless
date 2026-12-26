package be.lafargue.paperless.core.validation;

import java.util.List;

/**
 * Une violation relevée par {@link StaticValidator} (analyse §4.3, architecture §4.5).
 *
 * @param field       champ de formulaire visé (ex. {@code fileNameTemplate}, {@code path})
 * @param messageKey  clé de message (bundle {@code messages*.properties}, résolue côté web avec
 *                    {@code messageArgs} — le cœur ne dépend pas de Spring, il ne fait que décrire
 *                    quoi résoudre)
 * @param messageArgs arguments positionnels du message ({@code {0}}, {@code {1}}...), jamais nul
 */
public record ValidationError(String field, String messageKey, List<Object> messageArgs) {

    public ValidationError {
        if (messageArgs == null) {
            messageArgs = List.of();
        }
    }

    public ValidationError(String field, String messageKey) {
        this(field, messageKey, List.of());
    }
}
