package be.lafargue.paperless.core.naming;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArchiveNamingTest {

    @Test
    void fallsBackToSlugifiedStemWhenAllPartsAreEmpty() {
        assertThat(ArchiveNaming.resolveBaseName(null, null, null, "Facture Électricité"))
                .isEqualTo("facture-electricite");
    }

    @Test
    void blankPartsAreTreatedAsEmpty() {
        assertThat(ArchiveNaming.resolveBaseName("", "  ", null, "Facture"))
                .isEqualTo("facture");
    }

    @Test
    void singlePresentPartDoesNotLeaveStrayUnderscore() {
        assertThat(ArchiveNaming.resolveBaseName(null, "Facture", null, "repli"))
                .isEqualTo("facture");
    }

    @Test
    void allPartsPresentAreJoinedInOrder() {
        assertThat(ArchiveNaming.resolveBaseName("2026-10-15", "Facture", "Engie", "repli"))
                .isEqualTo("2026-10-15_facture_engie");
    }

    @Test
    void uniqueFileNameReturnsCandidateWhenNoCollision() {
        assertThat(ArchiveNaming.uniqueFileName("facture", "pdf", existing -> false))
                .isEqualTo("facture.pdf");
    }

    @Test
    void uniqueFileNameChainsSuffixesPastExistingCollisions() {
        Set<String> taken = Set.of("facture.pdf", "facture_2.pdf");

        assertThat(ArchiveNaming.uniqueFileName("facture", "pdf", taken::contains))
                .isEqualTo("facture_3.pdf");
    }
}
