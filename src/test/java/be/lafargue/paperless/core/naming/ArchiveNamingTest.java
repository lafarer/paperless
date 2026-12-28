package be.lafargue.paperless.core.naming;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArchiveNamingTest {

    @Test
    void fallsBackToSlugifiedStemWhenAllPartsAreEmpty() {
        assertThat(ArchiveNaming.resolveBaseName(ArchiveNaming.DEFAULT_NAME_TEMPLATE, Map.of(), "Facture Électricité"))
                .isEqualTo("facture-electricite");
    }

    @Test
    void blankTokenValueIsTreatedAsEmpty() {
        assertThat(ArchiveNaming.resolveBaseName("{date}_{type}_{emetteur}",
                Map.of("date", "", "type", "  ", "emetteur", ""), "Facture"))
                .isEqualTo("facture");
    }

    @Test
    void singlePresentPartDoesNotLeaveStrayUnderscore() {
        assertThat(ArchiveNaming.resolveBaseName(ArchiveNaming.DEFAULT_NAME_TEMPLATE,
                Map.of("type", "Facture"), "repli"))
                .isEqualTo("facture");
    }

    @Test
    void allPartsPresentAreJoinedInOrder() {
        assertThat(ArchiveNaming.resolveBaseName("{date}_{type}_{emetteur}",
                Map.of("date", "2026-10-15", "type", "Facture", "emetteur", "Engie"), "repli"))
                .isEqualTo("2026-10-15_facture_engie");
    }

    @Test
    void unknownTokenKindIsTreatedAsAbsent() {
        assertThat(ArchiveNaming.resolveBaseName("{personne}_{type}", Map.of("type", "Facture"), "repli"))
                .isEqualTo("facture");
    }

    @Test
    void tokenNameWithAPlusSignIsResolved() {
        assertThat(ArchiveNaming.resolveBaseName("{annee+1}_{type}",
                Map.of("annee+1", "2027", "type", "facture"), "repli"))
                .isEqualTo("2027_facture");
    }

    @Test
    void multipleTokensCombinedInOnePartAreAllSubstituted() {
        assertThat(ArchiveNaming.resolveBaseName("{annee}-{mois}_{type}_{personne}_{employeur}",
                Map.of("annee", "2026", "mois", "03", "type", "fiche-de-paie", "personne", "eric",
                        "employeur", "aubay"), "repli"))
                .isEqualTo("2026-03_fiche-de-paie_eric_aubay");
    }

    @Test
    void aPartCombiningSeveralTokensIsDroppedWhenOneOfThemIsMissing() {
        assertThat(ArchiveNaming.resolveBaseName("{annee}-{mois}_{type}",
                Map.of("annee", "2026", "type", "facture"), "repli"))
                .isEqualTo("facture");
    }

    @Test
    void tokenNamesDetectsEachTokenCombinedInASinglePart() {
        assertThat(ArchiveNaming.tokenNames("{annee}-{mois}_{type}_{personne}"))
                .containsExactlyInAnyOrder("annee", "mois", "type", "personne");
    }

    @Test
    void fixedTextPartIsKeptAndSlugified() {
        assertThat(ArchiveNaming.resolveBaseName("Acme_{type}", Map.of("type", "facture"), "repli"))
                .isEqualTo("acme_facture");
    }

    @Test
    void resolvePathSubstitutesTokensAndSlugifiesEachSegment() {
        assertThat(ArchiveNaming.resolvePath("Factures/{type}", Map.of("type", "facture")))
                .isEqualTo("factures/facture");
    }

    @Test
    void resolvePathDropsSegmentWithUnresolvedToken() {
        assertThat(ArchiveNaming.resolvePath("personnes/{personne}/travail", Map.of()))
                .isEqualTo("personnes/travail");
    }

    @Test
    void resolveFileNameTemplatePrefersTheRuleTemplate() {
        assertThat(ArchiveNaming.resolveFileNameTemplate("Acme_{type}", "Scan_{type}")).isEqualTo("Acme_{type}");
    }

    @Test
    void resolveFileNameTemplateFallsBackToTheTypeTemplate() {
        assertThat(ArchiveNaming.resolveFileNameTemplate(null, "Scan_{type}")).isEqualTo("Scan_{type}");
    }

    @Test
    void resolveFileNameTemplateTreatsABlankRuleTemplateAsAbsent() {
        assertThat(ArchiveNaming.resolveFileNameTemplate("", "Scan_{type}")).isEqualTo("Scan_{type}");
    }

    @Test
    void resolveFileNameTemplateTreatsABlankTypeTemplateAsAbsent() {
        assertThat(ArchiveNaming.resolveFileNameTemplate(null, "  ")).isEqualTo(ArchiveNaming.DEFAULT_NAME_TEMPLATE);
    }

    @Test
    void resolveFileNameTemplateFallsBackToTheGlobalDefault() {
        assertThat(ArchiveNaming.resolveFileNameTemplate(null, null)).isEqualTo(ArchiveNaming.DEFAULT_NAME_TEMPLATE);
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
