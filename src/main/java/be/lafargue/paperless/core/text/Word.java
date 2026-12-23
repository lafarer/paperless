package be.lafargue.paperless.core.text;

public record Word(String original, String normalized, NormalizedRect rect, double confidence) {
}
