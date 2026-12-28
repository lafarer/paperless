package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.linting.RuleDiagnostic;
import be.lafargue.paperless.core.linting.RuleLinter;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTagIdException;
import be.lafargue.paperless.definitions.TagNotFoundException;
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
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/tags")
public class TagsController {

    private final DefinitionsStore definitionsStore;
    private final UsageStore usageStore;
    private final MessageSource messageSource;

    public TagsController(DefinitionsStore definitionsStore, UsageStore usageStore, MessageSource messageSource) {
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "default") String sort,
                        @RequestParam(defaultValue = "all") String filter, Model model) {
        List<Tag> tags = definitionsStore.current().tags();
        if ("lastUsed".equals(sort)) {
            tags = usageStore.sortByLastUsed(tags, Tag::id);
        }
        if (filter != null && filter.startsWith("category:")) {
            String categoryId = filter.substring("category:".length());
            tags = tags.stream().filter(tag -> tag.categoryId().equals(categoryId)).toList();
        }
        model.addAttribute("tags", tags);
        model.addAttribute("categories", definitionsStore.current().categories());
        model.addAttribute("usageStats", usageStore.all());
        model.addAttribute("sort", sort);
        model.addAttribute("filter", filter);
        model.addAttribute("filterCategoryOptions", definitionsStore.current().categories());
        model.addAttribute("invalidMessagesByTagId", invalidityMessagesByTagId());
        return "tags/list";
    }

    /**
     * Constats du {@link RuleLinter} qui rendent un tag actif structurellement inutilisable
     * (catégorie désactivée ou supprimée) : signal lecture seule, purement informatif (rien
     * n'empêche l'enregistrement).
     */
    private Map<String, String> invalidityMessagesByTagId() {
        Map<String, String> messagesByTagId = new HashMap<>();
        for (RuleDiagnostic diagnostic : RuleLinter.lint(definitionsStore.current())) {
            if (!diagnostic.invalidatesDefinition()) {
                continue;
            }
            for (String tagId : diagnostic.tagIds()) {
                messagesByTagId.merge(tagId, Messages.resolve(messageSource, diagnostic),
                        (existing, added) -> existing + " " + added);
            }
        }
        return messagesByTagId;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable String id) throws IOException {
        definitionsStore.deleteTag(id);
        return "redirect:/tags";
    }

    @PostMapping("/{id}/reset-stats")
    public String resetStats(@PathVariable String id) {
        usageStore.reset(id);
        return "redirect:/tags";
    }

    @PostMapping("/reset-stats")
    public String resetAllStats() {
        definitionsStore.current().tags().forEach(tag -> usageStore.reset(tag.id()));
        return "redirect:/tags";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) String categoryId,
                           @RequestParam(required = false) String value,
                           Model model) {
        TagForm form = new TagForm();
        if (categoryId != null && !categoryId.isBlank()) {
            form.setCategoryId(categoryId);
        }
        if (value != null && !value.isBlank()) {
            form.setSearchValuesText(value);
        }
        model.addAttribute("form", form);
        populateFormModel(model, "/tags");
        return "tags/form";
    }

    @PostMapping
    public String create(@ModelAttribute("form") TagForm form, BindingResult bindingResult, Model model,
                          RedirectAttributes redirectAttributes) {
        return saveAndRedirect(form, bindingResult, model, "/tags", redirectAttributes);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        model.addAttribute("form", TagForm.from(findOrThrow(id)));
        String invalidityMessage = invalidityMessagesByTagId().get(id);
        model.addAttribute("invalidityMessages",
                invalidityMessage == null ? List.<String>of() : List.of(invalidityMessage));
        populateFormModel(model, "/tags/" + id);
        return "tags/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") TagForm form,
                          BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/tags/" + id, redirectAttributes);
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Tag tag = findOrThrow(id);
        definitionsStore.saveTag(tag.id(), tag.name(), tag.description(), tag.categoryId(),
                tag.searchValues().keywords(), tag.searchValues().mode(), !tag.active());
        return "redirect:/tags";
    }

    private String saveAndRedirect(TagForm form, BindingResult bindingResult, Model model, String formAction,
                                    RedirectAttributes redirectAttributes) {
        List<String> searchValues = splitValues(form.getSearchValuesText());
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (form.getCategoryId() == null || form.getCategoryId().isBlank()) {
            bindingResult.rejectValue("categoryId", "required", "La catégorie est obligatoire.");
        }
        if (searchValues.isEmpty()) {
            bindingResult.rejectValue("searchValuesText", "required", "Au moins une valeur de recherche est requise.");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model, formAction);
            return "tags/form";
        }
        Tag saved;
        try {
            saved = definitionsStore.saveTag(form.getId(), form.getName(), form.getDescription(),
                    form.getCategoryId(), searchValues, form.getMode(), form.isActive());
        } catch (DuplicateTagIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction);
            return "tags/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return RenameRedirect.resolve(form.getId(), saved.id(), saved.name(), "/tags", definitionsStore,
                messageSource, redirectAttributes);
    }

    private Tag findOrThrow(String id) {
        return definitionsStore.current().tags().stream()
                .filter(tag -> tag.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new TagNotFoundException(id));
    }

    private void populateFormModel(Model model, String formAction) {
        model.addAttribute("formAction", formAction);
        model.addAttribute("allCategories", definitionsStore.current().categories());
        model.addAttribute("matchModes", MatchMode.values());
    }

    private static List<String> splitValues(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(part -> !part.isEmpty()).toList();
    }

    @ExceptionHandler(TagNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }
}
