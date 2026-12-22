package be.lafargue.paperless.inbox;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.List;

public final class IgnoreMatcher {

    private final List<PathMatcher> matchers;

    public IgnoreMatcher(List<String> patterns) {
        this.matchers = patterns.stream()
                .map(String::trim)
                .filter(pattern -> !pattern.isEmpty())
                .map(pattern -> FileSystems.getDefault().getPathMatcher("glob:" + pattern))
                .toList();
    }

    public boolean isIgnored(String segmentName) {
        Path segment = Path.of(segmentName);
        return matchers.stream().anyMatch(matcher -> matcher.matches(segment));
    }
}
