package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;

import java.util.List;

/** Forme à plat du tag dans {@code tags.yaml} (§9.3), distincte du modèle {@code Tag} du cœur. */
record TagRecord(String id, String name, String description, String categoryId, List<String> searchValues,
                  MatchMode mode, boolean active) {

    Tag toTag() {
        return new Tag(id, name, description, categoryId, new KeywordMatch(searchValues, mode), active);
    }

    static TagRecord from(Tag tag) {
        return new TagRecord(tag.id(), tag.name(), tag.description(), tag.categoryId(),
                tag.searchValues().keywords(), tag.searchValues().mode(), tag.active());
    }
}
