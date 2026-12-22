package be.lafargue.paperless.core.document;

public record UnsupportedFormat(String reason) implements FormatDetection {
}
