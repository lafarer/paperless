package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TesseractAvailabilityCheckerTest {

    private final PaperlessProperties properties = new PaperlessProperties();
    private final TaskScheduler taskScheduler = mock(TaskScheduler.class);

    @Test
    void isOptimisticBeforeFirstCheck() {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                command -> { throw new IOException("jamais appelé avant check()"); }, properties, taskScheduler);

        assertThat(checker.isAvailable()).isTrue();
    }

    @Test
    void becomesAvailableWhenAllLanguagesArePresent() throws IOException, InterruptedException {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                fakeLauncher("List of available languages (3):\nfra\nnld\neng\n"), properties, taskScheduler);

        checker.check();

        assertThat(checker.isAvailable()).isTrue();
        assertThat(checker.currentStatus().missingLanguages()).isEmpty();
    }

    @Test
    void becomesUnavailableWhenALanguageIsMissing() throws IOException, InterruptedException {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                fakeLauncher("List of available languages (2):\nfra\neng\n"), properties, taskScheduler);

        checker.check();

        assertThat(checker.isAvailable()).isFalse();
        assertThat(checker.currentStatus().missingLanguages()).containsExactly("nld");
    }

    @Test
    void becomesUnavailableWhenBinaryCannotBeLaunched() {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                command -> { throw new IOException("introuvable"); }, properties, taskScheduler);

        checker.check();

        assertThat(checker.isAvailable()).isFalse();
        assertThat(checker.currentStatus().errorMessage()).contains("introuvable");
    }

    @Test
    void immediateRecheckIsScheduledOnlyWhenCurrentlyAvailable() throws IOException, InterruptedException {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                fakeLauncher("fra\nnld\neng\n"), properties, taskScheduler);
        checker.check();
        assertThat(checker.isAvailable()).isTrue();

        checker.triggerImmediateRecheckIfNeeded();
        verify(taskScheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void immediateRecheckIsSkippedWhenAlreadyUnavailable() throws IOException {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                command -> { throw new IOException("introuvable"); }, properties, taskScheduler);
        checker.check();
        assertThat(checker.isAvailable()).isFalse();

        checker.triggerImmediateRecheckIfNeeded();
        verify(taskScheduler, never()).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void recheckNowRunsCheckSynchronouslyAndReturnsUpdatedStatus() throws IOException, InterruptedException {
        TesseractAvailabilityChecker checker = new TesseractAvailabilityChecker(
                fakeLauncher("fra\nnld\neng\n"), properties, taskScheduler);

        TesseractStatus status = checker.recheckNow();

        assertThat(status.available()).isTrue();
        assertThat(checker.currentStatus()).isEqualTo(status);
    }

    private TesseractProcessLauncher fakeLauncher(String listLangsOutput) throws IOException, InterruptedException {
        Process process = mock(Process.class);
        when(process.getInputStream())
                .thenReturn(new ByteArrayInputStream(listLangsOutput.getBytes(StandardCharsets.UTF_8)));
        when(process.getErrorStream()).thenReturn(InputStream.nullInputStream());
        when(process.waitFor(anyLong(), any(TimeUnit.class))).thenReturn(true);
        return command -> process;
    }
}
