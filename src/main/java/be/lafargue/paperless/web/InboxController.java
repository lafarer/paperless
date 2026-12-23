package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.dates.DateCandidate;
import be.lafargue.paperless.core.dates.DateDetector;
import be.lafargue.paperless.core.dates.DateProposition;
import be.lafargue.paperless.core.dates.DateResolution;
import be.lafargue.paperless.core.dates.DateTokens;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.naming.CategoryTokens;
import be.lafargue.paperless.core.detection.CategoryTagProposition;
import be.lafargue.paperless.core.detection.RuleCandidate;
import be.lafargue.paperless.core.detection.RuleDetector;
import be.lafargue.paperless.core.detection.RuleProposition;
import be.lafargue.paperless.core.detection.RuleResolution;
import be.lafargue.paperless.core.detection.TagCandidate;
import be.lafargue.paperless.core.detection.TagChoice;
import be.lafargue.paperless.core.detection.TagDetector;
import be.lafargue.paperless.core.detection.TagResolution;
import be.lafargue.paperless.core.detection.TypeDetector;
import be.lafargue.paperless.core.detection.TypeProposition;
import be.lafargue.paperless.core.detection.TypeResolution;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.extraction.ExtractionQueue;
import be.lafargue.paperless.extraction.ExtractionTask;
import be.lafargue.paperless.extraction.TesseractAvailabilityChecker;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.inbox.PathEscapesInboxException;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/inbox")
public class InboxController {

    private final InboxScanner scanner;
    private final InboxFiles inboxFiles;
    private final PaperlessProperties properties;
    private final AnalysisStore analysisStore;
    private final ExtractionQueue extractionQueue;
    private final ExtractionTask extractionTask;
    private final TesseractAvailabilityChecker tesseractAvailabilityChecker;
    private final ValidationService validationService;
    private final DefinitionsStore definitionsStore;

    public InboxController(InboxScanner scanner, InboxFiles inboxFiles, PaperlessProperties properties,
                            AnalysisStore analysisStore, ExtractionQueue extractionQueue,
                            ExtractionTask extractionTask, TesseractAvailabilityChecker tesseractAvailabilityChecker,
                            ValidationService validationService, DefinitionsStore definitionsStore) {
        this.scanner = scanner;
        this.inboxFiles = inboxFiles;
        this.properties = properties;
        this.analysisStore = analysisStore;
        this.extractionQueue = extractionQueue;
        this.extractionTask = extractionTask;
        this.tesseractAvailabilityChecker = tesseractAvailabilityChecker;
        this.validationService = validationService;
        this.definitionsStore = definitionsStore;
    }

    @GetMapping
    public String index(Model model) {
        populateList(model);
        return "inbox/index";
    }

    @GetMapping("/documents")
    public String documents(Model model) {
        populateList(model);
        return "inbox/documents :: list";
    }

    @GetMapping("/{documentId}")
    public String document(@PathVariable String documentId, Model model) {
        InboxDocument found = findOrThrow(documentId);
        model.addAttribute("document", InboxDocumentView.of(found, analysisStore, extractionQueue));
        if (found.format() instanceof SupportedFormat) {
            Path preview = validationService.previewRelativePath(found);
            model.addAttribute("proposedArchivePath", toDisplayPath(preview));
            populateTypeSection(model, found);
        }
        return "inbox/document";
    }

