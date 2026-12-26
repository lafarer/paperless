package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.storage.ArchivingHistoryStore;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;

@Controller
@RequestMapping("/history")
public class HistoryController {

    private final ArchivingHistoryStore historyStore;
    private final ValidationService validationService;

    public HistoryController(ArchivingHistoryStore historyStore, ValidationService validationService) {
        this.historyStore = historyStore;
        this.validationService = validationService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("entries", historyStore.findAll());
        return "history/list";
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable String id, RedirectAttributes redirectAttributes) {
        ValidationService.CancellationResult result;
        try {
            result = validationService.cancel(id);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String error = switch (result) {
            case CANCELLED -> null;
            case NOT_FOUND -> "Entrée d'historique introuvable.";
            case ALREADY_CANCELLED -> "Cet archivage a déjà été annulé.";
            case FILE_MISSING -> "Annulation impossible : le fichier archivé n'est plus présent.";
            case HASH_CHANGED -> "Annulation impossible : le fichier archivé a été modifié depuis.";
        };
        if (error != null) {
            redirectAttributes.addFlashAttribute("cancelError", error);
        }
        return "redirect:/history";
    }
}
