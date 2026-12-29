package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.dates.DateCandidate;
import be.lafargue.paperless.core.dates.DateDetector;
import be.lafargue.paperless.core.dates.DateHighlight;
import be.lafargue.paperless.core.dates.DateProposition;
import be.lafargue.paperless.core.dates.DateResolution;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.RequestedCategories;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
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
import be.lafargue.paperless.core.highlight.HighlightCalculator;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.core.text.NormalizedRect;
import be.lafargue.paperless.core.text.PageRect;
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
import be.lafargue.paperless.storage.UsageStore;
import be.lafargue.paperless.storage.ValidatedCountStore;
import io.github.wimdeblauwe.shadleaf.toast.Toast;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.MessageSource;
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
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final UsageStore usageStore;
    private final ValidatedCountStore validatedCountStore;
    private final MessageSource messageSource;

    public InboxController(InboxScanner scanner, InboxFiles inboxFiles, PaperlessProperties properties,
                            AnalysisStore analysisStore, ExtractionQueue extractionQueue,
                            ExtractionTask extractionTask, TesseractAvailabilityChecker tesseractAvailabilityChecker,
                            ValidationService validationService, DefinitionsStore definitionsStore,
                            UsageStore usageStore, ValidatedCountStore validatedCountStore,
                            MessageSource messageSource) {
        this.scanner = scanner;
        this.inboxFiles = inboxFiles;
        this.properties = properties;
        this.analysisStore = analysisStore;
        this.extractionQueue = extractionQueue;
        this.extractionTask = extractionTask;
        this.tesseractAvailabilityChecker = tesseractAvailabilityChecker;
        this.validationService = validationService;
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.validatedCountStore = validatedCountStore;
        this.messageSource = messageSource;
    }

    @PostMapping("/reset-all-stats")
    public String resetAllStats(@RequestParam(defaultValue = "false") boolean usage,
                                 @RequestParam(defaultValue = "false") boolean validated) {
        if (usage) {
            Definitions definitions = definitionsStore.current();
            definitions.types().forEach(type -> usageStore.reset(type.id()));
            definitions.categories().forEach(category -> usageStore.reset(category.id()));
            definitions.tags().forEach(tag -> usageStore.reset(tag.id()));
            definitions.rules().forEach(rule -> usageStore.reset(rule.id()));
        }
        if (validated) {
            validatedCountStore.reset();
        }
        return "redirect:/inbox";
    }

    @GetMapping
    public String index(@RequestParam(defaultValue = "all") String filter, Model model) {
        populateList(model, filter);
        return "inbox/index";
    }

    @GetMapping("/documents")
    public String documents(@RequestParam(defaultValue = "all") String filter, Model model) {
        populateList(model, filter);
        return "inbox/documents :: list";
    }

    @GetMapping("/{documentId}")
    public String document(@PathVariable String documentId,
                            @RequestParam(defaultValue = "all") String filter,
                            @RequestParam(defaultValue = "preview") String tab,
                            @RequestParam(required = false) String validatedPath,
                            Model model) {
        InboxDocument found = findOrThrow(documentId);
        model.addAttribute("document", InboxDocumentView.of(found, analysisStore, extractionQueue));
        model.addAttribute("filter", filter);
        model.addAttribute("tab", tab);
        model.addAttribute("toasts", validatedPath == null || validatedPath.isBlank() ? List.of()
                : List.of(Toast.success(Messages.resolve(messageSource, "document.validatedToast.title", List.of()))
                        .withDescription(validatedPath)
                        .withDuration(Duration.ofSeconds(3))));
        List<String> ids = filteredDocumentIds(buildSnapshot(), filter);
        int index = ids.indexOf(documentId);
        model.addAttribute("previousDocumentId", index > 0 ? ids.get(index - 1) : null);
        model.addAttribute("nextDocumentId", index >= 0 && index < ids.size() - 1 ? ids.get(index + 1) : null);
        if (found.format() instanceof SupportedFormat) {
            ValidationService.DocumentSummary summary = validationService.summarize(found);
            model.addAttribute("proposedArchivePath", toDisplayPath(summary.relativePath()));
            model.addAttribute("namingWarnings", summary.warnings());
            populateTypeSection(model, found);
        }
        return "inbox/document";
    }

    @PostMapping("/{documentId}/type")
    public String chooseType(@PathVariable String documentId, @RequestParam(required = false) String typeId,
                              @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save((typeId == null || typeId.isBlank())
                ? analysis.withChosenTypeId(null)
                : analysis.withChosenTypeId(typeId));
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/type/reset")
    public String resetTypeChoice(@PathVariable String documentId, @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withChosenTypeId(null));
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    /**
     * {@code tagId} préfixé de {@code ~} représente la saisie libre en cours, réinjectée dans le
     * combobox pour qu'elle reste visible et sélectionnée après un rechargement (voir
     * {@link TagCategoryView#manualTagValue()}).
     */
    @PostMapping("/{documentId}/tags/{categoryId}")
    public String chooseTag(@PathVariable String documentId, @PathVariable String categoryId,
                             @RequestParam(required = false) String tagId,
                             @RequestParam(required = false) String value,
                             @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        boolean tagIdBlank = tagId == null || tagId.isBlank();
        boolean valueBlank = value == null || value.isBlank();
        if (!tagIdBlank && tagId.startsWith("~")) {
            String freeText = URLDecoder.decode(tagId.substring(1), StandardCharsets.UTF_8);
            analysisStore.save(analysis.withTagChoice(categoryId, TagChoice.ofFreeText(freeText)));
            return "redirect:/inbox/" + documentId + tabQuery(tab);
        }
        if (tagIdBlank && valueBlank) {
            analysisStore.save(analysis.withTagChoiceReset(categoryId));
            return "redirect:/inbox/" + documentId + tabQuery(tab);
        }
        TagChoice choice = tagIdBlank ? TagChoice.ofFreeText(value) : TagChoice.ofTag(tagId);
        analysisStore.save(analysis.withTagChoice(categoryId, choice));
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/tags/{categoryId}/reset")
    public String resetTagChoice(@PathVariable String documentId, @PathVariable String categoryId,
                                  @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withTagChoiceReset(categoryId));
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    /**
     * {@code choice} encode un candidat détecté ou une saisie libre dans une seule valeur, pour
     * rester sélectionnable dans un unique combobox (Candidats/Autres) : {@code date} seul pour
     * une saisie libre (pas de libellé, jamais ambigu avec un candidat qui en porte toujours un,
     * même vide), ou {@code date~libellé} (libellé encodé en URL) pour un candidat détecté, afin
     * qu'il reste reconnaissable après ce choix (analyse §5.4).
     */
    @PostMapping("/{documentId}/date")
    public String chooseDate(@PathVariable String documentId, @RequestParam(required = false) String choice,
                              @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        if (choice == null || choice.isBlank()) {
            analysisStore.save(analysis.withDateChoiceReset());
            return "redirect:/inbox/" + documentId + tabQuery(tab);
        }
        int separator = choice.indexOf('~');
        LocalDate date = LocalDate.parse(separator < 0 ? choice : choice.substring(0, separator));
        String label = separator < 0 ? null
                : URLDecoder.decode(choice.substring(separator + 1), StandardCharsets.UTF_8);
        analysisStore.save(analysis.withChosenDate(date, label));
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/date/reset")
    public String resetDateChoice(@PathVariable String documentId, @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withDateChoiceReset());
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/rule")
    public String chooseRule(@PathVariable String documentId, @RequestParam(required = false) String ruleId,
                              @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        if (ruleId == null || ruleId.isBlank()) {
            analysisStore.save(analysis.withRuleChoiceReset());
            return "redirect:/inbox/" + documentId + tabQuery(tab);
        }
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
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/rule/none")
    public String chooseNoRule(@PathVariable String documentId, @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withNoRuleChosen());
        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    @PostMapping("/{documentId}/rule/reset")
    public String resetRuleChoice(@PathVariable String documentId, @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        analysisStore.save(analysis.withRuleChoiceReset());
        return "redirect:/inbox/" + documentId + tabQuery(tab);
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

    /**
     * Rectangles de surlignage (tranche 9), en JSON : seul moyen pour {@code highlight-overlay.mjs}
     * (exécuté dans l'iframe du viewer pdf.js, document séparé de {@code inbox/document.html})
     * d'atteindre ces données. Pour la prévisualisation image, le même calcul est exposé
     * directement au modèle Thymeleaf par {@link #populateTypeAndRuleSections}, sans passer par
     * cet endpoint.
     */
    @GetMapping("/{documentId}/highlights")
    @ResponseBody
    public HighlightsResponse highlights(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);
        StoredAnalysis analysis = analysisStore.find(document.contentHash()).orElseThrow(DocumentNotFoundException::new);
        return computeHighlights(analysis, preferredDateLabelsFor(analysis));
    }

    /**
     * Résolution règle-ou-type du libellé de date préféré (voir {@link #populateTypeAndRuleSections}),
     * dupliquée ici volontairement : cet endpoint JSON reste indépendant, pas de contexte de modèle
     * partagé avec le rendu de la page à réutiliser.
     */
    private List<String> preferredDateLabelsFor(StoredAnalysis analysis) {
        List<String> words = analysis.extractedText().words().stream().map(Word::normalized).toList();
        List<Type> allTypes = definitionsStore.current().types();
        List<Type> activeTypes = allTypes.stream().filter(Type::active).toList();
        String effectiveTypeId = TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());
        Optional<Type> effectiveType = allTypes.stream().filter(type -> type.id().equals(effectiveTypeId)).findFirst();

        List<Category> activeCategories = definitionsStore.current().categories().stream()
                .filter(Category::active).toList();
        List<Tag> activeTags = definitionsStore.current().tags().stream().filter(Tag::active).toList();
        Set<String> categoryIdsWithResolvedValue = TagDetector.detectByCategory(words, activeCategories, activeTags)
                .stream()
                .filter(proposition -> TagResolution
                        .effectiveChoice(proposition, analysis.tagChoice(proposition.category().id())).isPresent())
                .map(proposition -> proposition.category().id())
                .collect(Collectors.toSet());

        List<Rule> allRules = definitionsStore.current().rules();
        List<Rule> activeRules = allRules.stream().filter(Rule::active).toList();
        RuleProposition ruleProposition = RuleDetector.detect(effectiveTypeId, activeRules, allTypes,
                categoryIdsWithResolvedValue);
        String effectiveRuleId = RuleResolution.effectiveRuleId(ruleProposition, analysis.chosenRuleId(),
                analysis.chosenRuleIsFreeChoice(), analysis.noRuleChosen(), allRules);
        Optional<Rule> effectiveRule = effectiveRuleId == null ? Optional.empty()
                : allRules.stream().filter(rule -> rule.id().equals(effectiveRuleId)).findFirst();

        return DateDetector.resolvePreferredDateLabels(
                effectiveRule.map(Rule::preferredDateLabels).orElse(List.of()),
                effectiveType.map(Type::preferredDateLabels).orElse(List.of()));
    }

    @DeleteMapping("/{documentId}")
    public String delete(@PathVariable String documentId,
                          @RequestParam(defaultValue = "all") String filter,
                          @RequestParam(defaultValue = "preview") String tab,
                          @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                          HttpServletResponse response,
                          Model model) throws IOException {
        Path relativePath = DocumentId.decode(documentId);
        findOrThrow(documentId);

        String nextDocumentId = "inbox-list".equals(hxTarget) ? null : nextDocumentId(documentId, filter);

        inboxFiles.delete(relativePath);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            response.setHeader("HX-Redirect", nextDocumentId != null
                    ? "/inbox/" + nextDocumentId + redirectQuery(filter, tab)
                    : "/inbox" + redirectQuery(filter, tab));
        }
        populateList(model, filter);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/validate")
    public String validate(@PathVariable String documentId,
                            @RequestParam(defaultValue = "all") String filter,
                            @RequestParam(defaultValue = "preview") String tab,
                            @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                            HttpServletResponse response,
                            Model model) throws IOException {
        InboxDocument document = findOrThrow(documentId);
        if (!(document.format() instanceof SupportedFormat)) {
            throw new DocumentNotFoundException();
        }

        String nextDocumentId = "inbox-list".equals(hxTarget) ? null : nextDocumentId(documentId, filter);
        // Calculé avant validate() (le document sort alors de l'inbox) ; seulement quand il sert
        // vraiment (passage au document suivant), pas depuis la liste (hxTarget="inbox-list").
        String archivedPath = nextDocumentId != null
                ? toDisplayPath(validationService.summarize(document).relativePath()) : null;

        validationService.validate(document);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            String target = nextDocumentId != null
                    ? "/inbox/" + nextDocumentId + redirectQuery(filter, tab)
                    // Pas de toast en revenant à la liste (dernier document du filtre) : pas
                    // d'écran suivant où un nouveau contenu pourrait faire croire, à tort, que la
                    // validation précédente n'a pas été prise en compte (voir nextDocumentId != null).
                    : "/inbox" + redirectQuery(filter, tab);
            if (archivedPath != null) {
                target += (target.contains("?") ? "&" : "?")
                        + "validatedPath=" + URLEncoder.encode(archivedPath, StandardCharsets.UTF_8);
            }
            response.setHeader("HX-Redirect", target);
        }
        populateList(model, filter);
        return "inbox/documents :: list";
    }

    @PostMapping("/tesseract-recheck")
    public String recheckTesseract(@RequestParam(defaultValue = "all") String filter, Model model) {
        tesseractAvailabilityChecker.recheckNow();
        populateList(model, filter);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/reanalyze")
    public String reanalyze(@PathVariable String documentId, @RequestParam(defaultValue = "preview") String tab) {
        InboxDocument document = findOrThrow(documentId);

        analysisStore.delete(document.contentHash());
        extractionQueue.submit(document.contentHash(), () -> extractionTask.run(document));

        return "redirect:/inbox/" + documentId + tabQuery(tab);
    }

    private static String toDisplayPath(Path relativePath) {
        return relativePath.toString().replace(java.io.File.separatorChar, '/');
    }

    private void populateTypeSection(Model model, InboxDocument document) {
        analysisStore.find(document.contentHash())
                .filter(analysis -> analysis.status() == AnalysisStatus.EXTRACTED)
                .ifPresent(analysis -> populateTypeAndRuleSections(model, analysis));
    }

    private void populateTypeAndRuleSections(Model model, StoredAnalysis analysis) {
        List<String> words = analysis.extractedText().words().stream().map(Word::normalized).toList();
        List<Type> activeTypes = definitionsStore.current().types().stream().filter(Type::active).toList();
        TypeProposition typeProposition = TypeDetector.detect(words, activeTypes);
        String effectiveTypeId = TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());
        Set<String> candidateTypeIds = typeProposition.candidates().stream()
                .map(candidate -> candidate.type().id()).collect(Collectors.toSet());
        model.addAttribute("typeCandidates", typeProposition.candidates());
        model.addAttribute("otherActiveTypes",
                activeTypes.stream().filter(type -> !candidateTypeIds.contains(type.id()))
                        .sorted(Comparator.comparing(Type::name)).toList());
        model.addAttribute("chosenTypeId", effectiveTypeId);

        List<Type> allTypes = definitionsStore.current().types();
        Optional<Type> effectiveType = allTypes.stream().filter(type -> type.id().equals(effectiveTypeId)).findFirst();
        model.addAttribute("chosenTypeDescription", effectiveType.map(Type::description).orElse(null));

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
            Set<String> candidateTagIds = proposition.candidates().stream()
                    .map(candidate -> candidate.tag().id()).collect(Collectors.toSet());
            List<Tag> otherTagsOfCategory = activeTagsOfCategory.stream()
                    .filter(tag -> !candidateTagIds.contains(tag.id()))
                    .sorted(Comparator.comparing(Tag::name))
                    .toList();
            tagCategoryViews.add(new TagCategoryView(proposition.category(), proposition.candidates(),
                    activeTagsOfCategory, otherTagsOfCategory, effective.tagId(), effective.freeText(),
                    chosen.isPresent()));
        }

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

        model.addAttribute("tagCategories",
                relevantTagCategoryViews(tagCategoryViews, effectiveTypeId, effectiveType, effectiveRule, activeRules));

        List<String> preferredDateLabels = DateDetector.resolvePreferredDateLabels(
                effectiveRule.map(Rule::preferredDateLabels).orElse(List.of()),
                effectiveType.map(Type::preferredDateLabels).orElse(List.of()));
        DateProposition dateProposition = DateDetector.detect(analysis.extractedText(), preferredDateLabels,
                LocalDate.now());
        DateCandidate effectiveDate = DateResolution.effectiveDate(dateProposition, analysis.chosenDate(),
                analysis.chosenDateLabel());
        List<DateOptionView> dateCandidateOptions = dateProposition.candidates().stream()
                .sorted(Comparator.comparing(DateCandidate::date))
                .map(candidate -> dateOptionView(candidate, candidate.equals(effectiveDate)))
                .toList();
        model.addAttribute("dateCandidateOptions", dateCandidateOptions);
        model.addAttribute("manualDateOption", effectiveDate != null && effectiveDate.label() == null
                ? dateOptionView(effectiveDate, true) : null);

        List<RuleCandidateView> candidateViews = ruleProposition.candidates().stream()
                .map(RuleCandidate::rule)
                .map(rule -> new RuleCandidateView(rule.id(), rule.name()))
                .toList();

        Set<String> candidateRuleIds = candidateViews.stream().map(RuleCandidateView::id).collect(Collectors.toSet());
        model.addAttribute("ruleCandidates", candidateViews);
        model.addAttribute("otherRules", allRules.stream().filter(rule -> !candidateRuleIds.contains(rule.id()))
                .sorted(Comparator.comparing(Rule::name)).toList());
        model.addAttribute("chosenRuleId", effectiveRuleId);
        model.addAttribute("chosenRuleDescription", effectiveRule.map(Rule::description).orElse(null));

        HighlightsResponse highlights = computeHighlights(analysis, preferredDateLabels);
        model.addAttribute("highlightRects", highlights.rects());
        model.addAttribute("highlightedColorKeys",
                highlights.legend().stream().map(LegendEntryView::colorKey).collect(Collectors.toSet()));

        Map<Integer, Map<NormalizedRect, HighlightRectView>> rectsByPage = highlights.rects().stream()
                .collect(Collectors.groupingBy(HighlightRectView::page,
                        Collectors.toMap(rect -> new NormalizedRect(rect.x0(), rect.y0(), rect.x1(), rect.y1()),
                                rect -> rect, (first, second) -> first)));

        List<ExtractedPageView> extractedTextPages = analysis.extractedText().pages().stream()
                .map(page -> {
                    Map<NormalizedRect, HighlightRectView> pageRects =
                            rectsByPage.getOrDefault(page.number(), Map.of());
                    List<ExtractedWordView> wordViews = page.words().stream()
                            .map(word -> {
                                HighlightRectView match = pageRects.get(word.rect());
                                return match == null
                                        ? new ExtractedWordView(word.original(), null, null, null)
                                        : new ExtractedWordView(word.original(), match.colorKey(),
                                                match.color(), match.clickValue());
                            })
                            .toList();
                    return new ExtractedPageView(page.number() + 1, page.ocr(), wordViews);
                })
                .toList();
        model.addAttribute("extractedTextPages", extractedTextPages);
    }

    /**
     * Limite les sélecteurs de tags affichés aux catégories dont le type ou la règle ont
     * effectivement besoin (modèle de nom du type, chemin/nom de la règle — §3.1, §3.4) : montrer
     * toute catégorie active, y compris celles qu'aucune règle ne pourrait utiliser pour ce type,
     * ajoute du bruit sans aider la validation. Tant qu'aucune règle n'est encore résolue (plusieurs
     * candidates valides, ambiguïté à trancher), toutes les catégories demandées par au moins une
     * règle candidate du type restent visibles : masquer trop tôt retirerait justement la valeur qui
     * permettrait de départager les candidates (ex. §8, habitation vs véhicule). Sans type résolu,
     * rien n'est encore su : la liste complète reste affichée (comportement inchangé) plutôt que de
     * tout masquer.
     *
     * {@code rule.additionalCategoryIds()} seul (pas {@link RequestedCategories#effectiveFor}) :
     * cette dernière inclut aussi les catégories héritées de TOUS les types de la règle
     * ({@code rule.typeIds()}), pas seulement du type effectivement retenu — déjà couvert
     * séparément par {@code effectiveType.requestedCategoryIds()} ci-dessous. Une règle à plusieurs
     * types (ex. §3.4 « Facture, Avis d'échéance » vers le même chemin) ne doit pas faire apparaître
     * les catégories propres à l'AUTRE type si elles ne sont pas aussi dans le chemin/nom de la
     * règle elle-même.
     */
    private static List<TagCategoryView> relevantTagCategoryViews(List<TagCategoryView> allViews,
                                                                    String effectiveTypeId, Optional<Type> effectiveType,
                                                                    Optional<Rule> effectiveRule, List<Rule> activeRules) {
        if (effectiveTypeId == null) {
            return allViews;
        }
        Set<String> relevantCategoryIds = new HashSet<>(effectiveType.map(Type::requestedCategoryIds).orElse(List.of()));
        if (effectiveRule.isPresent()) {
            relevantCategoryIds.addAll(effectiveRule.get().additionalCategoryIds());
        } else {
            activeRules.stream()
                    .filter(rule -> rule.typeIds().contains(effectiveTypeId))
                    .forEach(rule -> relevantCategoryIds.addAll(rule.additionalCategoryIds()));
        }
        return allViews.stream()
                .filter(view -> relevantCategoryIds.contains(view.category().id()))
                .toList();
    }

    public record ExtractedPageView(int number, boolean ocr, List<ExtractedWordView> words) {
    }

    public record ExtractedWordView(String text, String colorKey, String color, String clickValue) {
    }

    private static final String TYPE_HIGHLIGHT_COLOR = "#f59e0b";
    private static final String DATE_HIGHLIGHT_COLOR = "#3b82f6";

    /**
     * Surlignage (tranche 9) : mots-clés du type retenu, valeurs du tag retenu par catégorie
     * (couleur de la catégorie), toutes les dates candidates (une par mot de leur empan, pas de
     * rectangle fusionné — voir {@link DateHighlight}). {@code preferredDateLabels} doit être le
     * même que celui passé à {@link DateDetector#detect} pour {@code dateCandidateOptions}
     * ({@link #populateTypeAndRuleSections}) : sinon la valeur de clic d'un mot surligné (bâtie
     * ici à partir du libellé éventuellement substitué par {@link DateDetector#preselect}) ne
     * correspondrait plus à aucune option du sélecteur, et le clic ne sélectionnerait plus rien.
     */
    private HighlightsResponse computeHighlights(StoredAnalysis analysis, List<String> preferredDateLabels) {
        ExtractedText extractedText = analysis.extractedText();
        List<String> words = extractedText.words().stream().map(Word::normalized).toList();
        List<Type> activeTypes = definitionsStore.current().types().stream().filter(Type::active).toList();
        String effectiveTypeId = TypeResolution.effectiveTypeId(words, activeTypes, analysis.chosenTypeId());

        List<LegendEntryView> legend = new ArrayList<>();
        List<HighlightRectView> rects = new ArrayList<>();

        activeTypes.stream().filter(type -> type.id().equals(effectiveTypeId)).findFirst()
                .ifPresent(type -> {
                    List<PageRect> typeRects = HighlightCalculator.forKeywords(extractedText, type.keywords().keywords());
                    if (!typeRects.isEmpty()) {
                        legend.add(new LegendEntryView("type", "Type : " + type.name(), TYPE_HIGHLIGHT_COLOR));
                        typeRects.forEach(rect -> rects.add(toView(rect, "type", TYPE_HIGHLIGHT_COLOR, null)));
                    }
                });

        List<Category> activeCategories = definitionsStore.current().categories().stream()
                .filter(Category::active).toList();
        List<Tag> activeTags = definitionsStore.current().tags().stream().filter(Tag::active).toList();
        for (CategoryTagProposition proposition : TagDetector.detectByCategory(words, activeCategories, activeTags)) {
            Category category = proposition.category();
            TagChoice effective = TagResolution.effectiveChoice(proposition, analysis.tagChoice(category.id()));
            if (effective.tagId() == null) {
                continue;
            }
            activeTags.stream().filter(tag -> tag.id().equals(effective.tagId())).findFirst()
                    .ifPresent(tag -> {
                        List<PageRect> tagRects = HighlightCalculator.forKeywords(extractedText,
                                tag.searchValues().keywords());
                        if (!tagRects.isEmpty()) {
                            String colorKey = "tag:" + category.id();
                            legend.add(new LegendEntryView(colorKey, category.name() + " : " + tag.name(),
                                    category.color()));
                            tagRects.forEach(rect -> rects.add(toView(rect, colorKey, category.color(), null)));
                        }
                    });
        }

        List<DateHighlight> dateHighlights = DateDetector.detect(extractedText, preferredDateLabels, LocalDate.now()).highlights();
        if (!dateHighlights.isEmpty()) {
            legend.add(new LegendEntryView("date", "Dates", DATE_HIGHLIGHT_COLOR));
            for (DateHighlight dateHighlight : dateHighlights) {
                String clickValue = dateOptionView(new DateCandidate(dateHighlight.date(), dateHighlight.label()), false)
                        .value();
                rects.add(new HighlightRectView(dateHighlight.page(), dateHighlight.rect().x0(),
                        dateHighlight.rect().y0(), dateHighlight.rect().x1(), dateHighlight.rect().y1(),
                        "date", DATE_HIGHLIGHT_COLOR, clickValue));
            }
        }

        return new HighlightsResponse(legend, rects);
    }

    private static HighlightRectView toView(PageRect rect, String colorKey, String color, String clickValue) {
        return new HighlightRectView(rect.page(), rect.rect().x0(), rect.rect().y0(), rect.rect().x1(),
                rect.rect().y1(), colorKey, color, clickValue);
    }

    public record HighlightsResponse(List<LegendEntryView> legend, List<HighlightRectView> rects) {
    }

    public record LegendEntryView(String colorKey, String label, String color) {
    }

    public record HighlightRectView(int page, double x0, double y0, double x1, double y1, String colorKey,
                                     String color, String clickValue) {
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
                                   List<Tag> otherTagsOfCategory, String effectiveTagId, String effectiveFreeText,
                                   boolean chosenManually) {

        /**
         * Valeur à poser dans le combobox pour représenter la saisie libre en cours, préfixée de
         * {@code ~} pour la distinguer d'un identifiant de tag connu (voir {@code chooseTag}).
         */
        public String manualTagValue() {
            return effectiveFreeText == null ? null : "~" + URLEncoder.encode(effectiveFreeText, StandardCharsets.UTF_8);
        }
    }

    public record RuleCandidateView(String id, String name) {
    }

    private static final int DATE_LABEL_MAX_LENGTH = 40;

    public record DateOptionView(String value, String displayText, boolean selected) {
    }

    private static DateOptionView dateOptionView(DateCandidate candidate, boolean selected) {
        String displayText = candidate.label() == null || candidate.label().isBlank()
                ? candidate.date().toString()
                : candidate.date() + " - " + truncate(candidate.label(), DATE_LABEL_MAX_LENGTH);
        String value = candidate.label() == null ? candidate.date().toString()
                : candidate.date() + "~" + URLEncoder.encode(candidate.label(), StandardCharsets.UTF_8);
        return new DateOptionView(value, displayText, selected);
    }

    private static String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength - 1) + "…";
    }

    private InboxDocument findOrThrow(String documentId) {
        Path relativePath = DocumentId.decode(documentId);
        return scanner.find(relativePath).orElseThrow(DocumentNotFoundException::new);
    }

    public record FilterOptionView(String id, String name) {
    }

    public record InboxRowView(String documentId, String fileName, String subfolder, boolean supported,
                                String unsupportedReason, String extractionStatus, String extractionErrorMessage,
                                boolean ready, String warningsMessage, String ruleLabel, String destination) {
    }

    private record InboxSnapshot(List<InboxDocumentView> views,
                                  Map<String, ValidationService.DocumentSummary> summaries,
                                  List<Rule> allRules) {
    }

    private InboxSnapshot buildSnapshot() {
        List<InboxDocument> inboxDocuments = scanner.currentDocuments();
        List<InboxDocumentView> allViews = inboxDocuments.stream()
                .map(document -> InboxDocumentView.of(document, analysisStore, extractionQueue))
                .toList();

        Map<String, ValidationService.DocumentSummary> summaries = new HashMap<>();
        for (int i = 0; i < inboxDocuments.size(); i++) {
            InboxDocumentView view = allViews.get(i);
            if ("extrait".equals(view.extractionStatus())) {
                summaries.put(view.documentId(), validationService.summarize(inboxDocuments.get(i)));
            }
        }
        return new InboxSnapshot(allViews, summaries, definitionsStore.current().rules());
    }

    private List<String> filteredDocumentIds(InboxSnapshot snapshot, String filter) {
        return snapshot.views().stream()
                .map(view -> toRowView(view, snapshot.summaries().get(view.documentId()), snapshot.allRules()))
                .filter(row -> matchesFilter(row, snapshot.summaries().get(row.documentId()), filter))
                .map(InboxRowView::documentId)
                .toList();
    }

    private String nextDocumentId(String documentId, String filter) {
        List<String> ids = filteredDocumentIds(buildSnapshot(), filter);
        int index = ids.indexOf(documentId);
        return (index >= 0 && index < ids.size() - 1) ? ids.get(index + 1) : null;
    }

    private static String redirectQuery(String filter, String tab) {
        List<String> params = new ArrayList<>();
        if (filter != null && !filter.equals("all")) {
            params.add("filter=" + URLEncoder.encode(filter, StandardCharsets.UTF_8));
        }
        if (tab != null && !tab.equals("preview")) {
            params.add("tab=" + URLEncoder.encode(tab, StandardCharsets.UTF_8));
        }
        return params.isEmpty() ? "" : "?" + String.join("&", params);
    }

    private static String tabQuery(String tab) {
        return redirectQuery("all", tab);
    }

    private void populateList(Model model, String filter) {
        InboxSnapshot snapshot = buildSnapshot();
        Map<String, ValidationService.DocumentSummary> summaries = snapshot.summaries();

        Set<String> typeIdsPresent = summaries.values().stream()
                .map(ValidationService.DocumentSummary::effectiveTypeId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<String> ruleIdsPresent = summaries.values().stream()
                .map(ValidationService.DocumentSummary::effectiveRuleId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<FilterOptionView> filterTypeOptions = definitionsStore.current().types().stream()
                .filter(type -> typeIdsPresent.contains(type.id()))
                .map(type -> new FilterOptionView(type.id(), type.name()))
                .toList();
        List<FilterOptionView> filterRuleOptions = snapshot.allRules().stream()
                .filter(rule -> ruleIdsPresent.contains(rule.id()))
                .map(rule -> new FilterOptionView(rule.id(), rule.name()))
                .toList();

        List<InboxRowView> rows = snapshot.views().stream()
                .map(view -> toRowView(view, summaries.get(view.documentId()), snapshot.allRules()))
                .filter(row -> matchesFilter(row, summaries.get(row.documentId()), filter))
                .toList();

        model.addAttribute("rows", rows);
        model.addAttribute("filter", filter);
        model.addAttribute("filterTypeOptions", filterTypeOptions);
        model.addAttribute("filterRuleOptions", filterRuleOptions);
        model.addAttribute("scanDelaySeconds", properties.getInboxScanDelay().toSeconds());
        model.addAttribute("tesseractStatus", tesseractAvailabilityChecker.currentStatus());
        model.addAttribute("definitionsReloadErrors", definitionsStore.lastReloadErrors());
        model.addAttribute("validatedCount", validatedCountStore.count());
    }

    private InboxRowView toRowView(InboxDocumentView view, ValidationService.DocumentSummary summary,
                                    List<Rule> allRules) {
        return new InboxRowView(view.documentId(), view.fileName(), view.subfolder(), view.supported(),
                view.unsupportedReason(), view.extractionStatus(), view.extractionErrorMessage(),
                summary != null && summary.ready(), warningsMessage(summary),
                ruleLabel(summary, allRules), destination(summary));
    }

    private static String warningsMessage(ValidationService.DocumentSummary summary) {
        if (summary == null || summary.warnings().isEmpty()) {
            return null;
        }
        ValidationService.NamingWarnings warnings = summary.warnings();
        List<String> parts = new ArrayList<>();
        if (warnings.usingDefaultPath()) {
            parts.add("Aucune règle ne correspond : chemin par défaut utilisé.");
        }
        if (warnings.usingDefaultFileNameTemplate()) {
            parts.add("Aucun modèle de nom défini : nom par défaut utilisé.");
        }
        if (!warnings.missingTokenNames().isEmpty()) {
            parts.add("Valeur manquante pour : " + String.join(", ", warnings.missingTokenNames()) + ".");
        }
        return String.join(" ", parts);
    }

    private static String ruleLabel(ValidationService.DocumentSummary summary, List<Rule> allRules) {
        if (summary == null) {
            return "—";
        }
        if (summary.effectiveRuleId() != null) {
            return allRules.stream().filter(rule -> rule.id().equals(summary.effectiveRuleId()))
                    .findFirst().map(Rule::name).orElse("—");
        }
        return summary.ruleCandidateCount() == 0 ? "Aucune règle correspondante"
                : summary.ruleCandidateCount() + " règles correspondantes";
    }

    private String destination(ValidationService.DocumentSummary summary) {
        return summary == null ? "—" : toDisplayPath(summary.relativePath());
    }

    private static boolean matchesFilter(InboxRowView row, ValidationService.DocumentSummary summary,
                                          String filter) {
        return switch (filter == null ? "all" : filter) {
            case "ready" -> row.ready();
            case "unsupported" -> !row.supported();
            case String f when f.startsWith("rule:") -> summary != null && f.substring(5).equals(summary.effectiveRuleId());
            case String f when f.startsWith("type:") -> summary != null && f.substring(5).equals(summary.effectiveTypeId());
            case String f when f.startsWith("tag:") -> summary != null && summary.effectiveTagChoices().values()
                    .stream().anyMatch(choice -> f.substring(4).equals(choice.tagId()));
            default -> true;
        };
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
