package be.lafargue.paperless.inbox;

import be.lafargue.paperless.core.document.FormatDetector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    private static final Logger log = LoggerFactory.getLogger(InboxScanner.class);

    private final InboxFiles inboxFiles;
    private final StabilityTracker stabilityTracker;
    private final List<InboxScanListener> listeners;
    private final AtomicReference<List<InboxDocument>> current = new AtomicReference<>(List.of());
    private Map<Path, FingerprintEntry> fingerprintCache = new HashMap<>();

    public InboxScanner(InboxFiles inboxFiles, StabilityTracker stabilityTracker) {
        this(inboxFiles, stabilityTracker, List.of());
    }

    public InboxScanner(InboxFiles inboxFiles, StabilityTracker stabilityTracker, List<InboxScanListener> listeners) {
        this.inboxFiles = inboxFiles;
        this.stabilityTracker = stabilityTracker;
        this.listeners = listeners;
    }

    public void scan(Instant now) {
        List<InboxFileSnapshot> files = inboxFiles.list();
        Set<Path> stablePaths = stabilityTracker.reconcile(files, now);

        Map<Path, FingerprintEntry> nextCache = new HashMap<>();
        List<InboxDocument> documents = files.stream()
                .filter(file -> stablePaths.contains(file.relativePath()))
                .map(file -> toDocument(file, nextCache))
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(document -> document.relativePath().toString()))
                .toList();
        fingerprintCache = nextCache;

        current.set(documents);
        listeners.forEach(listener -> listener.onScanCompleted(documents));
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

    private InboxDocument toDocument(InboxFileSnapshot file, Map<Path, FingerprintEntry> nextCache) {
        String hash = fingerprint(file, nextCache);
        if (hash == null) {
            return null;
        }
        return new InboxDocument(
                file.relativePath(),
                FormatDetector.detect(file.relativePath().getFileName().toString()),
                hash);
    }

    private String fingerprint(InboxFileSnapshot file, Map<Path, FingerprintEntry> nextCache) {
        FingerprintEntry cached = fingerprintCache.get(file.relativePath());
        if (cached != null && cached.matches(file)) {
            nextCache.put(file.relativePath(), cached);
            return cached.sha256();
        }
        try {
            String sha256 = Sha256.of(inboxFiles.openStream(file.relativePath()));
            nextCache.put(file.relativePath(), new FingerprintEntry(file.size(), file.lastModifiedTime(), sha256));
            return sha256;
        } catch (IOException e) {
            log.warn("Impossible de calculer l'empreinte de {}, ignoré pour ce scan", file.relativePath(), e);
            return null;
        }
    }

    private record FingerprintEntry(long size, Instant lastModifiedTime, String sha256) {
        boolean matches(InboxFileSnapshot file) {
            return size == file.size() && lastModifiedTime.equals(file.lastModifiedTime());
        }
    }
}
