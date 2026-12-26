package be.lafargue.paperless.core.dates;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DateResolutionTest {

    @Test
    void noExplicitChoiceFallsBackToPreselection() {
        DateCandidate preselected = new DateCandidate(LocalDate.of(2023, 4, 17), "Date");
        DateProposition proposition = new DateProposition(List.of(preselected), preselected, List.of());

        DateCandidate effective = DateResolution.effectiveDate(proposition, null, null);

        assertThat(effective).isEqualTo(preselected);
    }

    @Test
    void explicitCandidateChoicePrimesOverPreselection() {
        DateCandidate preselected = new DateCandidate(LocalDate.of(2023, 4, 17), "Date");
        DateCandidate chosen = new DateCandidate(LocalDate.of(2023, 5, 1), "Echeance");
        DateProposition proposition = new DateProposition(List.of(preselected, chosen), preselected, List.of());

        DateCandidate effective = DateResolution.effectiveDate(proposition, chosen.date(), chosen.label());

        assertThat(effective).isEqualTo(chosen);
    }

    @Test
    void manualEntryHasNoLabel() {
        DateProposition proposition = new DateProposition(List.of(), null, List.of());

        DateCandidate effective = DateResolution.effectiveDate(proposition, LocalDate.of(2023, 6, 1), null);

        assertThat(effective).isEqualTo(new DateCandidate(LocalDate.of(2023, 6, 1), null));
    }

    @Test
    void choiceStillPrimesEvenIfNoLongerACandidateAfterRecalculation() {
        DateCandidate newPreselection = new DateCandidate(LocalDate.of(2023, 7, 1), "Date");
        DateProposition proposition = new DateProposition(List.of(newPreselection), newPreselection, List.of());
        LocalDate staleChoice = LocalDate.of(2023, 4, 17);

        DateCandidate effective = DateResolution.effectiveDate(proposition, staleChoice, "Echeance");

        assertThat(effective).isEqualTo(new DateCandidate(staleChoice, "Echeance"));
    }
}
