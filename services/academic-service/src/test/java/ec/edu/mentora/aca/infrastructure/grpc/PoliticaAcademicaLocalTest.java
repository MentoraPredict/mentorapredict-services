package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class PoliticaAcademicaLocalTest {
  @Test
  void soloElPerfilLocalAdmiteIssuerExactoHttpConJwksHttps() {
    var config = new ConfiguracionSeguridadAcademica();
    var environment = new MockEnvironment().withProperty("aca.grpc.local-policy.enabled", "true");
    environment.setActiveProfiles("local-synthetic");
    assertThat(
            config.decoderAcademicoConfigurado(
                "http://localhost:8081",
                "https://identity-service:8080/oauth2/jwks",
                "mentora-api",
                environment))
        .isNotNull();
    assertThatThrownBy(
            () ->
                config.decoderAcademicoConfigurado(
                    "http://localhost:8081",
                    "http://identity-service/oauth2/jwks",
                    "mentora-api",
                    environment))
        .isInstanceOf(IllegalArgumentException.class);
    environment.setActiveProfiles("local-synthetic", "prod");
    assertThatThrownBy(
            () ->
                config.decoderAcademicoConfigurado(
                    "http://localhost:8081",
                    "https://identity-service:8080/oauth2/jwks",
                    "mentora-api",
                    environment))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void permiteSoloLecturaDeSujetoYTenantConfigurados() {
    UUID tenant = UUID.randomUUID();
    UUID subject = UUID.randomUUID();
    var policy = new PoliticaAcademicaLocal().politicaLocal(tenant, subject);
    String read = "mentora.academic.v1.AcademicService/ListPeriods";
    assertThat(policy.permite(read, subject.toString(), tenant, Set.of("ADM"))).isTrue();
    assertThat(policy.permite(read, subject.toString(), UUID.randomUUID(), Set.of("ADM")))
        .isFalse();
    assertThat(policy.permite(read, UUID.randomUUID().toString(), tenant, Set.of("ADM"))).isFalse();
    assertThat(policy.permite(read, subject.toString(), tenant, Set.of("AUT"))).isFalse();
    assertThat(
            policy.permite(
                "mentora.academic.v1.AcademicService/CreatePeriod",
                subject.toString(),
                tenant,
                Set.of("ADM")))
        .isFalse();
  }
}
