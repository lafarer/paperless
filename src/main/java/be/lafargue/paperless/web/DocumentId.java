package be.lafargue.paperless.web;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Identifiant opaque d'un document de l'inbox dans l'URL : le chemin relatif n'y apparaît jamais
 * en clair (pas de souci d'encodage de slashes dans un segment d'URL).
 */
public final class DocumentId {

    private DocumentId() {
    }

    public static String encode(Path relativePath) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(relativePath.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @throws IllegalArgumentException si l'identifiant n'est pas un Base64 URL-safe valide
     *                                  (traduit en 404 par le contrôleur : un identifiant
     *                                  invalide ne désigne aucun document).
     */
    public static Path decode(String documentId) {
        byte[] decoded = Base64.getUrlDecoder().decode(documentId);
        return Path.of(new String(decoded, StandardCharsets.UTF_8));
    }
}
