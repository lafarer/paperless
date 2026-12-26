package be.lafargue.paperless.web;

import be.lafargue.paperless.core.linting.RuleDiagnostic;
import be.lafargue.paperless.core.validation.ValidationError;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;

/**
 * Résout une clé de message du cœur (`ValidationError`, `RuleDiagnostic` — purs, sans Spring) dans
 * la langue courante. Utilitaire statique plutôt qu'un bean : les tests {@code @WebMvcTest} ne
 * scannent pas les beans arbitraires, alors que le {@code MessageSource} standard y est déjà
 * présent (déjà utilisé implicitement par Thymeleaf pour tout le {@code #{...}} des templates).
 */
public final class Messages {

    private Messages() {
    }

    public static String resolve(MessageSource messageSource, String key, List<Object> args) {
        return messageSource.getMessage(key, args.toArray(), LocaleContextHolder.getLocale());
    }

    public static String resolve(MessageSource messageSource, ValidationError error) {
        return resolve(messageSource, error.messageKey(), error.messageArgs());
    }

    public static String resolve(MessageSource messageSource, RuleDiagnostic diagnostic) {
        return resolve(messageSource, diagnostic.messageKey(), diagnostic.messageArgs());
    }
}
