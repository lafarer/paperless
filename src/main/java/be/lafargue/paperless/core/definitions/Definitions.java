package be.lafargue.paperless.core.definitions;

import java.util.List;

/** Instantané immuable de toutes les définitions (analyse §3). */
public record Definitions(List<Type> types, List<Category> categories, List<Tag> tags, List<Rule> rules) {
}
