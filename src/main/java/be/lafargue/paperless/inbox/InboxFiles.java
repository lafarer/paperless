package be.lafargue.paperless.inbox;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;

public interface InboxFiles {

    List<InboxFileSnapshot> list();

    InputStream openStream(Path relativePath) throws IOException;

    void delete(Path relativePath) throws IOException;

    void moveTo(Path relativePath, Path destination) throws IOException;

    boolean exists(Path relativePath);

    /** Crée les dossiers parents si besoin et renvoie le chemin absolu résolu (annulation d'un archivage, tranche 13). */
    Path prepareDestination(Path relativePath) throws IOException;
}
