package be.lafargue.paperless.archive;

import be.lafargue.paperless.core.dates.DateCandidate;
import be.lafargue.paperless.core.dates.DateDetector;
import be.lafargue.paperless.core.dates.DateProposition;
import be.lafargue.paperless.core.dates.DateResolution;
import be.lafargue.paperless.core.dates.DateTokens;
import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.detection.CategoryTagProposition;
import be.lafargue.paperless.core.detection.RuleDetector;
import be.lafargue.paperless.core.detection.RuleProposition;
import be.lafargue.paperless.core.detection.RuleResolution;
import be.lafargue.paperless.core.detection.TagChoice;
import be.lafargue.paperless.core.detection.TagDetector;
import be.lafargue.paperless.core.detection.TagResolution;
import be.lafargue.paperless.core.detection.TypeResolution;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.naming.CategoryTokens;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.inbox.Sha256;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.ArchivingEntry;
import be.lafargue.paperless.storage.ArchivingHistoryStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UsageStore;
import be.lafargue.paperless.storage.ValidatedCountStore;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * Action « Valider » (analyse §6.2, §4.2 ; architecture §6.4). Recalcule le type et la règle
 * effectifs exactement comme la review (mêmes fonctions pures du cœur) : ce qui est affiché à
 * l'utilisateur est garanti être ce qui sera archivé.
 */
@Component
public class ValidationService {

    private final InboxFiles inboxFiles;
    private final ArchiveFiles archiveFiles;
    private final AnalysisStore analysisStore;
    private final DefinitionsStore definitionsStore;
    private final UsageStore usageStore;
    private final ValidatedCountStore validatedCountStore;
    private final ArchivingHistoryStore historyStore;
    private final ReentrantLock archivingLock = new ReentrantLock();

    public ValidationService(InboxFiles inboxFiles, ArchiveFiles archiveFiles, AnalysisStore analysisStore,
                              DefinitionsStore definitionsStore, UsageStore usageStore,
                              ValidatedCountStore validatedCountStore, ArchivingHistoryStore historyStore) {
        this.inboxFiles = inboxFiles;
        this.archiveFiles = archiveFiles;
        this.analysisStore = analysisStore;
        this.definitionsStore = definitionsStore;
        this.usageStore = usageStore;
        this.validatedCountStore = validatedCountStore;
        this.historyStore = historyStore;
    }

    /** Résultat de {@link #cancel(String)} (architecture §6.5). */
    public enum CancellationResult {
        CANCELLED, NOT_FOUND, ALREADY_CANCELLED, FILE_MISSING, HASH_CHANGED
    }

    /**
     * Aperçu affiché dans la review, recalculé à chaque affichage, sans verrou (§6.4 : accepté
     * qu'il soit légèrement périmé en cas de validation concurrente d'un autre document).
     */
    public Path previewRelativePath(InboxDocument document) {
        return resolve(document).relativePath();
    }

    /**
     * Repli ou jeton sans valeur détecté à l'exécution pendant la résolution du nom/chemin — pas
     * depuis les catégories demandées déclarées (qui peuvent être périmées, voir tranche 12, pas
     * encore faite) : un jeton utilisé par le gabarit en vigueur mais absent de la définition
     * concernée serait sinon silencieusement retiré (§4.2) sans que l'utilisateur le sache.
     */
    public record NamingWarnings(boolean usingDefaultPath, boolean usingDefaultFileNameTemplate,
                                  List<String> missingTokenNames) {
        public boolean isEmpty() {
            return !usingDefaultPath && !usingDefaultFileNameTemplate && missingTokenNames.isEmpty();
        }
    }

    /**
     * Résumé pour la liste de l'inbox et l'aperçu de validation groupée (tranche 10) : même calcul
     * que {@link #previewRelativePath}, sans le refaire une 3e fois.
     */
    public record DocumentSummary(boolean ready, String effectiveTypeId, String effectiveRuleId,
                                   int ruleCandidateCount, NamingWarnings warnings, Path relativePath,
                                   Map<String, TagChoice> effectiveTagChoices) {
    }

    public DocumentSummary summarize(InboxDocument document) {
        Resolution resolution = resolve(document);
        return new DocumentSummary(resolution.ready(), resolution.effectiveTypeId(), resolution.effectiveRuleId(),
                resolution.ruleCandidateCount(), resolution.warnings(), resolution.relativePath(),
                resolution.effectiveTagChoices());
    }

    public void validate(InboxDocument document) throws IOException {
        archivingLock.lock();
        try {
            Resolution resolution = resolve(document);
            Path destination = archiveFiles.prepareDestination(resolution.relativePath());
            inboxFiles.moveTo(document.relativePath(), destination);
            analysisStore.delete(document.contentHash());
            List<String> recordedUsageIds = recordUsage(resolution);
            validatedCountStore.increment();
            historyStore.record(new ArchivingEntry(UUID.randomUUID().toString(),
                    document.relativePath().toString(), resolution.relativePath().toString(),
                    document.contentHash(), LocalDate.now(), false, recordedUsageIds));
        } finally {
            archivingLock.unlock();
        }
    }

