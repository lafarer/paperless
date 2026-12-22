package be.lafargue.paperless.inbox;

import java.nio.file.Path;
import java.time.Instant;

public record InboxFileSnapshot(Path relativePath, long size, Instant lastModifiedTime) {
}
