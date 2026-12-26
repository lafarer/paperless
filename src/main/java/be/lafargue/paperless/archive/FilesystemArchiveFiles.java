package be.lafargue.paperless.archive;

import be.lafargue.paperless.inbox.Sha256;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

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

    @Override
    public InputStream openStream(Path relativePath) throws IOException {
        return Files.newInputStream(resolveWithinRoot(relativePath));
    }

    @Override
    public void moveTo(Path relativePath, Path destination) throws IOException {
        Path source = resolveWithinRoot(relativePath);
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            copyAndVerify(source, destination);
            Files.delete(source);
        }
        deleteEmptyParents(source.getParent());
    }

    /**
     * Repli pour un déplacement entre deux systèmes de fichiers différents (pas de déplacement
     * atomique possible) : copie, puis vérification de la taille et de l'empreinte avant de
     * considérer la copie fiable. Une copie partielle ou corrompue est supprimée sans toucher à
     * la source (même logique que {@code FilesystemInboxFiles.copyAndVerify}).
     */
    private void copyAndVerify(Path source, Path destination) throws IOException {
        try {
            Files.copy(source, destination);
            if (Files.size(source) != Files.size(destination) || !hashOf(source).equals(hashOf(destination))) {
                throw new IOException("Copie corrompue vers " + destination);
            }
        } catch (IOException e) {
            Files.deleteIfExists(destination);
            throw e;
        }
    }

    private String hashOf(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return Sha256.of(in);
        }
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

    private Path resolveWithinRoot(Path relativePath) {
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new PathEscapesArchiveException(relativePath);
        }
        return resolved;
    }
}
