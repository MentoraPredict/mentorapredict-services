package ec.edu.mentora.aca.infrastructure.grpc;

import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Candidate read-only policy for an explicitly named synthetic identity and tenant. */
@Configuration(proxyBeanMethods = false)
@Profile("local-synthetic & !prod & !qa")
@ConditionalOnProperty(name = "aca.grpc.local-policy.enabled", havingValue = "true")
class PoliticaAcademicaLocal {
  private static final Set<String> METHODS =
      Set.of(
          "mentora.academic.v1.AcademicService/ListPeriods",
          "mentora.academic.v1.AcademicService/GetPeriod",
          "mentora.academic.v1.AcademicService/GetAcademicStructure");

  @Bean
  PoliticaAutorizacionAcademica politicaLocal(
      @Value("${aca.grpc.local-policy.tenant}") UUID tenantPermitido,
      @Value("${aca.grpc.local-policy.subject}") UUID sujetoPermitido) {
    return (metodo, sujeto, tenant, roles) ->
        METHODS.contains(metodo)
            && tenantPermitido.equals(tenant)
            && sujetoPermitido.toString().equals(sujeto)
            && roles.contains("ADM");
  }
}
