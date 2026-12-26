package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.storage.ArchivingHistoryStore;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Controller
@RequestMapping("/history")
public class HistoryController {

    private final ArchivingHistoryStore historyStore;
    private final ValidationService validationService;
    private final MessageSource messageSource;

    public HistoryController(ArchivingHistoryStore historyStore, ValidationService validationService,
                              MessageSource messageSource) {
        this.historyStore = historyStore;
        this.validationService = validationService;
        this.messageSource = messageSource;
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
        String messageKey = switch (result) {
            case CANCELLED -> null;
            case NOT_FOUND -> "history.cancel.notFound";
            case ALREADY_CANCELLED -> "history.cancel.alreadyCancelled";
            case FILE_MISSING -> "history.cancel.fileMissing";
            case HASH_CHANGED -> "history.cancel.hashChanged";
        };
        String error = messageKey == null ? null : Messages.resolve(messageSource, messageKey, List.of());
        if (error != null) {
            redirectAttributes.addFlashAttribute("cancelError", error);
        }
        return "redirect:/history";
    }
}
