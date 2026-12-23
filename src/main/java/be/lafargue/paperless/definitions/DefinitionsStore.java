package be.lafargue.paperless.definitions;

import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public interface DefinitionsStore {

    Definitions current();

    /**
     * Crée ou remplace un type. {@code id} vide/nul crée un type (identifiant généré à partir du
     * nom, rejeté s'il existe déjà) ; {@code id} renseigné remplace le type existant portant cet
     * identifiant (erreur s'il n'existe pas).
     */
    Type save(String id, String name, String description, List<String> keywords, MatchMode mode, boolean active)
            throws IOException;

    /** Dernière erreur de rechargement d'un fichier de définitions modifié à la main, si présente. */
    Optional<String> lastReloadError();
}
