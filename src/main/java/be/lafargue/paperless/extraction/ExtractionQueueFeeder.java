package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxScanListener;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * À chaque scan de l'inbox, met en file les documents dont l'extraction n'est pas terminée. Un
 * document en erreur n'est jamais retenté automatiquement (seulement via « Ré-analyser ») ; un
 * document sans analyse (ou pas encore traité, y compris si Tesseract est indisponible) est
 * retenté à chaque scan.
 */
@Component
public class ExtractionQueueFeeder implements InboxScanListener {

    private final ExtractionQueue queue;
    private final ExtractionTask task;
    private final AnalysisStore analysisStore;
    private final ExtractionProgressBroadcaster broadcaster;

    public ExtractionQueueFeeder(ExtractionQueue queue, ExtractionTask task, AnalysisStore analysisStore,
                                  ExtractionProgressBroadcaster broadcaster) {
        this.queue = queue;
        this.task = task;
        this.analysisStore = analysisStore;
        this.broadcaster = broadcaster;
    }

    @Override
    public void onScanCompleted(List<InboxDocument> documents) {
        documents.stream()
                .filter(document -> document.format() instanceof SupportedFormat)
                .filter(this::needsExtraction)
                .forEach(document -> queue.submit(document.contentHash(), () -> task.run(document)));
        broadcaster.notifyChanged();
    }

    private boolean needsExtraction(InboxDocument document) {
        return analysisStore.find(document.contentHash())
                .map(analysis -> analysis.status() != AnalysisStatus.EXTRACTED
                        && analysis.status() != AnalysisStatus.ERROR)
                .orElse(true);
    }
}