    /**
     * Annulation d'un archivage (analyse §6.4, architecture §6.5), sous le même verrou que
     * {@link #validate}. Refusée si le fichier archivé n'est plus présent ou si son empreinte a
     * changé depuis (document modifié ou remplacé en dehors de l'application).
     */
    public CancellationResult cancel(String entryId) throws IOException {
        archivingLock.lock();
        try {
            Optional<ArchivingEntry> maybeEntry = historyStore.find(entryId);
            if (maybeEntry.isEmpty()) {
                return CancellationResult.NOT_FOUND;
            }
            ArchivingEntry entry = maybeEntry.get();
            if (entry.cancelled()) {
                return CancellationResult.ALREADY_CANCELLED;
            }
            Path archiveRelativePath = Path.of(entry.archivePath());
            if (!archiveFiles.exists(archiveRelativePath)) {
                return CancellationResult.FILE_MISSING;
            }
            String currentHash;
            try (InputStream in = archiveFiles.openStream(archiveRelativePath)) {
                currentHash = Sha256.of(in);
            }
            if (!currentHash.equals(entry.contentHash())) {
                return CancellationResult.HASH_CHANGED;
            }

            Path originRelativePath = Path.of(entry.originPath());
            Path directory = originRelativePath.getParent() == null ? Path.of("") : originRelativePath.getParent();
            String fileName = originRelativePath.getFileName().toString();
            int dot = fileName.lastIndexOf('.');
            String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
            String extension = dot > 0 ? fileName.substring(dot + 1) : "";
            String uniqueName = ArchiveNaming.uniqueFileName(stem, extension,
                    candidate -> inboxFiles.exists(directory.resolve(candidate)));
            Path restoredRelativePath = directory.resolve(uniqueName);

            Path destination = inboxFiles.prepareDestination(restoredRelativePath);
            archiveFiles.moveTo(archiveRelativePath, destination);
            historyStore.markCancelled(entryId);
            entry.recordedUsageIds().forEach(usageStore::decrement);
            return CancellationResult.CANCELLED;
        } finally {
            archivingLock.unlock();
        }
    }

    private List<String> recordUsage(Resolution resolution) {
        List<String> recordedIds = new ArrayList<>();
        if (resolution.effectiveTypeId() != null) {
            usageStore.recordUsed(resolution.effectiveTypeId());
            recordedIds.add(resolution.effectiveTypeId());
        }
        if (resolution.effectiveRuleId() != null) {
            usageStore.recordUsed(resolution.effectiveRuleId());
            recordedIds.add(resolution.effectiveRuleId());
        }
        resolution.effectiveTagChoices().forEach((categoryId, choice) -> {
            if (choice.isPresent()) {
                usageStore.recordUsed(categoryId);
                recordedIds.add(categoryId);
            }
            if (choice.tagId() != null) {
                usageStore.recordUsed(choice.tagId());
                recordedIds.add(choice.tagId());
            }
        });
        return recordedIds;
    }

    private record Resolution(boolean ready, String effectiveTypeId, String effectiveRuleId, int ruleCandidateCount,
                               NamingWarnings warnings, Path relativePath, Map<String, TagChoice> effectiveTagChoices) {
    }

    private Resolution resolve(InboxDocument document) {
        String fileName = document.fileName();
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";

        Optional<StoredAnalysis> analysis = analysisStore.find(document.contentHash());
        List<Type> allTypes = definitionsStore.current().types();
        List<Type> activeTypes = allTypes.stream().filter(Type::active).toList();
        // Note : pas de `analysis.map(...).orElse(...)` ici — si la fonction appliquée retourne
        // elle-même null (aucun type/règle effectif), Optional.map() le traite comme "absent" et
        // orElse() reprend la main à tort ; un if/else explicite évite ce piège.
        String effectiveTypeId = analysis.isPresent()
                ? TypeResolution.effectiveTypeId(wordsOf(analysis.get()), activeTypes, analysis.get().chosenTypeId())
                : null;
        Optional<Type> effectiveType = effectiveTypeId == null ? Optional.empty()
                : allTypes.stream().filter(type -> type.id().equals(effectiveTypeId)).findFirst();

        List<Category> activeCategories = definitionsStore.current().categories().stream()
                .filter(Category::active).toList();
        List<Tag> activeTags = definitionsStore.current().tags().stream().filter(Tag::active).toList();
        Map<String, TagChoice> effectiveTagChoices = new HashMap<>();
        if (analysis.isPresent()) {
            for (CategoryTagProposition proposition : TagDetector.detectByCategory(wordsOf(analysis.get()),
                    activeCategories, activeTags)) {
                String categoryId = proposition.category().id();
                TagChoice chosen = analysis.get().tagChoice(categoryId);
                effectiveTagChoices.put(categoryId, TagResolution.effectiveChoice(proposition, chosen));
            }
        }
        Set<String> categoryIdsWithResolvedValue = effectiveTagChoices.entrySet().stream()
                .filter(entry -> entry.getValue().isPresent())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());

