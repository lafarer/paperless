package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pousse l'avancement global (« 312 sur 450 analysés ») à tous les clients connectés. Un
 * document en erreur compte comme analysé (progression du pipeline, pas taux de réussite) — le
 * statut détaillé par document reste visible séparément dans la liste.
 *
 * <p>N'implémente volontairement pas {@code InboxScanListener} : {@link InboxScanner} dépend de
 * la liste des listeners, et ce bean dépend lui-même de {@code InboxScanner} — en être un aussi
 * créerait un cycle de beans. C'est {@link ExtractionQueueFeeder} et {@link ExtractionTask} qui
 * appellent {@link #notifyChanged()}.
 *
 * <p>{@code InboxScanner} reste une dépendance directe (pour le décompte initial envoyé à
 * {@link #subscribe()}) : {@code @Lazy} injecte un proxy plutôt que l'instance, pour que Spring
 * n'ait pas besoin de construire {@code InboxScanner} (et donc toute la liste de ses listeners,
 * qui remonte jusqu'à ce bean) avant de pouvoir construire ce bean lui-même — cycle légitime,
 * pas une erreur de conception.
 */
@Component
public class ExtractionProgressBroadcaster {

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final InboxScanner scanner;
    private final AnalysisStore analysisStore;

    public ExtractionProgressBroadcaster(@Lazy InboxScanner scanner, AnalysisStore analysisStore) {
        this.scanner = scanner;
        this.analysisStore = analysisStore;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        send(emitter);
        return emitter;
    }

    public void notifyChanged() {
        emitters.forEach(this::send);
    }

    private void send(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().data(computeMessage()));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
    }

    String computeMessage() {
        List<InboxDocument> documents = scanner.currentDocuments().stream()
                .filter(document -> document.format() instanceof SupportedFormat)
                .toList();
        long done = documents.stream().filter(this::isProcessed).count();
        return done + " sur " + documents.size() + " analysés";
    }

    private boolean isProcessed(InboxDocument document) {
        return analysisStore.find(document.contentHash())
                .map(analysis -> analysis.status() == AnalysisStatus.EXTRACTED
                        || analysis.status() == AnalysisStatus.ERROR)
                .orElse(false);
    }
}
