package be.lafargue.paperless.definitions;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Presets de configuration (tranche 17) : jeux de types/catégories/tags/règles nommés, prêts à
 * être appliqués. Deux origines : intégrés (livrés avec l'application, classpath, lecture seule)
 * et personnels (sauvegardés ou importés, {@code PAPERLESS_DATA/presets/}).
 */
public interface PresetStore {

    /** Intégrés puis personnels, triés par nom dans chaque groupe. */
    List<PresetSummary> list();

    PresetContent read(String id) throws IOException;

    /**
     * Sauvegarde {@code content} comme nouveau preset personnel. {@code id} dérivé du nom
     * (slugifié), suffixe {@code _2}, {@code _3}... si déjà pris (par un preset intégré ou
     * personnel).
     */
    PresetSummary save(String name, String description, PresetContent content) throws IOException;

    /**
     * Remplace le contenu (types/catégories/tags/règles) d'un preset personnel existant, sous le
     * même id, nom et description — plus rapide que de le supprimer puis d'en resauvegarder un du
     * même nom. Erreur si {@code id} est un preset intégré ou n'existe pas.
     */
    PresetSummary overwrite(String id, PresetContent content) throws IOException;

    /** Erreur si {@code id} est un preset intégré. */
    void delete(String id) throws IOException;

    /** {@code manifest.yaml} + {@code types.yaml} + {@code categories.yaml} + {@code tags.yaml} + {@code rules.yaml}, zippés. */
    byte[] exportZip(String id) throws IOException;

    /**
     * Lit un export au même format, valide son contenu (comme à l'enregistrement normal d'un
     * type/d'une règle), puis le sauvegarde comme nouveau preset personnel.
     */
    PresetSummary importZip(InputStream zip) throws IOException;
}
