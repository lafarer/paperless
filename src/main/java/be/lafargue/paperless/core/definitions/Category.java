package be.lafargue.paperless.core.definitions;

/** Une catégorie de tag (analyse §3.2). */
public record Category(String id, String name, String description, String color, boolean active) {
}