    @PostMapping("/{documentId}/type")
    public String chooseType(@PathVariable String documentId, @RequestParam String typeId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withChosenTypeId(typeId));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/type/reset")
    public String resetTypeChoice(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withChosenTypeId(null));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/tags/{categoryId}")
    public String chooseTag(@PathVariable String documentId, @PathVariable String categoryId,
                             @RequestParam(required = false) String tagId,
                             @RequestParam(required = false) String value) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        TagChoice choice = (tagId != null && !tagId.isBlank()) ? TagChoice.ofTag(tagId) : TagChoice.ofFreeText(value);
        analysisStore.save(analysis.withTagChoice(categoryId, choice));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/tags/{categoryId}/reset")
    public String resetTagChoice(@PathVariable String documentId, @PathVariable String categoryId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withTagChoiceReset(categoryId));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/date")
    public String chooseDate(@PathVariable String documentId, @RequestParam LocalDate date,
                              @RequestParam(required = false) String label) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        // `label` absent (formulaire de saisie libre) -> null (saisie manuelle) ; `label` présent,
        // même vide (candidat sans libellé détecté) -> conservé tel quel, pour que le candidat
        // choisi reste reconnaissable après ce choix (analyse §5.4).
        analysisStore.save(analysis.withChosenDate(date, label));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/date/reset")
    public String resetDateChoice(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withDateChoiceReset());
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/rule")
    public String chooseRule(@PathVariable String documentId, @RequestParam String ruleId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        List<Type> allTypes = definitionsStore.current().types();
        List<Type> activeTypes = allTypes.stream().filter(Type::active).toList();
        List<String> words = analysis.extractedText().words().stream().map(Word::normalized).toList();
        String effectiveTypeId = TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());
        List<Rule> activeRules = definitionsStore.current().rules().stream().filter(Rule::active).toList();
        Set<String> categoryIdsWithResolvedValue = resolvedCategoryIds(words, analysis);
        RuleProposition proposition = RuleDetector.detect(effectiveTypeId, activeRules, allTypes,
                categoryIdsWithResolvedValue);
        boolean isFreeChoice = proposition.candidates().stream()
                .noneMatch(candidate -> candidate.rule().id().equals(ruleId));
        analysisStore.save(analysis.withChosenRuleId(ruleId, isFreeChoice));
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/rule/none")
    public String chooseNoRule(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withNoRuleChosen());
        return "redirect:/inbox/" + documentId;
    }

    @PostMapping("/{documentId}/rule/reset")
    public String resetRuleChoice(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withRuleChoiceReset());
        return "redirect:/inbox/" + documentId;
    }

    @GetMapping("/{documentId}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable String documentId) throws IOException {
        Path relativePath = DocumentId.decode(documentId);
        InboxDocument found = scanner.find(relativePath).orElseThrow(DocumentNotFoundException::new);
        if (!(found.format() instanceof SupportedFormat supported)) {
            throw new DocumentNotFoundException();
        }

        InputStreamResource body = new InputStreamResource(inboxFiles.openStream(relativePath));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(supported.format().contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(found.fileName()).build().toString())
                .body(body);
    }

    @DeleteMapping("/{documentId}")
    public String delete(@PathVariable String documentId,
                          @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                          HttpServletResponse response,
                          Model model) throws IOException {
        Path relativePath = DocumentId.decode(documentId);
        findOrThrow(documentId);

        inboxFiles.delete(relativePath);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            response.setHeader("HX-Redirect", "/inbox");
        }
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/validate")
    public String validate(@PathVariable String documentId,
                            @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                            HttpServletResponse response,
                            Model model) throws IOException {
        InboxDocument document = findOrThrow(documentId);
        if (!(document.format() instanceof SupportedFormat)) {
            throw new DocumentNotFoundException();
        }

        validationService.validate(document);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            response.setHeader("HX-Redirect", "/inbox");
        }
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/tesseract-recheck")
    public String recheckTesseract(Model model) {
        tesseractAvailabilityChecker.recheckNow();
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/reanalyze")
    public String reanalyze(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);

        analysisStore.delete(document.contentHash());
        extractionQueue.submit(document.contentHash(), () -> extractionTask.run(document));

        return "redirect:/inbox/" + documentId;
    }

    private static String toDisplayPath(Path relativePath) {
        return relativePath.toString().replace(java.io.File.separatorChar, '/');
    }

    private void populateTypeSection(Model model, InboxDocument document) {
        analysisStore.find(document.contentHash())
                .filter(analysis -> analysis.status() == AnalysisStatus.EXTRACTED)
                .ifPresent(analysis -> populateTypeAndRuleSections(model, document, analysis));
    }

    private void populateTypeAndRuleSections(Model model, InboxDocument document, StoredAnalysis analysis) {
        List<String> words = analysis.extractedText().words().stream().map(Word::normalized).toList();
        List<Type> activeTypes = definitionsStore.current().types().stream().filter(Type::active).toList();
        TypeProposition typeProposition = TypeDetector.detect(words, activeTypes);
        String effectiveTypeId = TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());
        model.addAttribute("typeCandidates", typeProposition.candidates());
        model.addAttribute("allActiveTypes", activeTypes);
        model.addAttribute("chosenTypeId", effectiveTypeId);
        model.addAttribute("typeChosenManually", analysis.chosenTypeId() != null);

        List<Type> allTypes = definitionsStore.current().types();
        Optional<Type> effectiveType = effectiveTypeId == null ? Optional.empty()
                : allTypes.stream().filter(type -> type.id().equals(effectiveTypeId)).findFirst();

        List<Category> activeCategories = definitionsStore.current().categories().stream()
                .filter(Category::active).toList();
        List<Tag> activeTags = definitionsStore.current().tags().stream().filter(Tag::active).toList();
        List<CategoryTagProposition> tagPropositions = TagDetector.detectByCategory(words, activeCategories,
                activeTags);
        Map<String, TagChoice> effectiveTagChoices = new HashMap<>();
        List<TagCategoryView> tagCategoryViews = new ArrayList<>();
        for (CategoryTagProposition proposition : tagPropositions) {
            String categoryId = proposition.category().id();
            TagChoice chosen = analysis.tagChoice(categoryId);
            TagChoice effective = TagResolution.effectiveChoice(proposition, chosen);
            effectiveTagChoices.put(categoryId, effective);
            List<Tag> activeTagsOfCategory = activeTags.stream()
                    .filter(tag -> tag.categoryId().equals(categoryId))
                    .toList();
            tagCategoryViews.add(new TagCategoryView(proposition.category(), proposition.candidates(),
                    activeTagsOfCategory, effective.tagId(), effective.freeText(), chosen.isPresent()));
        }
        model.addAttribute("tagCategories", tagCategoryViews);

        Set<String> categoryIdsWithResolvedValue = effectiveTagChoices.entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());

        List<Rule> allRules = definitionsStore.current().rules();
        List<Rule> activeRules = allRules.stream().filter(Rule::active).toList();
        RuleProposition ruleProposition = RuleDetector.detect(effectiveTypeId, activeRules, allTypes,
                categoryIdsWithResolvedValue);
        String effectiveRuleId = RuleResolution.effectiveRuleId(ruleProposition, analysis.chosenRuleId(),
                analysis.chosenRuleIsFreeChoice(), analysis.noRuleChosen(), allRules);
        Optional<Rule> effectiveRule = effectiveRuleId == null ? Optional.empty()
                : allRules.stream().filter(rule -> rule.id().equals(effectiveRuleId)).findFirst();

        DateProposition dateProposition = DateDetector.detect(analysis.extractedText(),
                effectiveRule.map(Rule::preferredDateLabel).orElse(null), LocalDate.now());
        DateCandidate effectiveDate = DateResolution.effectiveDate(dateProposition, analysis.chosenDate(),
                analysis.chosenDateLabel());
        model.addAttribute("dateCandidates", dateProposition.candidates());
        model.addAttribute("effectiveDate", effectiveDate);
        model.addAttribute("dateChosenManually", analysis.chosenDate() != null);

        String fileName = document.fileName();
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot + 1) : "";
        Map<String, String> tokens = new HashMap<>();
        if (effectiveTypeId != null) {
            tokens.put("type", effectiveTypeId);
        }
        tokens.putAll(DateTokens.tokensFor(effectiveDate != null ? effectiveDate.date() : null));
        tokens.putAll(CategoryTokens.tokensFor(activeCategories, activeTags, effectiveTagChoices));
        String typeFileNameTemplate = effectiveType.map(Type::fileNameTemplate).orElse(null);
        List<RuleCandidateView> candidateViews = ruleProposition.candidates().stream()
                .map(RuleCandidate::rule)
                .map(rule -> new RuleCandidateView(rule.id(), rule.name(),
                        resolvePreview(rule, typeFileNameTemplate, tokens, stem, extension)))
                .toList();

        model.addAttribute("ruleCandidates", candidateViews);
        model.addAttribute("allRules", allRules);
        model.addAttribute("chosenRuleId", effectiveRuleId);
        model.addAttribute("noRuleChosen", analysis.noRuleChosen());
        model.addAttribute("ruleChosenManually", analysis.chosenRuleId() != null || analysis.noRuleChosen());
    }

    private Set<String> resolvedCategoryIds(List<String> words, StoredAnalysis analysis) {
        List<Category> activeCategories = definitionsStore.current().categories().stream()
                .filter(Category::active).toList();
        List<Tag> activeTags = definitionsStore.current().tags().stream().filter(Tag::active).toList();
        return TagDetector.detectByCategory(words, activeCategories, activeTags).stream()
                .filter(proposition -> TagResolution
                        .effectiveChoice(proposition, analysis.tagChoice(proposition.category().id())).isPresent())
                .map(proposition -> proposition.category().id())
                .collect(Collectors.toSet());
    }

    public record TagCategoryView(Category category, List<TagCandidate> candidates, List<Tag> activeTagsOfCategory,
                                   String effectiveTagId, String effectiveFreeText, boolean chosenManually) {
    }

    private static String resolvePreview(Rule rule, String typeFileNameTemplate, Map<String, String> tokens,
                                          String stem, String extension) {
        String path = ArchiveNaming.resolvePath(rule.path(), tokens);
        String template = ArchiveNaming.resolveFileNameTemplate(rule.fileNameTemplate(), typeFileNameTemplate);
        String name = ArchiveNaming.resolveBaseName(template, tokens, stem);
        String fileName = extension.isEmpty() ? name : name + "." + extension;
        return (path.isBlank() ? "divers/a-classer" : path) + "/" + fileName;
    }

    public record RuleCandidateView(String id, String name, String preview) {
    }

    private InboxDocument findOrThrow(String documentId) {
        Path relativePath = DocumentId.decode(documentId);
        return scanner.find(relativePath).orElseThrow(DocumentNotFoundException::new);
    }

    private void populateList(Model model) {
        List<InboxDocumentView> documents = scanner.currentDocuments().stream()
                .map(document -> InboxDocumentView.of(document, analysisStore, extractionQueue))
                .toList();
        model.addAttribute("documents", documents);
        model.addAttribute("scanDelaySeconds", properties.getInboxScanDelay().toSeconds());
        model.addAttribute("tesseractStatus", tesseractAvailabilityChecker.currentStatus());
        model.addAttribute("definitionsReloadErrors", definitionsStore.lastReloadErrors());
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }

    @ExceptionHandler({IllegalArgumentException.class, PathEscapesInboxException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void handleBadRequest() {
    }
}
