package be.lafargue.paperless.inbox;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Suit, d'un appel à l'autre, depuis combien de temps chaque fichier n'a plus changé.
 * {@code now} est toujours fourni par l'appelant : cette classe ne lit jamais l'horloge système.
 */
public final class StabilityTracker {

    private final Duration stableDelay;
    private Map<Path, TrackedState> tracked = new HashMap<>();

    public StabilityTracker(Duration stableDelay) {
        this.stableDelay = stableDelay;
    }

    public Set<Path> reconcile(List<InboxFileSnapshot> currentFiles, Instant now) {
        Map<Path, TrackedState> next = new HashMap<>();
        Set<Path> stable = new HashSet<>();

        for (InboxFileSnapshot file : currentFiles) {
            TrackedState previous = tracked.get(file.relativePath());
            Instant unchangedSince = (previous != null && previous.matches(file)) ? previous.unchangedSince() : now;
            next.put(file.relativePath(), new TrackedState(file.size(), file.lastModifiedTime(), unchangedSince));

            if (!now.isBefore(unchangedSince.plus(stableDelay))) {
                stable.add(file.relativePath());
            }
        }

        tracked = next;
        return stable;
    }

    private record TrackedState(long size, Instant lastModifiedTime, Instant unchangedSince) {
        boolean matches(InboxFileSnapshot file) {
            return size == file.size() && lastModifiedTime.equals(file.lastModifiedTime());
        }
    }
}
