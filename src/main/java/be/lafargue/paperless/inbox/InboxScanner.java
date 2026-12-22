package be.lafargue.paperless.inbox;

import be.lafargue.paperless.core.document.FormatDetector;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Assemble la lecture du disque ({@link InboxFiles}), la décision de stabilité
 * ({@link StabilityTracker}) et la détection de format, pour produire la liste des documents
 * affichés à l'écran. Le scan est déclenché périodiquement (voir {@link InboxScanScheduler}),
 * jamais depuis une requête HTTP : {@link #currentDocuments()} ne fait que lire le dernier
 * résultat en mémoire.
 */
public class InboxScanner {

    private final InboxFiles inboxFiles;
    private final StabilityTracker stabilityTracker;
    private final AtomicReference<List<InboxDocument>> current = new AtomicReference<>(List.of());

    public InboxScanner(InboxFiles inboxFiles, StabilityTracker stabilityTracker) {
        this.inboxFiles = inboxFiles;
        this.stabilityTracker = stabilityTracker;
    }

    public void scan(Instant now) {
        List<InboxFileSnapshot> files = inboxFiles.list();
        Set<Path> stablePaths = stabilityTracker.reconcile(files, now);

        List<InboxDocument> documents = files.stream()
                .filter(file -> stablePaths.contains(file.relativePath()))
                .map(file -> new InboxDocument(
                        file.relativePath(),
                        FormatDetector.detect(file.relativePath().getFileName().toString())))
                .sorted(Comparator.comparing(document -> document.relativePath().toString()))
                .toList();

        current.set(documents);
    }

    public void scan() {
        scan(Instant.now());
    }

    public List<InboxDocument> currentDocuments() {
        return current.get();
    }

    public Optional<InboxDocument> find(Path relativePath) {
        return currentDocuments().stream()
                .filter(document -> document.relativePath().equals(relativePath))
                .findFirst();
    }
}
