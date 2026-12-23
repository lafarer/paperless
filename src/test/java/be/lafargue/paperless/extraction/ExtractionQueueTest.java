package be.lafargue.paperless.extraction;

import be.lafargue.paperless.config.PaperlessProperties;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ExtractionQueueTest {

    @Test
    void neverExceedsConfiguredConcurrency() throws InterruptedException {
        PaperlessProperties properties = new PaperlessProperties();
        properties.setOcrWorkers(2);
        ExtractionQueue queue = new ExtractionQueue(properties);

        int taskCount = 5;
        AtomicInteger concurrent = new AtomicInteger();
        AtomicInteger maxConcurrent = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(taskCount);

        for (int i = 0; i < taskCount; i++) {
            queue.submit("hash-" + i, () -> {
                int current = concurrent.incrementAndGet();
                maxConcurrent.updateAndGet(max -> Math.max(max, current));
                try {
                    release.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                concurrent.decrementAndGet();
                completed.countDown();
            });
        }

        Thread.sleep(300);
        assertThat(maxConcurrent.get()).isEqualTo(2);

        release.countDown();
        assertThat(completed.await(2, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void deduplicatesByContentHashWhileInFlight() throws InterruptedException {
        PaperlessProperties properties = new PaperlessProperties();
        ExtractionQueue queue = new ExtractionQueue(properties);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger runs = new AtomicInteger();

        boolean first = queue.submit("same-hash", () -> {
            runs.incrementAndGet();
            try {
                release.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread.sleep(50);
        boolean second = queue.submit("same-hash", runs::incrementAndGet);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(queue.isProcessing("same-hash")).isTrue();

        release.countDown();
        Thread.sleep(50);
        assertThat(runs.get()).isEqualTo(1);
    }

    @Test
    void sameHashCanBeSubmittedAgainOncePreviousRunCompleted() throws InterruptedException {
        PaperlessProperties properties = new PaperlessProperties();
        ExtractionQueue queue = new ExtractionQueue(properties);
        CountDownLatch firstDone = new CountDownLatch(1);

        queue.submit("hash", firstDone::countDown);
        assertThat(firstDone.await(2, TimeUnit.SECONDS)).isTrue();
        Thread.sleep(50);

        boolean resubmitted = queue.submit("hash", () -> { });
        assertThat(resubmitted).isTrue();
    }
}
