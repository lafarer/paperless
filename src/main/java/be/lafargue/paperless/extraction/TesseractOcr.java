package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.text.Word;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class TesseractOcr {

    private final TesseractProcessLauncher launcher;
    private final TesseractAvailabilityChecker availabilityChecker;
    private final PaperlessProperties properties;

    public TesseractOcr(TesseractProcessLauncher launcher, TesseractAvailabilityChecker availabilityChecker,
                         PaperlessProperties properties) {
        this.launcher = launcher;
        this.availabilityChecker = availabilityChecker;
        this.properties = properties;
    }

    List<Word> run(BufferedImage image) {
        if (!availabilityChecker.isAvailable()) {
            throw new TesseractUnavailableException(describeUnavailability());
        }

        Path tempImage;
        try {
            tempImage = Files.createTempFile("paperless-ocr-", ".png");
            ImageIO.write(image, "png", tempImage.toFile());
        } catch (IOException e) {
            throw new ExtractionFailedException("Impossible d'écrire l'image temporaire pour l'OCR", e);
        }
        try {
            return runTesseractOn(tempImage, image.getWidth(), image.getHeight());
        } finally {
            try {
                Files.deleteIfExists(tempImage);
            } catch (IOException ignored) {
                // Fichier temporaire, non bloquant s'il ne peut pas être nettoyé immédiatement.
            }
        }
    }

    private List<Word> runTesseractOn(Path tempImage, int imageWidth, int imageHeight) {
        List<String> command = List.of(
                properties.getTesseractCommand(), tempImage.toString(), "stdout",
                "-l", properties.getTesseractLanguages(), "tsv");
        Process process;
        try {
            process = launcher.launch(command);
        } catch (IOException e) {
            availabilityChecker.triggerImmediateRecheckIfNeeded();
            throw new TesseractUnavailableException("Impossible de lancer Tesseract : " + e.getMessage());
        }

        ProcessOutput.Streams streams = ProcessOutput.startDraining(process);
        boolean exited;
        try {
            exited = process.waitFor(properties.getOcrTimeout().toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new ExtractionFailedException("OCR interrompu", e);
        }
        if (!exited) {
            process.destroyForcibly();
            throw new TesseractTimeoutException(
                    "L'OCR a dépassé le délai de " + properties.getOcrTimeout().toSeconds() + "s");
        }

        String tsv;
        try {
            tsv = streams.joinAndGetStdout();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExtractionFailedException("OCR interrompu pendant la lecture du résultat", e);
        }
        return TesseractTsvParser.parse(tsv, imageWidth, imageHeight);
    }

    private String describeUnavailability() {
        TesseractStatus status = availabilityChecker.currentStatus();
        if (!status.missingLanguages().isEmpty()) {
            return "Langues manquantes : " + String.join(", ", status.missingLanguages());
        }
        return status.errorMessage() != null ? status.errorMessage() : "Tesseract indisponible.";
    }
}
