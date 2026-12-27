package be.lafargue.paperless.core.validation;

import be.lafargue.paperless.core.definitions.Category;
import be.lafargue.paperless.core.definitions.Definitions;
import be.lafargue.paperless.core.definitions.KeywordMatch;
import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Rule;
import be.lafargue.paperless.core.definitions.Type;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StaticValidatorTest {

    private static final Category VEHICULE = new Category("vehicule", "Véhicule", null, null, true);

    @Test
    void validTypeHasNoErrors() {
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}_{date}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(VEHICULE), List.of(), List.of());

        assertThat(StaticValidator.validate(type, definitions)).isEmpty();
    }

    @Test
    void typeWithUnknownCategoryTokenIsReported() {
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), "{inconnu}_{date}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(VEHICULE), List.of(), List.of());

        List<ValidationError> errors = StaticValidator.validate(type, definitions);

        assertThat(errors).extracting(ValidationError::field).contains("fileNameTemplate");
        assertThat(errors).extracting(ValidationError::messageKey).contains("validation.unknownTokens");
    }

    @Test
    void typeWithMisspelledDateTokenIsReported() {
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of(), "{anne}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(), List.of(), List.of());

        assertThat(StaticValidator.validate(type, definitions))
                .extracting(ValidationError::field).contains("fileNameTemplate");
    }

    @Test
    void typeWithStaleRequestedCategoryIdsAfterCategoryRenameIsReported() {
        // la catégorie a été renommée "auto" depuis l'enregistrement : le jeton "{vehicule}" ne
        // correspond plus à rien, mais requestedCategoryIds pointe toujours (par id) vers elle.
        Category renamed = new Category("vehicule", "Auto", null, null, true);
        Type type = new Type("facture", "Facture", null, new KeywordMatch(List.of("facture"), MatchMode.ANY),
                List.of("vehicule"), "{vehicule}_{date}", List.of(), true);
        Definitions definitions = new Definitions(List.of(type), List.of(renamed), List.of(), List.of());

        List<ValidationError> errors = StaticValidator.validate(type, definitions);

        assertThat(errors).extracting(ValidationError::field)
                .contains("fileNameTemplate", "requestedCategoryIds");
    }

    @Test
    void validRuleHasNoErrors() {
        Rule rule = new Rule("r-facture", "Facture véhicule", null, List.of("facture"), List.of("vehicule"),
                "vehicules/{vehicule}", "Acme_{type}", null, true);
        Definitions definitions = new Definitions(List.of(), List.of(VEHICULE), List.of(), List.of(rule));

        assertThat(StaticValidator.validate(rule, definitions)).isEmpty();
    }

    @Test
    void ruleWithUnknownPathTokenIsReported() {
        Rule rule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(),
                "vehicules/{inconnu}", null, null, true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        assertThat(StaticValidator.validate(rule, definitions))
                .extracting(ValidationError::field).contains("path");
    }

    @Test
    void ruleWithParentDirectorySegmentIsRejected() {
        Rule rule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(),
                "vehicules/../../etc", null, null, true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        List<ValidationError> errors = StaticValidator.validate(rule, definitions);

        assertThat(errors).extracting(ValidationError::field).contains("path");
        assertThat(errors).extracting(ValidationError::messageKey)
                .contains("validation.pathEscapesArchive");
    }

    @Test
    void ruleWithAbsolutePathIsRejected() {
        Rule rule = new Rule("r-facture", "Facture", null, List.of("facture"), List.of(),
                "/etc/passwd", null, null, true);
        Definitions definitions = new Definitions(List.of(), List.of(), List.of(), List.of(rule));

        assertThat(StaticValidator.validate(rule, definitions))
                .extracting(ValidationError::messageKey).contains("validation.pathEscapesArchive");
    }
}
