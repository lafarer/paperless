package be.lafargue.paperless.definitions;

/** Forme à plat de {@code manifest.yaml} (§9.3-like, tranche 17) : l'id est le nom du dossier, jamais répété ici. */
record PresetManifestFile(String name, String description) {
}
