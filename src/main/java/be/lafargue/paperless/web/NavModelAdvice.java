package be.lafargue.paperless.web;

import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.inbox.InboxScanner;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Alimente les compteurs de la barre latérale (nombre de documents en attente, nombre de
 * définitions par type) sur chaque page, pour éviter de les recalculer dans chaque contrôleur.
 */
@ControllerAdvice
public class NavModelAdvice {

    private final InboxScanner scanner;
    private final DefinitionsStore definitionsStore;

    public NavModelAdvice(InboxScanner scanner, DefinitionsStore definitionsStore) {
        this.scanner = scanner;
        this.definitionsStore = definitionsStore;
    }

    @ModelAttribute("navCounts")
    public NavCounts navCounts() {
        return new NavCounts(
                scanner.currentDocuments().size(),
                definitionsStore.current().types().size(),
                definitionsStore.current().categories().size(),
                definitionsStore.current().tags().size(),
                definitionsStore.current().rules().size());
    }

    public record NavCounts(int inbox, int types, int categories, int tags, int rules) {
    }
}
