package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Vérifie que Tesseract répond et que les langues requises sont installées. Optimiste
 * ({@link TesseractStatus#optimistic()}) tant que la première vérification n'a pas eu lieu, pour
 * qu'une installation saine n'affiche jamais de bandeau "indisponible" au tout premier démarrage.
 */
@Component
public class TesseractAvailabilityChecker {

    private static final Logger log = LoggerFactory.getLogger(TesseractAvailabilityChecker.class);
    private static final Duration CHECK_PROCESS_TIMEOUT = Duration.ofSeconds(10);

    private final TesseractProcessLauncher launcher;
    private final PaperlessProperties properties;
    private final TaskScheduler taskScheduler;
    private volatile TesseractStatus status = TesseractStatus.optimistic();

    public TesseractAvailabilityChecker(TesseractProcessLauncher launcher, PaperlessProperties properties,
                                         TaskScheduler taskScheduler) {
        this.launcher = launcher;
        this.properties = properties;
        this.taskScheduler = taskScheduler;
    }

    @PostConstruct
    void start() {
        check();
        taskScheduler.scheduleWithFixedDelay(this::check, properties.getTesseractCheckDelay());
    }

    public TesseractStatus currentStatus() {
        return status;
    }

    public TesseractStatus recheckNow() {
        check();
        return status;
    }

    public boolean isAvailable() {
        return status.available();
    }

    void triggerImmediateRecheckIfNeeded() {
        if (status.available()) {
            taskScheduler.schedule(this::check, Instant.now());
        }
    }

    void check() {
        try {
            Process process = launcher.launch(List.of(properties.getTesseractCommand(), "--list-langs"));
            ProcessOutput.Streams streams = ProcessOutput.startDraining(process);
            boolean exited = process.waitFor(CHECK_PROCESS_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            String stdout = streams.joinAndGetStdout();
            if (!exited) {
                process.destroyForcibly();
                status = new TesseractStatus(false, List.of(), "Tesseract ne répond pas.");
                return;
            }
            status = computeStatus(stdout);
        } catch (IOException e) {
            status = new TesseractStatus(false, List.of(), "Tesseract introuvable : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Vérification de disponibilité Tesseract interrompue", e);
        }
    }

    private TesseractStatus computeStatus(String listLangsOutput) {
        List<String> required = List.of(properties.getTesseractLanguages().split("\\+"));
        List<String> missing = required.stream().filter(lang -> !listLangsOutput.contains(lang)).toList();
        if (missing.isEmpty()) {
            return new TesseractStatus(true, List.of(), null);
        }
        return new TesseractStatus(false, missing, null);
    }
}
