package be.lafargue.paperless.definitions;

import java.time.LocalDate;

/**
 * Une ligne de la liste des presets (tranche 17) — contenu complet via {@link PresetStore#read}.
 * {@code createdAt}/{@code updatedAt} restent {@code null} pour un preset intégré ou sauvegardé
 * avant l'ajout de ces dates.
 */
public record PresetSummary(String id, String name, String description, boolean builtIn, LocalDate createdAt,
                             LocalDate updatedAt) {

    public PresetSummary(String id, String name, String description, boolean builtIn) {
        this(id, name, description, builtIn, null, null);
    }
}
