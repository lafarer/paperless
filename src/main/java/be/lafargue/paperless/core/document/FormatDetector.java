package be.lafargue.paperless.core.document;

public final class FormatDetector {

    private static final String HEIC_REASON =
            "Format HEIC non pris en charge. Réglez l'iPhone sur « Le plus compatible », "
                    + "ou utilisez le scanner de documents.";

    private FormatDetector() {
    }

    public static FormatDetection detect(String fileName) {
        String extension = extensionOf(fileName);
        if (extension == null) {
            return new UnsupportedFormat("Aucune extension reconnue : format non pris en charge.");
        }
        return switch (extension) {
            case "pdf" -> new SupportedFormat(DocumentFormat.PDF);
            case "jpg", "jpeg" -> new SupportedFormat(DocumentFormat.JPEG);
            case "png" -> new SupportedFormat(DocumentFormat.PNG);
            case "heic", "heif" -> new UnsupportedFormat(HEIC_REASON);
            default -> new UnsupportedFormat("Format « ." + extension + " » non pris en charge.");
        };
    }

    private static String extensionOf(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        if (lastDot < 0 || lastDot == fileName.length() - 1) {
            return null;
        }
        return fileName.substring(lastDot + 1).toLowerCase(java.util.Locale.ROOT);
    }
}
