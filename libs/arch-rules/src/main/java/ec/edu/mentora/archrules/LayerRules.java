package ec.edu.mentora.archrules;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Rules H1, H2 and H3: which layer may import which (DOC-CAL-08 section 3). */
public final class LayerRules {

  /** The input adapters of a service. The JDK also has packages called {@code interfaces}. */
  private static final DescribedPredicate<JavaClass> INPUT_ADAPTERS =
      resideInAPackage("..interfaces..").and(not(resideInAnyPackage("java..", "javax..")));

  /**
   * H1: the domain does not import other layers or any framework: Spring, Jakarta (persistence,
   * validation, annotations), Jackson, Hibernate, jOOQ, cloud SDKs or Kafka.
   */
  @ArchTest
  public static final ArchRule H1_DOMAIN_IS_PURE =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .dependOnClassesThat(
              INPUT_ADAPTERS.or(
                  resideInAnyPackage(
                      "..application..",
                      "..infrastructure..",
                      "org.springframework..",
                      "jakarta..",
                      "com.fasterxml.jackson..",
                      "tools.jackson..",
                      "org.hibernate..",
                      "org.jooq..",
                      "software.amazon..",
                      "org.apache.kafka..")))
          .allowEmptyShould(true)
          .as("H1 domain must not depend on other layers or frameworks");

  /** H2: the application layer does not import adapters. */
  @ArchTest
  public static final ArchRule H2_APPLICATION_DOES_NOT_USE_ADAPTERS =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .dependOnClassesThat(INPUT_ADAPTERS.or(resideInAPackage("..infrastructure..")))
          .allowEmptyShould(true)
          .as("H2 application must not depend on adapters");

  /** H3: output adapters do not import input adapters. */
  @ArchTest
  public static final ArchRule H3_INFRASTRUCTURE_DOES_NOT_USE_INTERFACES =
      noClasses()
          .that()
          .resideInAPackage("..infrastructure..")
          .should()
          .dependOnClassesThat(INPUT_ADAPTERS)
          .allowEmptyShould(true)
          .as("H3 infrastructure must not depend on interfaces");

  /** H3: input adapters do not import output adapters. */
  @ArchTest
  public static final ArchRule H3_INTERFACES_DO_NOT_USE_INFRASTRUCTURE =
      noClasses()
          .that()
          .resideInAPackage("..interfaces..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..infrastructure..")
          .allowEmptyShould(true)
          .as("H3 interfaces must not depend on infrastructure");

  private LayerRules() {}
}
