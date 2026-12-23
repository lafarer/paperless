package be.lafargue.paperless.archive;

import java.nio.file.Path;

public class PathEscapesArchiveException extends RuntimeException {

    public PathEscapesArchiveException(Path relativePath) {
        super("Le chemin sort de l'archive : " + relativePath);
    }
}
