package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;

import java.util.List;

/**
 * Le contenu d'un preset (tranche 17) : types, catégories, tags et règles — jamais les
 * statistiques d'utilisation, propres au foyer et sans rapport avec un jeu de définitions
 * partageable.
 */
public record PresetContent(List<Type> types, List<Category> categories, List<Tag> tags, List<Rule> rules) {

    public static PresetContent from(Definitions definitions) {
        return new PresetContent(definitions.types(), definitions.categories(), definitions.tags(),
                definitions.rules());
    }

    public static PresetContent withoutTags(Definitions definitions) {
        return new PresetContent(definitions.types(), definitions.categories(), List.of(), definitions.rules());
    }
}
