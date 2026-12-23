package be.lafargue.paperless.inbox;

import be.lafargue.paperless.core.document.FormatDetection;

import java.nio.file.Path;

public record InboxDocument(Path relativePath, FormatDetection format, String contentHash) {

    public String fileName() {
        return relativePath.getFileName().toString();
    }

    public String subfolder() {
        Path parent = relativePath.getParent();
        return parent == null ? null : parent.toString();
    }
}
