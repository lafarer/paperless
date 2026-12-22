package be.lafargue.paperless.web;

import be.lafargue.paperless.core.document.DocumentFormat;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.core.document.UnsupportedFormat;
import be.lafargue.paperless.inbox.InboxDocument;

public record InboxDocumentView(
        String documentId,
        String fileName,
        String subfolder,
        boolean supported,
        String unsupportedReason,
        boolean pdf) {

    public static InboxDocumentView of(InboxDocument document) {
        boolean supported = document.format() instanceof SupportedFormat;
        boolean pdf = document.format() instanceof SupportedFormat supportedFormat
                && supportedFormat.format() == DocumentFormat.PDF;
        String reason = document.format() instanceof UnsupportedFormat unsupported
                ? unsupported.reason()
                : null;

        return new InboxDocumentView(
                DocumentId.encode(document.relativePath()),
                document.fileName(),
                document.subfolder(),
                supported,
                reason,
                pdf);
    }
}
