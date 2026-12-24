package be.lafargue.paperless.web;

import be.lafargue.paperless.core.dates.DateTokens;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.naming.Slugifier;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicateTypeIdException;
import be.lafargue.paperless.definitions.TypeNotFoundException;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Controller
@RequestMapping("/types")
public class TypesController {

    private final DefinitionsStore definitionsStore;

    public TypesController(DefinitionsStore definitionsStore) {
        this.definitionsStore = definitionsStore;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("types", definitionsStore.current().types());
        model.addAttribute("categories", definitionsStore.current().categories());
        return "types/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        TypeForm form = new TypeForm();
        model.addAttribute("form", form);
        populateFormModel(model, "/types", form);
        return "types/form";
    }

    @PostMapping
    public String create(@ModelAttribute("form") TypeForm form, BindingResult bindingResult, Model model) {
        return saveAndRedirect(form, bindingResult, model, "/types");
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        TypeForm form = TypeForm.from(findOrThrow(id));
        model.addAttribute("form", form);
        populateFormModel(model, "/types/" + id, form);
        return "types/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") TypeForm form,
                          BindingResult bindingResult, Model model) {
        form.setId(id);
        return saveAndRedirect(form, bindingResult, model, "/types/" + id);
    }

    @PostMapping("/{id}/toggle-active")
    public String toggleActive(@PathVariable String id) throws IOException {
        Type type = findOrThrow(id);
        definitionsStore.saveType(type.id(), type.name(), type.description(), type.keywords().keywords(),
                type.keywords().mode(), type.requestedCategoryIds(), type.fileNameTemplate(), !type.active());
        return "redirect:/types";
    }

    @GetMapping("/deduce-categories")
    public String deduceCategories(@RequestParam(required = false) String fileNameTemplate, Model model) {
        model.addAttribute("deducedCategories",
                RequestedCategories.deduceFromFileNameTemplate(fileNameTemplate, definitionsStore.current().categories()));
        List<String> unknownTokens = unknownTokensIn(fileNameTemplate);
        model.addAttribute("tokenError", unknownTokens.isEmpty() ? null
                : "Jeton(s) inconnu(s) : " + String.join(", ", unknownTokens) + ".");
        return "types/form :: deducedCategoriesContent";
    }

    private String saveAndRedirect(TypeForm form, BindingResult bindingResult, Model model, String formAction) {
        List<String> keywords = splitKeywords(form.getKeywordsText());
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (keywords.isEmpty()) {
            bindingResult.rejectValue("keywordsText", "required", "Au moins un mot-clé est requis.");
        }
        List<String> unknownTokens = unknownTokensIn(form.getFileNameTemplate());
        if (!unknownTokens.isEmpty()) {
            bindingResult.rejectValue("fileNameTemplate", "unknownToken",
                    "Jeton(s) inconnu(s) : " + String.join(", ", unknownTokens) + ".");
        }
        if (bindingResult.hasErrors()) {
            populateFormModel(model, formAction, form);
            return "types/form";
        }
        try {
            List<String> requestedCategoryIds = RequestedCategories
                    .deduceFromFileNameTemplate(form.getFileNameTemplate(), definitionsStore.current().categories())
                    .stream().map(Category::id).toList();
            definitionsStore.saveType(form.getId(), form.getName(), form.getDescription(), keywords,
                    form.getMode(), requestedCategoryIds, form.getFileNameTemplate(), form.isActive());
        } catch (DuplicateTypeIdException e) {
            bindingResult.rejectValue("name", "duplicate", e.getMessage());
            populateFormModel(model, formAction, form);
            return "types/form";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return "redirect:/types";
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
        model.addAttribute("availableTokens", availableTokens());
    }

    /** Jetons utilisables dans le pattern de nom de fichier, pour aider l'utilisateur à le saisir. */
    private List<String> availableTokens() {
        List<String> tokens = new ArrayList<>(List.of("date", "annee", "annee-1", "annee+1", "mois", "jour", "type"));
        definitionsStore.current().categories().stream()
                .filter(Category::active)
                .map(category -> Slugifier.slugify(category.name()))
                .forEach(tokens::add);
        return tokens;
    }

    private List<String> unknownTokensIn(String fileNameTemplate) {
        Set<String> knownTokens = new HashSet<>(DateTokens.tokensFor(LocalDate.now()).keySet());
        knownTokens.add("type");
        definitionsStore.current().categories()
                .forEach(category -> knownTokens.add(Slugifier.slugify(category.name())));
        return ArchiveNaming.tokenNames(fileNameTemplate).stream()
                .filter(token -> !knownTokens.contains(token))
                .distinct()
                .toList();
    }

    private static List<String> splitKeywords(String text) {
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
