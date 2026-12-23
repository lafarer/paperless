package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.detection.TypeResolution;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateRuleIdException;
import be.lafargue.paperless.definitions.RuleNotFoundException;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/rules")
public class RulesController {

    private final DefinitionsStore definitionsStore;
    private final InboxScanner scanner;
    private final AnalysisStore analysisStore;
    private final ValidationService validationService;

    public RulesController(DefinitionsStore definitionsStore, InboxScanner scanner, AnalysisStore analysisStore,
                            ValidationService validationService) {
        this.definitionsStore = definitionsStore;
        this.scanner = scanner;
        this.analysisStore = analysisStore;
        this.validationService = validationService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rules", definitionsStore.current().rules());
        return "rules/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) String typeId,
                           @RequestParam(required = false) String documentId,
                           Model model) {
        RuleForm form = new RuleForm();
        if (typeId != null && !typeId.isBlank()) {
            form.setTypeIds(new ArrayList<>(List.of(typeId)));
        }
        if (documentId != null) {
            prefillPathFromDocument(form, documentId);
        }
        model.addAttribute("form", form);
        populateFormModel(model, "/rules", form);
        return "rules/form";
    }

    @PostMapping
    public String create(@ModelAttribute("form") RuleForm form, BindingResult bindingResult, Model model) {
        return saveAndRedirect(form, bindingResult, model, "/rules");
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        RuleForm form = RuleForm.from(findOrThrow(id));
        model.addAttribute("form", form);
        populateFormModel(model, "/rules/" + id, form);
        return "rules/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") RuleForm form,
                          BindingResult bindingResult, Model model) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/rules/" + id);
    }

    /**
     * Recalcule la correspondance de la règle en cours de saisie (pas encore enregistrée) sur
     * tout l'inbox déjà extrait, et réaffiche le formulaire avec le résultat (analyse §6.2,
     * « Créer une règle »).
     */
    @PostMapping("/test")
    public String test(@ModelAttribute("form") RuleForm form, Model model) {
        List<String> typeIds = form.getTypeIds() == null ? List.of() : form.getTypeIds();
        List<Type> activeTypes = definitionsStore.current().types().stream().filter(Type::active).toList();

        List<String> matches = scanner.currentDocuments().stream()
                .filter(document -> document.format() instanceof SupportedFormat)
                .filter(document -> effectiveTypeIdFor(document, activeTypes).filter(typeIds::contains).isPresent())
                .map(InboxDocument::fileName)
                .toList();

        model.addAttribute("testResults", matches);
        String formAction = form.getId() == null || form.getId().isBlank() ? "/rules" : "/rules/" + form.getId();
        populateFormModel(model, formAction, form);
        return "rules/form";
    }

    private Optional<String> effectiveTypeIdFor(InboxDocument document, List<Type> activeTypes) {
        return analysisStore.find(document.contentHash())
                .filter(analysis -> analysis.status() == AnalysisStatus.EXTRACTED)
                .map(analysis -> {
                    List<String> words = analysis.extractedText().words().stream().map(Word::normalized).toList();
                    return TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());
                });
    }

    private void prefillPathFromDocument(RuleForm form, String documentId) {
        try {
            Path relativePath = DocumentId.decode(documentId);
            scanner.find(relativePath).ifPresent(document -> {
                Path parent = validationService.previewRelativePath(document).getParent();
                if (parent != null) {
                    form.setPath(parent.toString().replace(java.io.File.separatorChar, '/'));
                }
            });
        } catch (IllegalArgumentException ignored) {
            // identifiant invalide : pas de préremplissage, formulaire vide
        }
    }

    private String saveAndRedirect(RuleForm form, BindingResult bindingResult, Model model, String formAction) {
        List<String> typeIds = form.getTypeIds() == null ? List.of() : form.getTypeIds();
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (typeIds.isEmpty()) {
            bindingResult.rejectValue("typeIds", "required", "Au moins un type est requis.");
        }
        if (form.getPath() == null || form.getPath().isBlank()) {
            bindingResult.rejectValue("path", "required", "Le chemin est obligatoire.");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model, formAction, form);
            return "rules/form";
        }
        try {
            List<String> additionalCategoryIds = form.getAdditionalCategoryIds() == null
                    ? List.of() : form.getAdditionalCategoryIds();
            definitionsStore.saveRule(form.getId(), form.getName(), form.getDescription(), typeIds,
                    additionalCategoryIds, form.getPath(), form.getFileNameTemplate(), form.getPreferredDateLabel(),
                    form.isActive());
        } catch (DuplicateRuleIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction, form);
            return "rules/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return "redirect:/rules";
    }

    private Rule findOrThrow(String id) {
        return definitionsStore.current().rules().stream()
                .filter(rule -> rule.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new RuleNotFoundException(id));
    }

    private void populateFormModel(Model model, String formAction, RuleForm form) {
        model.addAttribute("formAction", formAction);
        model.addAttribute("allTypes", definitionsStore.current().types());
        model.addAttribute("allCategories", definitionsStore.current().categories());
        model.addAttribute("inheritedCategories", inheritedCategories(form));
    }

    private List<Category> inheritedCategories(RuleForm form) {
        List<String> typeIds = form.getTypeIds() == null ? List.of() : form.getTypeIds();
        List<String> inheritedIds = RequestedCategories.inheritedFor(typeIds, definitionsStore.current().types());
        return definitionsStore.current().categories().stream()
                .filter(category -> inheritedIds.contains(category.id()))
                .toList();
    }

    @ExceptionHandler(RuleNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }
}
