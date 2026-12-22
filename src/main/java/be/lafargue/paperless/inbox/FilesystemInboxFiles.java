package be.lafargue.paperless.inbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

public class FilesystemInboxFiles implements InboxFiles {

    private static final Logger log = LoggerFactory.getLogger(FilesystemInboxFiles.class);

    private final Path root;
    private final IgnoreMatcher ignoreMatcher;

    public FilesystemInboxFiles(Path root, IgnoreMatcher ignoreMatcher) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        this.ignoreMatcher = ignoreMatcher;
        Files.createDirectories(this.root);
    }

    @Override
    public List<InboxFileSnapshot> list() {
        List<InboxFileSnapshot> snapshots = new ArrayList<>();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(root) && ignoreMatcher.isIgnored(dir.getFileName().toString())) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (!ignoreMatcher.isIgnored(file.getFileName().toString())) {
                        snapshots.add(new InboxFileSnapshot(
                                root.relativize(file),
                                attrs.size(),
                                attrs.lastModifiedTime().toInstant()));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    log.warn("Impossible de lire {} pendant le parcours de l'inbox", file, exc);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedInboxIOException(e);
        }
        return snapshots;
    }

    @Override
    public InputStream openStream(Path relativePath) throws IOException {
        return Files.newInputStream(resolveWithinRoot(relativePath));
    }

    @Override
    public void delete(Path relativePath) throws IOException {
        Path target = resolveWithinRoot(relativePath);
        Files.delete(target);
        deleteEmptyParents(target.getParent());
    }

    private Path resolveWithinRoot(Path relativePath) {
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new PathEscapesInboxException(relativePath);
        }
        return resolved;
    }

    private void deleteEmptyParents(Path directory) throws IOException {
        Path current = directory;
        while (current != null && !current.equals(root) && isEmpty(current)) {
            Files.delete(current);
            current = current.getParent();
        }
    }

    private boolean isEmpty(Path directory) throws IOException {
        try (var entries = Files.list(directory)) {
            return entries.findAny().isEmpty();
        }
    }
}
