package be.lafargue.paperless.web;

import be.lafargue.paperless.core.linting.RuleLinter;
import be.lafargue.paperless.definitions.DefinitionsStore;
import org.springframework.context.MessageSource;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Recalcul d'id au renommage (§3.1-§3.4 de l'analyse) : quand il a eu lieu (l'id a changé), la
 * cascade sur les autres définitions peut avoir laissé un token de modèle de chemin/nom orphelin
 * (tranche 12, mécanisme distinct de la cascade elle-même — voir {@code YamlDefinitionsStore}).
 * Dans ce cas, on redirige vers l'écran de cohérence plutôt que vers la liste habituelle, pour que
 * l'utilisateur voie tout de suite ce qu'il reste à corriger.
 */
final class RenameRedirect {

    private RenameRedirect() {
    }

    static String resolve(String oldId, String newId, String newName, String normalRedirectPath,
                           DefinitionsStore definitionsStore, MessageSource messageSource,
                           RedirectAttributes redirectAttributes) {
        if (oldId == null || oldId.isBlank() || newId.equals(oldId)) {
            return "redirect:" + normalRedirectPath;
        }
        if (!RuleLinter.lint(definitionsStore.current()).isEmpty()) {
            redirectAttributes.addFlashAttribute("renameNotice",
                    Messages.resolve(messageSource, "rename.redirectNotice", List.of(newName)));
            return "redirect:/rules/lint";
        }
        return "redirect:" + normalRedirectPath;
    }
}
