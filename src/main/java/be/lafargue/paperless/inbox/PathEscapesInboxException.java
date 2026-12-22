package be.lafargue.paperless.inbox;

import java.nio.file.Path;

public class PathEscapesInboxException extends RuntimeException {

    public PathEscapesInboxException(Path relativePath) {
        super("Le chemin sort de l'inbox : " + relativePath);
    }
}
