package be.lafargue.paperless.web;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.extraction.ExtractionQueue;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.storage.AnalysisStatus;
import be.lafargue.paperless.storage.AnalysisStore;

public record InboxDocumentView(
        String documentId,
        String fileName,
        String subfolder,
        boolean supported,
        String unsupportedReason,
        boolean pdf,
        String extractionStatus,
        String extractionErrorMessage) {

    public static InboxDocumentView of(InboxDocument document, AnalysisStore analysisStore, ExtractionQueue queue) {
        boolean supported = document.format() instanceof SupportedFormat;
        boolean pdf = document.format() instanceof SupportedFormat supportedFormat
                && supportedFormat.format() == DocumentFormat.PDF;
        String reason = document.format() instanceof UnsupportedFormat unsupported
                ? unsupported.reason()
                : null;

        String extractionStatus = null;
        String extractionErrorMessage = null;
        if (supported) {
            if (queue.isProcessing(document.contentHash())) {
                extractionStatus = "en_cours";
            } else {
                var analysis = analysisStore.find(document.contentHash());
                if (analysis.isEmpty()) {
                    extractionStatus = "en_attente";
                } else if (analysis.get().status() == AnalysisStatus.EXTRACTED) {
                    extractionStatus = "extrait";
                } else if (analysis.get().status() == AnalysisStatus.ERROR) {
                    extractionStatus = "erreur";
                    extractionErrorMessage = analysis.get().errorMessage();
                } else {
                    extractionStatus = "en_attente";
                }
            }
        }

        return new InboxDocumentView(
                DocumentId.encode(document.relativePath()),
                document.fileName(),
                document.subfolder(),
                supported,
                reason,
                pdf,
                extractionStatus,
                extractionErrorMessage);
    }
}
