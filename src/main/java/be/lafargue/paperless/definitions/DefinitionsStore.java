package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Tag;
import be.lafargue.paperless.core.definitions.Type;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public interface DefinitionsStore {

    Definitions current();

    /**
     * Crée ou remplace un type. {@code id} vide/nul crée un type (identifiant généré à partir du
     * nom, rejeté s'il existe déjà) ; {@code id} renseigné remplace le type existant portant cet
     * identifiant (erreur s'il n'existe pas).
     */
    Type saveType(String id, String name, String description, List<String> keywords, MatchMode mode,
                  List<String> requestedCategoryIds, String fileNameTemplate,
                  List<String> preferredDateLabels, boolean active) throws IOException;

    /** Même sémantique upsert que {@link #saveType}, pour une règle. */
    Rule saveRule(String id, String name, String description, List<String> typeIds,
                  List<String> additionalCategoryIds, String path, String fileNameTemplate,
                  List<String> preferredDateLabels, boolean active) throws IOException;

    /** Même sémantique upsert que {@link #saveType}, pour une catégorie de tag. */
    Category saveCategory(String id, String name, String description, String color, boolean active)
            throws IOException;

    /** Même sémantique upsert que {@link #saveType}, pour un tag. */
    Tag saveTag(String id, String name, String description, String categoryId, List<String> searchValues,
                MatchMode mode, boolean active) throws IOException;

    /** Supprime un type (et ses statistiques d'utilisation). Erreur si l'id n'existe pas. */
    void deleteType(String id) throws IOException;

    /** Supprime une règle (et ses statistiques d'utilisation). Erreur si l'id n'existe pas. */
    void deleteRule(String id) throws IOException;

    /** Supprime une catégorie (et ses statistiques d'utilisation). Erreur si l'id n'existe pas. */
    void deleteCategory(String id) throws IOException;

    /** Supprime un tag (et ses statistiques d'utilisation). Erreur si l'id n'existe pas. */
    void deleteTag(String id) throws IOException;

    /**
     * Dernière erreur de rechargement d'un fichier de définitions modifié à la main, par fichier
     * (ex. {@code "types.yaml"}) — chaque fichier reste indépendant, un fichier cassé n'en cache
     * pas un autre resté valide.
     */
    Map<String, String> lastReloadErrors();

    /**
     * Remplace entièrement les types, catégories, tags et règles (presets, tranche 17) : validé
     * comme un tout avant d'écrire quoi que ce soit — chaque type et chaque règle contre cet
     * ensemble lui-même, pas contre l'existant qui est en train d'être remplacé.
     */
    void replaceAll(List<Type> types, List<Category> categories, List<Tag> tags, List<Rule> rules)
            throws IOException;
}
