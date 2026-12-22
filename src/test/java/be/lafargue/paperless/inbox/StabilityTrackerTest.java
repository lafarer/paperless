package be.lafargue.paperless.inbox;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StabilityTrackerTest {

    private static final Duration STABLE_DELAY = Duration.ofSeconds(5);
    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final StabilityTracker tracker = new StabilityTracker(STABLE_DELAY);

    @Test
    void newFileIsNeverStableOnFirstTick() {
        var stable = tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0);

        assertThat(stable).isEmpty();
    }

    @Test
    void fileBecomesStableOnceDelayHasElapsedUnchanged() {
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0);

        var beforeDelay = tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0.plusSeconds(4));
        var atDelay = tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0.plusSeconds(5));

        assertThat(beforeDelay).isEmpty();
        assertThat(atDelay).containsExactly(Path.of("a.pdf"));
    }

    @Test
    void sizeChangeResetsStability() {
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0);
        tracker.reconcile(List.of(snapshot("a.pdf", 200, T0)), T0.plusSeconds(5));

        var stable = tracker.reconcile(List.of(snapshot("a.pdf", 200, T0)), T0.plusSeconds(6));

        assertThat(stable).isEmpty();
    }

    @Test
    void modificationTimeChangeAloneResetsStabilityEvenWithSameSize() {
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0);
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0.plusSeconds(1))), T0.plusSeconds(5));

        var stable = tracker.reconcile(List.of(snapshot("a.pdf", 100, T0.plusSeconds(1))), T0.plusSeconds(6));

        assertThat(stable).isEmpty();
    }

    @Test
    void disappearedFileIsForgotten() {
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0)), T0);

        var stable = tracker.reconcile(List.of(), T0.plusSeconds(10));

        assertThat(stable).isEmpty();
    }

    @Test
    void twoFilesAreTrackedIndependently() {
        tracker.reconcile(List.of(snapshot("a.pdf", 100, T0), snapshot("b.pdf", 50, T0)), T0);
        // b.pdf changes at +3s, a.pdf stays untouched
        var stable = tracker.reconcile(
                List.of(snapshot("a.pdf", 100, T0), snapshot("b.pdf", 999, T0.plusSeconds(3))),
                T0.plusSeconds(5));

        assertThat(stable).containsExactly(Path.of("a.pdf"));
    }

    private static InboxFileSnapshot snapshot(String name, long size, Instant lastModifiedTime) {
        return new InboxFileSnapshot(Path.of(name), size, lastModifiedTime);
    }
}
