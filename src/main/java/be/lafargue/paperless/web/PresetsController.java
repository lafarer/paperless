package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.naming.Slugifier;
import be.lafargue.paperless.definitions.BuiltInPresetException;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.definitions.DuplicatePresetNameException;
import be.lafargue.paperless.definitions.InvalidDefinitionException;
import be.lafargue.paperless.definitions.InvalidPresetArchiveException;
import be.lafargue.paperless.definitions.PresetContent;
import be.lafargue.paperless.definitions.PresetNotFoundException;
import be.lafargue.paperless.definitions.PresetStore;
import be.lafargue.paperless.definitions.PresetSummary;
import be.lafargue.paperless.storage.UsageStore;
import org.springframework.context.MessageSource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/presets")
public class PresetsController {

    private final PresetStore presetStore;
    private final DefinitionsStore definitionsStore;
    private final UsageStore usageStore;
    private final MessageSource messageSource;

    public PresetsController(PresetStore presetStore, DefinitionsStore definitionsStore, UsageStore usageStore,
                              MessageSource messageSource) {
        this.presetStore = presetStore;
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("presets", presetStore.list());
        return "presets/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new PresetForm());
        model.addAttribute("editing", false);
        return "presets/form";
    }

    @PostMapping
    public String save(@ModelAttribute("form") PresetForm form, BindingResult bindingResult, Model model)
            throws IOException {
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (!bindingResult.hasErrors()) {
            try {
                Definitions current = definitionsStore.current();
                PresetContent content = form.isIncludeTags() ? PresetContent.from(current) : PresetContent.withoutTags(current);
                presetStore.save(form.getName(), form.getDescription(), content);
                return "redirect:/presets";
            } catch (DuplicatePresetNameException e) {
                bindingResult.rejectValue("name", "duplicate", e.getMessage());
            }
        }
        model.addAttribute("form", form);
        model.addAttribute("editing", false);
        return "presets/form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable String id, Model model) {
        PresetSummary preset = presetStore.list().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new PresetNotFoundException(id));
        if (preset.builtIn()) {
            throw new BuiltInPresetException(id);
        }
        PresetForm form = new PresetForm();
        form.setName(preset.name());
        form.setDescription(preset.description());
        model.addAttribute("form", form);
        model.addAttribute("editing", true);
        model.addAttribute("formAction", "/presets/" + id);
        return "presets/form";
    }

    @PostMapping("/{id}")
    public String rename(@PathVariable String id, @ModelAttribute("form") PresetForm form,
                          BindingResult bindingResult, Model model) throws IOException {
        if (form.getName() == null || form.getName().isBlank()) {
            bindingResult.rejectValue("name", "required", "Le nom est obligatoire.");
        }
        if (!bindingResult.hasErrors()) {
            try {
                presetStore.rename(id, form.getName(), form.getDescription());
                return "redirect:/presets";
            } catch (DuplicatePresetNameException e) {
                bindingResult.rejectValue("name", "duplicate", e.getMessage());
            }
        }
        model.addAttribute("form", form);
        model.addAttribute("editing", true);
        model.addAttribute("formAction", "/presets/" + id);
        return "presets/form";
    }

    @PostMapping("/{id}/overwrite")
    public String overwrite(@PathVariable String id, @RequestParam(defaultValue = "false") boolean includeTags)
            throws IOException {
        Definitions current = definitionsStore.current();
        PresetContent content = includeTags ? PresetContent.from(current) : PresetContent.withoutTags(current);
        presetStore.overwrite(id, content);
        return "redirect:/presets";
    }

    @PostMapping("/{id}/apply")
    public String apply(@PathVariable String id) throws IOException {
        PresetContent content = presetStore.read(id);
        Definitions current = definitionsStore.current();
        if (!current.types().isEmpty() || !current.categories().isEmpty() || !current.tags().isEmpty()
                || !current.rules().isEmpty()) {
            String timestamp = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").format(LocalDateTime.now());
            String backupName = Messages.resolve(messageSource, "preset.autoBackupName", List.of(timestamp));
            presetStore.save(backupName, null, PresetContent.from(current));
            current.types().forEach(type -> usageStore.reset(type.id()));
            current.categories().forEach(category -> usageStore.reset(category.id()));
            current.tags().forEach(tag -> usageStore.reset(tag.id()));
            current.rules().forEach(rule -> usageStore.reset(rule.id()));
        }
        definitionsStore.replaceAll(content.types(), content.categories(), content.tags(), content.rules());
        return "redirect:/presets";
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable String id) throws IOException {
        byte[] zip = presetStore.exportZip(id);
        String name = presetStore.list().stream().filter(preset -> preset.id().equals(id))
                .findFirst().map(PresetSummary::name).orElse(id);
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(Slugifier.slugify(name) + ".zip").build().toString())
                .body(zip);
    }

    @PostMapping("/import")
    public String importPreset(@RequestParam("file") MultipartFile file, RedirectAttributes redirectAttributes)
            throws IOException {
        presetStore.importZip(file.getInputStream());
        return "redirect:/presets";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable String id) throws IOException {
        presetStore.delete(id);
        return "redirect:/presets";
    }

    @ExceptionHandler(PresetNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }

    @ExceptionHandler(BuiltInPresetException.class)
    public String handleBuiltIn(BuiltInPresetException e, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("presetError", e.getMessage());
        return "redirect:/presets";
    }

    @ExceptionHandler(InvalidPresetArchiveException.class)
    public String handleInvalidArchive(InvalidPresetArchiveException e, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("presetError", e.getMessage());
        return "redirect:/presets";
    }

    @ExceptionHandler(DuplicatePresetNameException.class)
    public String handleDuplicateName(DuplicatePresetNameException e, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("presetError", e.getMessage());
        return "redirect:/presets";
    }

    @ExceptionHandler(InvalidDefinitionException.class)
    public String handleInvalidDefinition(InvalidDefinitionException e, RedirectAttributes redirectAttributes) {
        String message = e.errors().stream().map(error -> Messages.resolve(messageSource, error))
                .collect(Collectors.joining(" "));
        redirectAttributes.addFlashAttribute("presetError", message);
        return "redirect:/presets";
    }

    @ExceptionHandler(UncheckedIOException.class)
    public String handleUncheckedIO(UncheckedIOException e, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("presetError", e.getMessage());
        return "redirect:/presets";
    }
}
