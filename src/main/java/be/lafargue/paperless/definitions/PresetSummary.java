package be.lafargue.paperless.definitions;

/** Une ligne de la liste des presets (tranche 17) — contenu complet via {@link PresetStore#read}. */
public record PresetSummary(String id, String name, String description, boolean builtIn) {
}
