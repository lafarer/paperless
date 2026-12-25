package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTagIdException;
import be.lafargue.paperless.definitions.TagNotFoundException;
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
import java.util.Arrays;
import java.util.List;

@Controller
@RequestMapping("/tags")
public class TagsController {

    private final DefinitionsStore definitionsStore;

    public TagsController(DefinitionsStore definitionsStore) {
        this.definitionsStore = definitionsStore;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("tags", definitionsStore.current().tags());
        model.addAttribute("categories", definitionsStore.current().categories());
        return "tags/list";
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
    public String create(@ModelAttribute("form") TagForm form, BindingResult bindingResult, Model model) {
        return saveAndRedirect(form, bindingResult, model, "/tags");
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        model.addAttribute("form", TagForm.from(findOrThrow(id)));
        populateFormModel(model, "/tags/" + id);
        return "tags/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") TagForm form,
                          BindingResult bindingResult, Model model) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/tags/" + id);
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Tag tag = findOrThrow(id);
        definitionsStore.saveTag(tag.id(), tag.name(), tag.description(), tag.categoryId(),
                tag.searchValues().keywords(), tag.searchValues().mode(), !tag.active());
        return "redirect:/tags";
    }

    private String saveAndRedirect(TagForm form, BindingResult bindingResult, Model model, String formAction) {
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
        try {
            definitionsStore.saveTag(form.getId(), form.getName(), form.getDescription(), form.getCategoryId(),
                    searchValues, form.getMode(), form.isActive());
        } catch (DuplicateTagIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction);
            return "tags/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return "redirect:/tags";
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
