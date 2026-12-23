package be.lafargue.paperless.archive;

import be.lafargue.paperless.core.dates.DateCandidate;
import be.lafargue.paperless.core.dates.DateDetector;
import be.lafargue.paperless.core.dates.DateProposition;
import be.lafargue.paperless.core.dates.DateResolution;
import be.lafargue.paperless.core.dates.DateTokens;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import be.lafargue.paperless.core.detection.RuleDetector;
import be.lafargue.paperless.core.detection.RuleProposition;
import be.lafargue.paperless.core.detection.RuleResolution;
import be.lafargue.paperless.core.detection.TypeResolution;
import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.core.text.Word;
import be.lafargue.paperless.definitions.DefinitionsStore;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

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
    private final ReentrantLock archivingLock = new ReentrantLock();

    public ValidationService(InboxFiles inboxFiles, ArchiveFiles archiveFiles, AnalysisStore analysisStore,
                              DefinitionsStore definitionsStore) {
        this.inboxFiles = inboxFiles;
        this.archiveFiles = archiveFiles;
        this.analysisStore = analysisStore;
        this.definitionsStore = definitionsStore;
    }

    /**
     * Aperçu affiché dans la review, recalculé à chaque affichage, sans verrou (§6.4 : accepté
     * qu'il soit légèrement périmé en cas de validation concurrente d'un autre document).
     */
    public Path previewRelativePath(InboxDocument document) {
        return resolveRelativePath(document);
    }

    public void validate(InboxDocument document) throws IOException {
        archivingLock.lock();
        try {
            Path relativePath = resolveRelativePath(document);
            Path destination = archiveFiles.prepareDestination(relativePath);
            inboxFiles.moveTo(document.relativePath(), destination);
            analysisStore.delete(document.contentHash());
        } finally {
            archivingLock.unlock();
        }
    }

    private Path resolveRelativePath(InboxDocument document) {
        String fileName = document.fileName();
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";

        Optional<StoredAnalysis> analysis = analysisStore.find(document.contentHash());
        List<Type> activeTypes = definitionsStore.current().types().stream().filter(Type::active).toList();
        // Note : pas de `analysis.map(...).orElse(...)` ici — si la fonction appliquée retourne
        // elle-même null (aucun type/règle effectif), Optional.map() le traite comme "absent" et
        // orElse() reprend la main à tort ; un if/else explicite évite ce piège.
        String effectiveTypeId = analysis.isPresent()
                ? TypeResolution.effectiveTypeId(wordsOf(analysis.get()), activeTypes, analysis.get().chosenTypeId())
                : null;

        List<Rule> allRules = definitionsStore.current().rules();
        List<Rule> activeRules = allRules.stream().filter(Rule::active).toList();
        RuleProposition ruleProposition = RuleDetector.detect(effectiveTypeId, activeRules);
        String effectiveRuleId = analysis.isPresent()
                ? RuleResolution.effectiveRuleId(ruleProposition, analysis.get().chosenRuleId(),
                        analysis.get().chosenRuleIsFreeChoice(), analysis.get().noRuleChosen(), allRules)
                : ruleProposition.preselectedRuleId();
        Optional<Rule> effectiveRule = effectiveRuleId == null ? Optional.empty()
                : allRules.stream().filter(rule -> rule.id().equals(effectiveRuleId)).findFirst();

        DateProposition dateProposition = analysis.isPresent()
                ? DateDetector.detect(analysis.get().extractedText(),
                        effectiveRule.map(Rule::preferredDateLabel).orElse(null), LocalDate.now())
                : new DateProposition(List.of(), null);
        DateCandidate effectiveDate = analysis.isPresent()
                ? DateResolution.effectiveDate(dateProposition, analysis.get().chosenDate(),
                        analysis.get().chosenDateLabel())
                : dateProposition.preselected();

        Map<String, String> tokens = new HashMap<>();
        if (effectiveTypeId != null) {
            tokens.put("type", effectiveTypeId);
        }
        tokens.putAll(DateTokens.tokensFor(effectiveDate != null ? effectiveDate.date() : null));

        Path path;
        String template;
        if (effectiveRule.isPresent()) {
            Rule rule = effectiveRule.get();
            String resolvedPath = ArchiveNaming.resolvePath(rule.path(), tokens);
            path = resolvedPath.isBlank() ? ArchiveNaming.DEFAULT_PATH : Path.of(resolvedPath);
            template = rule.fileNameTemplate() != null ? rule.fileNameTemplate() : ArchiveNaming.DEFAULT_NAME_TEMPLATE;
        } else {
            path = ArchiveNaming.DEFAULT_PATH;
            template = ArchiveNaming.DEFAULT_NAME_TEMPLATE;
        }
        String baseName = ArchiveNaming.resolveBaseName(template, tokens, stem);

        Path resolvedDirectory = path;
        String resolvedFileName = ArchiveNaming.uniqueFileName(baseName, extension,
                candidate -> archiveFiles.exists(resolvedDirectory.resolve(candidate)));
        return resolvedDirectory.resolve(resolvedFileName);
    }

    private static List<String> wordsOf(StoredAnalysis analysis) {
        if (analysis.extractedText() == null) {
            return List.of();
        }
        return analysis.extractedText().words().stream().map(Word::normalized).toList();
    }
}
