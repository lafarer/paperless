package be.lafargue.paperless.core.naming;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.detection.TagChoice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Jetons de nommage dérivés des catégories résolues (analyse §4.3). Le nom du jeton est le nom de
 * la catégorie slugifié, pas son identifiant stable — seule exception à la convention générale des
 * identifiants, explicitement voulue par l'analyse pour que ces jetons restent lisibles dans les
 * modèles de chemin/nom (ex. {@code {vehicule}}).
 */
public final class CategoryTokens {

    private CategoryTokens() {
    }

    public static Map<String, String> tokensFor(List<Category> categories, List<Tag> allTags,
                                                  Map<String, TagChoice> effectiveChoices) {
        Map<String, String> tokens = new HashMap<>();
        for (Category category : categories) {
            TagChoice choice = effectiveChoices.get(category.id());
            if (choice == null || !choice.isPresent()) {
                continue;
            }
            String value = choice.freeText() != null ? choice.freeText() : tagName(choice.tagId(), allTags);
            if (value != null) {
                tokens.put(Slugifier.slugify(category.name()), value);
            }
        }
        return tokens;
    }

    private static String tagName(String tagId, List<Tag> allTags) {
        return allTags.stream().filter(tag -> tag.id().equals(tagId)).findFirst().map(Tag::name).orElse(null);
    }
}
