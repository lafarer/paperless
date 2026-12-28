package be.lafargue.paperless.definitions;

import java.time.LocalDate;

/**
 * Forme à plat de {@code manifest.yaml} (§9.3-like, tranche 17) : l'id est le nom du dossier,
 * jamais répété ici. {@code createdAt}/{@code updatedAt} absents d'un manifeste plus ancien (ou
 * d'un preset intégré) restent {@code null} plutôt que de faire échouer le chargement.
 */
record PresetManifestFile(String name, String description, LocalDate createdAt, LocalDate updatedAt) {

    PresetManifestFile(String name, String description) {
        this(name, description, null, null);
    }
}
