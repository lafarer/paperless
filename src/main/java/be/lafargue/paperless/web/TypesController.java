package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.linting.RuleDiagnostic;
import be.lafargue.paperless.core.linting.RuleLinter;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.validation.StaticValidator;
import be.lafargue.paperless.core.validation.ValidationError;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTypeIdException;
import be.lafargue.paperless.definitions.InvalidDefinitionException;
import be.lafargue.paperless.definitions.TypeNotFoundException;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/types")
public class TypesController {

    private final DefinitionsStore definitionsStore;
    private final UsageStore usageStore;
    private final MessageSource messageSource;

    public TypesController(DefinitionsStore definitionsStore, UsageStore usageStore, MessageSource messageSource) {
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "default") String sort,
                        @RequestParam(defaultValue = "all") String filter, Model model) {
        List<Type> types = definitionsStore.current().types();
        if ("lastUsed".equals(sort)) {
            types = usageStore.sortByLastUsed(types, Type::id);
        }
        types = filterTypes(types, filter);
        model.addAttribute("types", types);
        model.addAttribute("categories", definitionsStore.current().categories());
        model.addAttribute("usageStats", usageStore.all());
        model.addAttribute("sort", sort);
        model.addAttribute("filter", filter);
        model.addAttribute("filterRuleOptions", definitionsStore.current().rules());
        model.addAttribute("filterCategoryOptions", definitionsStore.current().categories());
        model.addAttribute("staticErrorsByTypeId", staticErrorsByTypeId(types));
        model.addAttribute("rulesByTypeId", rulesByTypeId());
        return "types/list";
    }

    /** Filtre la liste des types par règle (qui le cite) ou par catégorie (qu'il demande). */
    private List<Type> filterTypes(List<Type> types, String filter) {
        if (filter == null || "all".equals(filter)) {
            return types;
        }
        if (filter.startsWith("rule:")) {
            String ruleId = filter.substring("rule:".length());
            Set<String> typeIdsForRule = definitionsStore.current().rules().stream()
                    .filter(rule -> rule.id().equals(ruleId))
                    .flatMap(rule -> rule.typeIds().stream())
                    .collect(Collectors.toSet());
            return types.stream().filter(type -> typeIdsForRule.contains(type.id())).toList();
        }
        if (filter.startsWith("category:")) {
            String categoryId = filter.substring("category:".length());
            return types.stream().filter(type -> type.requestedCategoryIds().contains(categoryId)).toList();
        }
        return types;
    }

    private Map<String, List<Rule>> rulesByTypeId() {
        List<Rule> rules = definitionsStore.current().rules();
        Map<String, List<Rule>> rulesByTypeId = new HashMap<>();
        for (Rule rule : rules) {
            for (String typeId : rule.typeIds()) {
                rulesByTypeId.computeIfAbsent(typeId, id -> new ArrayList<>()).add(rule);
            }
        }
        return rulesByTypeId;
    }

    private Map<String, String> staticErrorsByTypeId(List<Type> types) {
        var definitions = definitionsStore.current();
        Map<String, String> errorsByTypeId = new HashMap<>();
        for (Type type : types) {
            List<ValidationError> errors = StaticValidator.validate(type, definitions);
            if (!errors.isEmpty()) {
                errorsByTypeId.put(type.id(),
                        errors.stream().map(error -> Messages.resolve(messageSource, error))
                                .collect(Collectors.joining(" ")));
            }
        }
        invalidatingMessagesByTypeId().forEach((typeId, message) ->
                errorsByTypeId.merge(typeId, message, (existing, added) -> existing + " " + added));
        return errorsByTypeId;
    }

    /**
     * Constats du {@link RuleLinter} qui rendent un type actif structurellement inutilisable
     * (catégorie demandée désactivée, type désactivé mais toujours cité par une règle active) :
     * signal lecture seule, distinct de {@link StaticValidator} (qui bloque aussi l'enregistrement).
     */
    private Map<String, String> invalidatingMessagesByTypeId() {
        Map<String, String> messagesByTypeId = new HashMap<>();
        for (RuleDiagnostic diagnostic : RuleLinter.lint(definitionsStore.current())) {
            if (!diagnostic.invalidatesDefinition()) {
                continue;
            }
            for (String typeId : diagnostic.typeIds()) {
                messagesByTypeId.merge(typeId, Messages.resolve(messageSource, diagnostic),
                        (existing, added) -> existing + " " + added);
            }
        }
        return messagesByTypeId;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable String id, RedirectAttributes redirectAttributes) throws IOException {
        List<Rule> citingRules = definitionsStore.current().rules().stream()
                .filter(rule -> rule.typeIds().contains(id))
                .toList();
        if (!citingRules.isEmpty()) {
            redirectAttributes.addFlashAttribute("citingRules", citingRules);
            return "redirect:/types";
        }
        definitionsStore.deleteType(id);
        return "redirect:/types";
    }

    @PostMapping("/{id}/reset-stats")
    public String resetStats(@PathVariable String id) {
        usageStore.reset(id);
        return "redirect:/types";
    }

    @PostMapping("/reset-stats")
    public String resetAllStats() {
        definitionsStore.current().types().forEach(type -> usageStore.reset(type.id()));
        return "redirect:/types";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        TypeForm form = new TypeForm();
        model.addAttribute("form", form);
        populateFormModel(model, "/types", form);
        return "types/form";
    }

    @PostMapping
    public String create(@ModelAttribute("form") TypeForm form, BindingResult bindingResult, Model model,
                          RedirectAttributes redirectAttributes) {
        return saveAndRedirect(form, bindingResult, model, "/types", redirectAttributes);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        Type type = findOrThrow(id);
        TypeForm form = TypeForm.from(type);
        model.addAttribute("form", form);
        List<String> messages = new ArrayList<>(StaticValidator.validate(type, definitionsStore.current()).stream()
                .map(error -> Messages.resolve(messageSource, error))
                .toList());
        String invalidatingMessage = invalidatingMessagesByTypeId().get(id);
        if (invalidatingMessage != null) {
            messages.add(invalidatingMessage);
        }
        model.addAttribute("staticValidationErrors", messages);
        populateFormModel(model, "/types/" + id, form);
        return "types/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") TypeForm form,
                          BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/types/" + id, redirectAttributes);
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Type type = findOrThrow(id);
        definitionsStore.saveType(type.id(), type.name(), type.description(), type.keywords().keywords(),
                type.keywords().mode(), type.requestedCategoryIds(), type.fileNameTemplate(),
                type.preferredDateLabels(), !type.active());
        return "redirect:/types";
    }

    @GetMapping("/deduce-categories")
    public String deduceCategories(@RequestParam(required = false) String fileNameTemplate, Model model) {
        model.addAttribute("deducedCategories",
                RequestedCategories.deduceFromFileNameTemplate(fileNameTemplate, definitionsStore.current().categories()));
        List<String> unknownTokens = unknownTokensIn(fileNameTemplate);
        model.addAttribute("tokenError", unknownTokens.isEmpty() ? null
                : Messages.resolve(messageSource, "validation.unknownTokens", List.of(String.join(", ", unknownTokens))));
        return "types/form :: deducedCategoriesContent";
    }

    private String saveAndRedirect(TypeForm form, BindingResult bindingResult, Model model, String formAction,
                                    RedirectAttributes redirectAttributes) {
        form.setFileNameTemplate(ArchiveNaming.stripSlashes(form.getFileNameTemplate()));
        List<String> keywords = splitKeywords(form.getKeywordsText());
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (keywords.isEmpty()) {
            bindingResult.rejectValue("keywordsText", "required", "Au moins un mot-clé est requis.");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model, formAction, form);
            return "types/form";
        }
        Type saved;
        try {
            List<String> requestedCategoryIds = RequestedCategories
                    .deduceFromFileNameTemplate(form.getFileNameTemplate(), definitionsStore.current().categories())
                    .stream().map(Category::id).toList();
            saved = definitionsStore.saveType(form.getId(), form.getName(), form.getDescription(), keywords,
                    form.getMode(), requestedCategoryIds, form.getFileNameTemplate(),
                    splitPreferredDateLabels(form.getPreferredDateLabelsText()), form.isActive());
        } catch (DuplicateTypeIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction, form);
            return "types/form";
        } catch (InvalidDefinitionException e) {
            rejectStaticErrors(bindingResult, e.errors(), messageSource);
            populateFormModel(model, formAction, form);
            return "types/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return RenameRedirect.resolve(form.getId(), saved.id(), saved.name(), "/types", definitionsStore,
                messageSource, redirectAttributes);
    }

    private static void rejectStaticErrors(BindingResult bindingResult, List<ValidationError> errors,
                                            MessageSource messageSource) {
        for (ValidationError error : errors) {
            String field = "requestedCategoryIds".equals(error.field()) ? "fileNameTemplate" : error.field();
            bindingResult.rejectValue(field, "static", Messages.resolve(messageSource, error));
        }
    }

    private Type findOrThrow(String id) {
        return definitionsStore.current().types().stream()
                .filter(type -> type.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new TypeNotFoundException(id));
    }

    private void populateFormModel(Model model, String formAction, TypeForm form) {
        model.addAttribute("formAction", formAction);
        model.addAttribute("matchModes", MatchMode.values());
        model.addAttribute("deducedCategories", RequestedCategories
                .deduceFromFileNameTemplate(form.getFileNameTemplate(), definitionsStore.current().categories()));
        model.addAttribute("availableTokens", RequestedCategories.availableTokenNames(definitionsStore.current().categories()));
        model.addAttribute("defaultFileNameTemplate", ArchiveNaming.DEFAULT_NAME_TEMPLATE);
    }

    private List<String> unknownTokensIn(String fileNameTemplate) {
        return StaticValidator.unknownTokenNames(fileNameTemplate, definitionsStore.current().categories(), false);
    }

    private static List<String> splitKeywords(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(part -> !part.isEmpty()).toList();
    }

    private static List<String> splitPreferredDateLabels(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(part -> !part.isEmpty()).toList();
    }

    @ExceptionHandler(TypeNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }
}
