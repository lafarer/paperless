package be.lafargue.paperless.core.document;

public sealed interface FormatDetection permits SupportedFormat, UnsupportedFormat {
}
