package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;

import java.util.List;

/** Forme à plat du type dans {@code types.yaml} (§9.3), distincte du modèle {@code Type} du cœur. */
record TypeRecord(String id, String name, String description, List<String> keywords, MatchMode mode,
                   List<String> requestedCategoryIds, String fileNameTemplate,
                   List<String> preferredDateLabels, boolean active) {

    Type toType() {
        return new Type(id, name, description, new KeywordMatch(keywords, mode), requestedCategoryIds,
                fileNameTemplate, preferredDateLabels, active);
    }

    static TypeRecord from(Type type) {
        return new TypeRecord(type.id(), type.name(), type.description(),
                type.keywords().keywords(), type.keywords().mode(), type.requestedCategoryIds(),
                type.fileNameTemplate(), type.preferredDateLabels(), type.active());
    }
}