        List<Rule> allRules = definitionsStore.current().rules();
        List<Rule> activeRules = allRules.stream().filter(Rule::active).toList();
        RuleProposition ruleProposition = RuleDetector.detect(effectiveTypeId, activeRules, allTypes,
                categoryIdsWithResolvedValue);
        String effectiveRuleId = analysis.isPresent()
                ? RuleResolution.effectiveRuleId(ruleProposition, analysis.get().chosenRuleId(),
                        analysis.get().chosenRuleIsFreeChoice(), analysis.get().noRuleChosen(), allRules)
                : ruleProposition.preselectedRuleId();
        Optional<Rule> effectiveRule = effectiveRuleId == null ? Optional.empty()
                : allRules.stream().filter(rule -> rule.id().equals(effectiveRuleId)).findFirst();

        List<String> preferredDateLabels = DateDetector.resolvePreferredDateLabels(
                effectiveRule.map(Rule::preferredDateLabels).orElse(List.of()),
                effectiveType.map(Type::preferredDateLabels).orElse(List.of()));
        DateProposition dateProposition = analysis.isPresent() && analysis.get().extractedText() != null
                ? DateDetector.detect(analysis.get().extractedText(), preferredDateLabels, LocalDate.now())
                : new DateProposition(List.of(), null, List.of());
        DateCandidate effectiveDate = analysis.isPresent()
                ? DateResolution.effectiveDate(dateProposition, analysis.get().chosenDate(),
                        analysis.get().chosenDateLabel())
                : dateProposition.preselected();

        Map<String, String> tokens = new HashMap<>();
        if (effectiveTypeId != null) {
            tokens.put("type", effectiveTypeId);
        }
        tokens.putAll(DateTokens.tokensFor(effectiveDate != null ? effectiveDate.date() : null));
        tokens.putAll(CategoryTokens.tokensFor(activeCategories, activeTags, effectiveTagChoices));

        String typeFileNameTemplate = effectiveType.map(Type::fileNameTemplate).orElse(null);
        Path path;
        String template;
        if (effectiveRule.isPresent()) {
            Rule rule = effectiveRule.get();
            String resolvedPath = ArchiveNaming.resolvePath(rule.path(), tokens);
            path = resolvedPath.isBlank() ? ArchiveNaming.DEFAULT_PATH : Path.of(resolvedPath);
            template = ArchiveNaming.resolveFileNameTemplate(rule.fileNameTemplate(), typeFileNameTemplate);
        } else {
            path = ArchiveNaming.DEFAULT_PATH;
            template = ArchiveNaming.resolveFileNameTemplate(null, typeFileNameTemplate);
        }
        String baseName = ArchiveNaming.resolveBaseName(template, tokens, stem);

        Path resolvedDirectory = path;
        String resolvedFileName = ArchiveNaming.uniqueFileName(baseName, extension,
                candidate -> archiveFiles.exists(resolvedDirectory.resolve(candidate)));

        Set<String> usedTokenNames = new HashSet<>(ArchiveNaming.tokenNames(template));
        effectiveRule.ifPresent(rule -> usedTokenNames.addAll(ArchiveNaming.pathTokenNames(rule.path())));
        List<String> missingTokenNames = usedTokenNames.stream()
                .filter(name -> !tokens.containsKey(name))
                .sorted()
                .toList();

        boolean usingDefaultFileNameTemplate = isBlank(effectiveRule.map(Rule::fileNameTemplate).orElse(null))
                && isBlank(typeFileNameTemplate);
        NamingWarnings warnings = new NamingWarnings(effectiveRule.isEmpty(), usingDefaultFileNameTemplate,
                missingTokenNames);

        boolean ready = effectiveTypeId != null && effectiveDate != null && effectiveRule.isPresent()
                && missingTokenNames.isEmpty();

        return new Resolution(ready, effectiveTypeId, effectiveRuleId, ruleProposition.candidates().size(), warnings,
                resolvedDirectory.resolve(resolvedFileName), effectiveTagChoices);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static List<String> wordsOf(StoredAnalysis analysis) {
        if (analysis.extractedText() == null) {
            return List.of();
        }
        return analysis.extractedText().words().stream().map(Word::normalized).toList();
    }
}
