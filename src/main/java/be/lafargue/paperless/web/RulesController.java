package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.detection.TypeResolution;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.linting.RuleDiagnostic;
import be.lafargue.paperless.core.linting.RuleLinter;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.core.validation.StaticValidator;
import be.lafargue.paperless.core.validation.ValidationError;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateRuleIdException;
import be.lafargue.paperless.definitions.InvalidDefinitionException;
import be.lafargue.paperless.definitions.RuleNotFoundException;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.UsageStore;
import org.springframework.context.MessageSource;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Controller
@RequestMapping("/rules")
public class RulesController {

    private final DefinitionsStore definitionsStore;
    private final InboxScanner scanner;
    private final AnalysisStore analysisStore;
    private final ValidationService validationService;
    private final UsageStore usageStore;
    private final MessageSource messageSource;

    public RulesController(DefinitionsStore definitionsStore, InboxScanner scanner, AnalysisStore analysisStore,
                            ValidationService validationService, UsageStore usageStore, MessageSource messageSource) {
        this.definitionsStore = definitionsStore;
        this.scanner = scanner;
        this.analysisStore = analysisStore;
        this.validationService = validationService;
        this.usageStore = usageStore;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "default") String sort, Model model) {
        List<Rule> rules = definitionsStore.current().rules();
        if ("lastUsed".equals(sort)) {
            rules = usageStore.sortByLastUsed(rules, Rule::id);
        }
        model.addAttribute("rules", rules);
        model.addAttribute("typeNamesByRule", typeNamesByRule());
        model.addAttribute("effectiveCategoriesByRule", effectiveCategoriesByRule());
        model.addAttribute("usageStats", usageStore.all());
        model.addAttribute("sort", sort);
        model.addAttribute("staticErrorsByRuleId", staticErrorsByRuleId(rules));
        return "rules/list";
    }

    private Map<String, String> staticErrorsByRuleId(List<Rule> rules) {
        var definitions = definitionsStore.current();
        Map<String, String> errorsByRuleId = new HashMap<>();
        for (Rule rule : rules) {
            List<ValidationError> errors = StaticValidator.validate(rule, definitions);
            if (!errors.isEmpty()) {
                errorsByRuleId.put(rule.id(),
                        errors.stream().map(error -> Messages.resolve(messageSource, error))
                                .collect(Collectors.joining(" ")));
            }
        }
        invalidatingMessagesByRuleId().forEach((ruleId, message) ->
                errorsByRuleId.merge(ruleId, message, (existing, added) -> existing + " " + added));
        return errorsByRuleId;
    }

    /**
     * Constats du {@link RuleLinter} qui rendent une règle active structurellement inutilisable
     * (type/catégorie désactivé ou supprimé, catégorie sans tag actif, règle sans type) : signal
     * lecture seule, distinct de {@link StaticValidator} (qui bloque aussi l'enregistrement) — voir
     * tranche 14 (suite).
     */
    private Map<String, String> invalidatingMessagesByRuleId() {
        Map<String, String> messagesByRuleId = new HashMap<>();
        for (RuleDiagnostic diagnostic : RuleLinter.lint(definitionsStore.current())) {
            if (!diagnostic.invalidatesDefinition()) {
                continue;
            }
            for (String ruleId : diagnostic.ruleIds()) {
                messagesByRuleId.merge(ruleId, Messages.resolve(messageSource, diagnostic),
                        (existing, added) -> existing + " " + added);
            }
        }
        return messagesByRuleId;
    }

    @GetMapping("/lint")
    public String lint(Model model) {
        List<ResolvedDiagnostic> diagnostics = RuleLinter.lint(definitionsStore.current()).stream()
                .map(d -> new ResolvedDiagnostic(Messages.resolve(messageSource, d), d.ruleIds(), d.typeIds(),
                        d.categoryIds(), d.tagIds()))
                .toList();
        model.addAttribute("diagnostics", diagnostics);
        return "rules/lint";
    }

    /** Diagnostic déjà résolu dans la langue courante, pour l'écran {@code rules/lint.html}. */
    private record ResolvedDiagnostic(String message, List<String> ruleIds, List<String> typeIds,
                                       List<String> categoryIds, List<String> tagIds) {
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable String id) throws IOException {
        definitionsStore.deleteRule(id);
        return "redirect:/rules";
    }

    @PostMapping("/{id}/reset-stats")
    public String resetStats(@PathVariable String id) {
        usageStore.reset(id);
        return "redirect:/rules";
    }

    @PostMapping("/reset-stats")
    public String resetAllStats() {
        definitionsStore.current().rules().forEach(rule -> usageStore.reset(rule.id()));
        return "redirect:/rules";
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
    public String create(@ModelAttribute("form") RuleForm form, BindingResult bindingResult, Model model,
                          RedirectAttributes redirectAttributes) {
        return saveAndRedirect(form, bindingResult, model, "/rules", redirectAttributes);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        Rule rule = findOrThrow(id);
        RuleForm form = RuleForm.from(rule);
        model.addAttribute("form", form);
        List<String> messages = new ArrayList<>(StaticValidator.validate(rule, definitionsStore.current()).stream()
                .map(error -> Messages.resolve(messageSource, error))
                .toList());
        String invalidatingMessage = invalidatingMessagesByRuleId().get(id);
        if (invalidatingMessage != null) {
            messages.add(invalidatingMessage);
        }
        model.addAttribute("staticValidationErrors", messages);
        populateFormModel(model, "/rules/" + id, form);
        return "rules/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") RuleForm form,
                          BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/rules/" + id, redirectAttributes);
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

    private String saveAndRedirect(RuleForm form, BindingResult bindingResult, Model model, String formAction,
                                    RedirectAttributes redirectAttributes) {
        form.setPath(ArchiveNaming.stripSlashes(form.getPath()));
        form.setFileNameTemplate(ArchiveNaming.stripSlashes(form.getFileNameTemplate()));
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
        Rule saved;
        try {
            List<String> additionalCategoryIds = RequestedCategories
                    .deduceFromPathAndFileNameTemplate(form.getPath(), form.getFileNameTemplate(),
                            definitionsStore.current().categories())
                    .stream().map(Category::id).toList();
            saved = definitionsStore.saveRule(form.getId(), form.getName(), form.getDescription(), typeIds,
                    additionalCategoryIds, form.getPath(), form.getFileNameTemplate(),
                    splitPreferredDateLabels(form.getPreferredDateLabelsText()), form.isActive());
        } catch (DuplicateRuleIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction, form);
            return "rules/form";
        } catch (InvalidDefinitionException e) {
            rejectStaticErrors(bindingResult, e.errors(), messageSource);
            populateFormModel(model, formAction, form);
            return "rules/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return RenameRedirect.resolve(form.getId(), saved.id(), saved.name(), "/rules", definitionsStore,
                messageSource, redirectAttributes);
    }

    private static void rejectStaticErrors(BindingResult bindingResult, List<ValidationError> errors,
                                            MessageSource messageSource) {
        for (ValidationError error : errors) {
            bindingResult.rejectValue(error.field(), "static", Messages.resolve(messageSource, error));
        }
    }

    private static List<String> splitPreferredDateLabels(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(part -> !part.isEmpty()).toList();
    }

    @GetMapping("/deduce-categories")
    public String deduceCategories(@RequestParam(required = false) List<String> typeIds,
                                    @RequestParam(required = false) String path,
                                    @RequestParam(required = false) String fileNameTemplate, Model model) {
        RuleForm probe = new RuleForm();
        probe.setTypeIds(typeIds == null ? List.of() : typeIds);
        probe.setPath(path);
        probe.setFileNameTemplate(fileNameTemplate);
        model.addAttribute("effectiveCategories", effectiveCategories(probe));

        List<String> unknownPathTokens = unknownPathTokens(path);
        model.addAttribute("pathError", unknownPathTokens.isEmpty() ? null
                : Messages.resolve(messageSource, "validation.unknownTokens", List.of(String.join(", ", unknownPathTokens))));
        List<String> unknownFileNameTokens = unknownFileNameTokens(fileNameTemplate);
        model.addAttribute("fileNameTemplateError", unknownFileNameTokens.isEmpty() ? null
                : Messages.resolve(messageSource, "validation.unknownTokens", List.of(String.join(", ", unknownFileNameTokens))));
        return "rules/form :: deducedCategoriesContent";
    }

    private List<String> unknownPathTokens(String path) {
        return StaticValidator.unknownTokenNames(path, definitionsStore.current().categories(), true);
    }

    private List<String> unknownFileNameTokens(String fileNameTemplate) {
        return StaticValidator.unknownTokenNames(fileNameTemplate, definitionsStore.current().categories(), false);
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Rule rule = findOrThrow(id);
        definitionsStore.saveRule(rule.id(), rule.name(), rule.description(), rule.typeIds(),
                rule.additionalCategoryIds(), rule.path(), rule.fileNameTemplate(), rule.preferredDateLabels(),
                !rule.active());
        return "redirect:/rules";
    }

    private Map<String, String> typeNamesByRule() {
        List<Type> types = definitionsStore.current().types();
        return definitionsStore.current().rules().stream()
                .collect(Collectors.toMap(Rule::id, rule -> rule.typeIds().stream()
                        .flatMap(typeId -> types.stream().filter(type -> type.id().equals(typeId)))
                        .map(Type::name)
                        .collect(Collectors.joining(", "))));
    }

    private Map<String, List<Category>> effectiveCategoriesByRule() {
        List<Type> types = definitionsStore.current().types();
        List<Category> categories = definitionsStore.current().categories();
        return definitionsStore.current().rules().stream()
                .collect(Collectors.toMap(Rule::id, rule -> {
                    List<String> ids = RequestedCategories.effectiveFor(rule, types);
                    return categories.stream().filter(category -> ids.contains(category.id())).toList();
                }));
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
        model.addAttribute("effectiveCategories", effectiveCategories(form));
        model.addAttribute("availableTokens", RequestedCategories.availableTokenNames(definitionsStore.current().categories()));
        model.addAttribute("defaultPath", defaultPath());
        model.addAttribute("defaultFileNameTemplate", ArchiveNaming.DEFAULT_NAME_TEMPLATE);
    }

    private static String defaultPath() {
        return StreamSupport.stream(ArchiveNaming.DEFAULT_PATH.spliterator(), false)
                .map(Path::toString)
                .collect(Collectors.joining("/"));
    }

    /**
     * Catégories demandées effectives de la règle en cours de saisie : héritées (lecture seule)
     * des types sélectionnés, plus celles déduites du chemin et du nom de fichier propres à la
     * règle — une seule indication fusionnée, les deux sources étant désormais déduites et non
     * choisies (tranche 8 révisée).
     */
    private List<Category> effectiveCategories(RuleForm form) {
        List<String> typeIds = form.getTypeIds() == null ? List.of() : form.getTypeIds();
        List<Category> categories = definitionsStore.current().categories();
        List<String> inheritedIds = RequestedCategories.inheritedFor(typeIds, definitionsStore.current().types());
        List<String> deducedIds = RequestedCategories
                .deduceFromPathAndFileNameTemplate(form.getPath(), form.getFileNameTemplate(), categories)
                .stream().map(Category::id).toList();
        return categories.stream()
                .filter(category -> inheritedIds.contains(category.id()) || deducedIds.contains(category.id()))
                .toList();
    }

    @ExceptionHandler(RuleNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }
}
