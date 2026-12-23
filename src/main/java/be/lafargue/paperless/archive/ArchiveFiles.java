package be.lafargue.paperless.archive;

import java.io.IOException;
import java.nio.file.Path;

public interface ArchiveFiles {

    boolean exists(Path relativePath);

    Path prepareDestination(Path relativePath) throws IOException;
}
