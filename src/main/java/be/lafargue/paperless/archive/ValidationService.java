package be.lafargue.paperless.archive;

import be.lafargue.paperless.core.naming.ArchiveNaming;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStore;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Action « Valider » (analyse §6.2, §4.2 ; architecture §6.4). Aucune définition (type, règle,
 * tag, date) n'existe encore : le chemin est toujours le repli {@code divers/a-classer/}, et le
 * nom par défaut replie sur le nom de fichier d'origine tant que les trois jetons du modèle sont
 * vides.
 */
@Component
public class ValidationService {

    private final InboxFiles inboxFiles;
    private final ArchiveFiles archiveFiles;
    private final AnalysisStore analysisStore;
    private final ReentrantLock archivingLock = new ReentrantLock();

    public ValidationService(InboxFiles inboxFiles, ArchiveFiles archiveFiles, AnalysisStore analysisStore) {
        this.inboxFiles = inboxFiles;
        this.archiveFiles = archiveFiles;
        this.analysisStore = analysisStore;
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

        String baseName = ArchiveNaming.resolveBaseName(null, null, null, stem);
        String resolvedFileName = ArchiveNaming.uniqueFileName(baseName, extension,
                candidate -> archiveFiles.exists(ArchiveNaming.DEFAULT_PATH.resolve(candidate)));
        return ArchiveNaming.DEFAULT_PATH.resolve(resolvedFileName);
    }
}
