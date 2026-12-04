package ec.edu.mentora.authz;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;
import ec.edu.mentora.archrules.HexagonalRules;

/** Checks the shared hexagonal architecture rules. */
@AnalyzeClasses(
    packages = "ec.edu.mentora.authz",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaHexagonalTest {
  @ArchTest static final ArchTests hexagonal = ArchTests.in(HexagonalRules.class);
}
