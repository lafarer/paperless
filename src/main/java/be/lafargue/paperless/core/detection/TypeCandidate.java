package be.lafargue.paperless.core.detection;

import be.lafargue.paperless.core.definitions.Type;

import java.util.List;

public record TypeCandidate(Type type, List<String> matchedKeywords) {
}
