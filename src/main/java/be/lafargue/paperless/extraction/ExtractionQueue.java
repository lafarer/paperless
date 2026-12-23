package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * File bornée par un sémaphore, traitée sur des threads virtuels : {@code ocrWorkers} tâches
 * actives au maximum, sans limiter le nombre de threads (bon marché par design).
 */
@Component
public class ExtractionQueue {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Semaphore permits;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public ExtractionQueue(PaperlessProperties properties) {
        this.permits = new Semaphore(properties.getOcrWorkers(), true);
    }

    /**
     * @return faux si {@code contentHash} est déjà en file ou en cours de traitement (déduplication)
     */
    public boolean submit(String contentHash, Runnable task) {
        if (!inFlight.add(contentHash)) {
            return false;
        }
        executor.submit(() -> {
            try {
                permits.acquire();
                try {
                    task.run();
                } finally {
                    permits.release();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                inFlight.remove(contentHash);
            }
        });
        return true;
    }

    public boolean isProcessing(String contentHash) {
        return inFlight.contains(contentHash);
    }

    @PreDestroy
    void shutdown() {
        executor.close();
    }
}
