package ec.edu.mentora.tenant.interfaces;

import ec.edu.mentora.tenant.FakeInstitutionStore;
import ec.edu.mentora.tenant.FakeParameterStore;
import ec.edu.mentora.tenant.application.port.out.InstallationSourcePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStatePort;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the database and Valkey with doubles and installs the institution of the tests. */
@TestConfiguration(proxyBeanMethods = false)
public class TestInstitution {
  /** The institution of the tests. */
  public static final UUID ID = UUID.fromString("4d6f1c6e-52ab-4f0e-9d58-0a6c1d1b7a10");

  /** The institution as it is before a test changes it. */
  static Institution initial() {
    return new Institution(
        ID, InstitutionProfile.named("Colegio de prueba"), InstitutionStatus.ACTIVE);
  }

  @Bean
  @Primary
  FakeInstitutionStore fakeInstitutionStore() {
    FakeInstitutionStore store = new FakeInstitutionStore();
    store.install(initial(), ModuleCatalogue.initial());
    return store;
  }

  @Bean
  @Primary
  FakeParameterStore fakeParameterStore() {
    return new FakeParameterStore();
  }

  @Bean
  InstallationSourcePort installationSource() {
    return () -> Optional.of(ID);
  }

  @Bean
  InstitutionStatePort institutionState() {
    return (id, status) -> {};
  }
}
