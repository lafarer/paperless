package be.lafargue.paperless.archive;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class FilesystemArchiveFiles implements ArchiveFiles {

    private final Path root;

    public FilesystemArchiveFiles(Path root) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        Files.createDirectories(this.root);
    }

    @Override
    public boolean exists(Path relativePath) {
        return Files.exists(resolveWithinRoot(relativePath));
    }

    @Override
    public Path prepareDestination(Path relativePath) throws IOException {
        Path resolved = resolveWithinRoot(relativePath);
        Files.createDirectories(resolved.getParent());
        return resolved;
    }

    private Path resolveWithinRoot(Path relativePath) {
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new PathEscapesArchiveException(relativePath);
        }
        return resolved;
    }
}
