package be.lafargue.paperless.extraction;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.text.ExtractedText;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;
import be.lafargue.paperless.storage.StoredAnalysis;
import be.lafargue.paperless.storage.UserChoices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Instant;

@Component
public class ExtractionTask {

    private static final Logger log = LoggerFactory.getLogger(ExtractionTask.class);
    private static final int FORMAT_VERSION = 1;

    private final InboxFiles inboxFiles;
    private final TextExtractor textExtractor;
    private final AnalysisStore analysisStore;
    private final ExtractionProgressBroadcaster broadcaster;

    public ExtractionTask(InboxFiles inboxFiles, TextExtractor textExtractor, AnalysisStore analysisStore,
                           ExtractionProgressBroadcaster broadcaster) {
        this.inboxFiles = inboxFiles;
        this.textExtractor = textExtractor;
        this.analysisStore = analysisStore;
        this.broadcaster = broadcaster;
    }

    public void run(InboxDocument document) {
        try {
            DocumentFormat format = ((SupportedFormat) document.format()).format();
            ExtractedText extracted;
            try (InputStream content = inboxFiles.openStream(document.relativePath())) {
                extracted = textExtractor.extract(content, format);
            }
            analysisStore.save(new StoredAnalysis(
                    FORMAT_VERSION,
                    document.relativePath().toString(),
                    document.contentHash(),
                    AnalysisStatus.EXTRACTED,
                    extracted,
                    Instant.now(),
                    null,
                    UserChoices.empty()));
        } catch (TesseractUnavailableException e) {
            log.debug("Tesseract indisponible, {} reste en attente : {}", document.relativePath(), e.getMessage());
        } catch (Exception e) {
            log.warn("Échec d'extraction pour {}", document.relativePath(), e);
            analysisStore.save(new StoredAnalysis(
                    FORMAT_VERSION,
                    document.relativePath().toString(),
                    document.contentHash(),
                    AnalysisStatus.ERROR,
                    null,
                    null,
                    e.getMessage(),
                    UserChoices.empty()));
        } finally {
            broadcaster.notifyChanged();
        }
    }
}
