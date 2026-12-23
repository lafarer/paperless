package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Tag;

import java.util.List;

public record TagCandidate(Tag tag, List<String> matchedKeywords) {
}
