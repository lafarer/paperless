package be.lafargue.paperless.archive;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

public interface ArchiveFiles {

    boolean exists(Path relativePath);

    Path prepareDestination(Path relativePath) throws IOException;

    InputStream openStream(Path relativePath) throws IOException;

    /** Sort un fichier de l'archive vers un chemin absolu arbitraire (annulation, tranche 13). */
    void moveTo(Path relativePath, Path destination) throws IOException;
}
