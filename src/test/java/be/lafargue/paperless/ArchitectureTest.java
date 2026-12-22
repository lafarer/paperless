package be.lafargue.paperless;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(packages = "be.lafargue.paperless", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    // Motifs ancrés sur "be.lafargue.paperless." : "..web.." nu matcherait aussi
    // org.springframework.boot.web.* (le segment "web" de Spring, pas le nôtre).
    private static final String WEB_PACKAGE = "be.lafargue.paperless.web..";

    @ArchTest
    static final ArchRule core_depends_on_nothing_else =
            noClasses().that().resideInAPackage("be.lafargue.paperless.core..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            WEB_PACKAGE, "be.lafargue.paperless.inbox..", "be.lafargue.paperless.config..",
                            "org.springframework..");

    @ArchTest
    static final ArchRule nothing_outside_web_depends_on_web =
            noClasses().that().resideOutsideOfPackage(WEB_PACKAGE)
                    .should().dependOnClassesThat().resideInAPackage(WEB_PACKAGE);

    @ArchTest
    static final ArchRule packages_are_free_of_cycles =
            slices().matching("be.lafargue.paperless.(*)..").should().beFreeOfCycles();
}
