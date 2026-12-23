package be.lafargue.paperless.extraction;

import java.io.IOException;
import java.util.List;

/**
 * Façade autour de {@link ProcessBuilder}, substituable en test (pas de dépendance à un vrai
 * binaire Tesseract installé).
 */
public interface TesseractProcessLauncher {

    Process launch(List<String> command) throws IOException;
}
