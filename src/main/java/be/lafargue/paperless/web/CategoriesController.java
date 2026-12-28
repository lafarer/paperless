package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.linting.RuleDiagnostic;
import be.lafargue.paperless.core.linting.RuleLinter;
import be.lafargue.paperless.definitions.CategoryNotFoundException;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateCategoryIdException;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/categories")
public class CategoriesController {

    private final DefinitionsStore definitionsStore;
    private final UsageStore usageStore;
    private final MessageSource messageSource;

    public CategoriesController(DefinitionsStore definitionsStore, UsageStore usageStore, MessageSource messageSource) {
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "default") String sort, Model model) {
        List<Category> categories = definitionsStore.current().categories();
        if ("lastUsed".equals(sort)) {
            categories = usageStore.sortByLastUsed(categories, Category::id);
        }
        model.addAttribute("categories", categories);
        model.addAttribute("tagNamesByCategory", tagNamesByCategory());
        model.addAttribute("usageStats", usageStore.all());
        model.addAttribute("sort", sort);
        model.addAttribute("invalidMessagesByCategoryId", invalidityMessagesByCategoryId());
        return "categories/list";
    }

    /**
     * Constats du {@link RuleLinter} qui rendent une catégorie active structurellement
     * inutilisable (désactivée mais toujours demandée, demandée mais sans tag actif) : signal
     * lecture seule, purement informatif (rien n'empêche l'enregistrement).
     */
    private Map<String, String> invalidityMessagesByCategoryId() {
        Map<String, String> messagesByCategoryId = new HashMap<>();
        for (RuleDiagnostic diagnostic : RuleLinter.lint(definitionsStore.current())) {
            if (!diagnostic.invalidatesDefinition()) {
                continue;
            }
            for (String categoryId : diagnostic.categoryIds()) {
                messagesByCategoryId.merge(categoryId, Messages.resolve(messageSource, diagnostic),
                        (existing, added) -> existing + " " + added);
            }
        }
        return messagesByCategoryId;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable String id, RedirectAttributes redirectAttributes) throws IOException {
        List<Rule> citingRules = definitionsStore.current().rules().stream()
                .filter(rule -> RequestedCategories.effectiveFor(rule, definitionsStore.current().types())
                        .contains(id))
                .toList();
        if (!citingRules.isEmpty()) {
            redirectAttributes.addFlashAttribute("citingRules", citingRules);
            return "redirect:/categories";
        }
        definitionsStore.deleteCategory(id);
        return "redirect:/categories";
    }

    @PostMapping("/{id}/reset-stats")
    public String resetStats(@PathVariable String id) {
        usageStore.reset(id);
        tagsOf(id).forEach(tag -> usageStore.reset(tag.id()));
        return "redirect:/categories";
    }

    @PostMapping("/reset-stats")
    public String resetAllStats() {
        definitionsStore.current().categories().forEach(category -> {
            usageStore.reset(category.id());
            tagsOf(category.id()).forEach(tag -> usageStore.reset(tag.id()));
        });
        return "redirect:/categories";
    }

    private List<Tag> tagsOf(String categoryId) {
        return definitionsStore.current().tags().stream()
                .filter(tag -> tag.categoryId().equals(categoryId))
                .toList();
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new CategoryForm());
        populateFormModel(model, "/categories");
        return "categories/form";
    }

    @PostMapping
    public String create(@ModelAttribute("form") CategoryForm form, BindingResult bindingResult, Model model,
                          RedirectAttributes redirectAttributes) {
        return saveAndRedirect(form, bindingResult, model, "/categories", redirectAttributes);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        model.addAttribute("form", CategoryForm.from(findOrThrow(id)));
        String invalidityMessage = invalidityMessagesByCategoryId().get(id);
        model.addAttribute("invalidityMessages",
                invalidityMessage == null ? List.<String>of() : List.of(invalidityMessage));
        populateFormModel(model, "/categories/" + id);
        return "categories/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") CategoryForm form,
                          BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/categories/" + id, redirectAttributes);
    }

    private String saveAndRedirect(CategoryForm form, BindingResult bindingResult, Model model, String formAction,
                                    RedirectAttributes redirectAttributes) {
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model, formAction);
            return "categories/form";
        }
        Category saved;
        try {
            saved = definitionsStore.saveCategory(form.getId(), form.getName(), form.getDescription(),
                    form.getColor(), form.isActive());
        } catch (DuplicateCategoryIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction);
            return "categories/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return RenameRedirect.resolve(form.getId(), saved.id(), saved.name(), "/categories", definitionsStore,
                messageSource, redirectAttributes);
    }

    @GetMapping("/slug-preview")
    public String slugPreview(@RequestParam(required = false) String name, Model model) {
        CategoryForm form = new CategoryForm();
        form.setName(name);
        model.addAttribute("form", form);
        return "categories/form :: nameTokenContent";
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Category category = findOrThrow(id);
        definitionsStore.saveCategory(category.id(), category.name(), category.description(), category.color(),
                !category.active());
        return "redirect:/categories";
    }

    private Category findOrThrow(String id) {
        return definitionsStore.current().categories().stream()
                .filter(category -> category.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new CategoryNotFoundException(id));
    }

    private Map<String, String> tagNamesByCategory() {
        return definitionsStore.current().categories().stream()
                .collect(Collectors.toMap(Category::id, category -> definitionsStore.current().tags().stream()
                        .filter(tag -> tag.categoryId().equals(category.id()))
                        .map(Tag::name)
                        .collect(Collectors.joining(", "))));
    }

    private static void populateFormModel(Model model, String formAction) {
        model.addAttribute("formAction", formAction);
    }

    @ExceptionHandler(CategoryNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }
}
