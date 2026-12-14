package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import io.grpc.Status;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

/** Synthetic identities and policy exist only in the integration-test source set. */
@ResourceLock("aca-jwks-https-default-factory")
class PoliticaLocalPeoAcaIT extends BaseGrpcPostgresIT {
  private static final String PREFIX = "mentora.academic.v1.AcademicService/";
  private @Nullable JwksLocalPrueba jwks;
  private String autorizado = "";
  private String sinPermiso = "";
  private String otroTenant = "";
  private String tenantNoAutorizado = "";

  @Override
  InterceptorAcademicoGrpc seguridad(UUID a, UUID b, Path temp) throws Exception {
    var generador = KeyPairGenerator.getInstance("RSA");
    generador.initialize(2048);
    var clave = generador.generateKeyPair();
    var local = JwksLocalPrueba.iniciar(temp.resolve("jwks"), (RSAPublicKey) clave.getPublic());
    jwks = local;
    var decoder =
        new ConfiguracionSeguridadAcademica()
            .decoderAcademico("https://issuer.example.test", local.url(), "aca-test");
    Set<UUID> tenantsFixture = Set.of(a, b);
    PoliticaAutorizacionAcademica politica =
        (metodo, sujeto, tenant, roles) ->
            tenantsFixture.contains(tenant)
                && sujeto.equals("actor")
                && roles.contains("AUTORIZADO")
                && Set.of(PREFIX + "CreatePeriod", PREFIX + "GetPeriod").contains(metodo);
    autorizado = JwtJwksPostgresIT.tokenConRol(clave, a, "AUTORIZADO");
    sinPermiso = JwtJwksPostgresIT.tokenConRol(clave, a, "SIN_PERMISO");
    otroTenant = JwtJwksPostgresIT.tokenConRol(clave, b, "AUTORIZADO");
    tenantNoAutorizado = JwtJwksPostgresIT.tokenConRol(clave, UUID.randomUUID(), "AUTORIZADO");
    return new InterceptorAcademicoGrpc(new SeguridadJwtAcademica(decoder, politica));
  }

  @AfterEach
  void cerrarJwks() {
    if (jwks != null) {
      jwks.close();
    }
  }

  @Test
  void permiteSoloFixturesYSeparaInstituciones() {
    var solicitud =
        CreatePeriodRequest.newBuilder()
            .setCode("LOCAL")
            .setName("Periodo")
            .setStartDate("2027-01-01")
            .setEndDate("2027-12-31")
            .build();
    var periodo = cliente("Bearer " + autorizado).createPeriod(solicitud);
    var id = IdRequest.newBuilder().setId(periodo.getId()).build();
    assertThat(cliente("Bearer " + autorizado).getPeriod(id).getId()).isEqualTo(periodo.getId());
    rechaza(() -> cliente("Bearer " + sinPermiso).getPeriod(id), Status.Code.PERMISSION_DENIED);
    rechaza(
        () -> cliente("Bearer " + tenantNoAutorizado).getPeriod(id),
        Status.Code.PERMISSION_DENIED);
    rechaza(() -> cliente("Bearer " + otroTenant).getPeriod(id), Status.Code.NOT_FOUND);
  }

  private static void rechaza(Runnable llamada, Status.Code codigo) {
    assertThatThrownBy(llamada::run)
        .satisfies(error -> assertThat(Status.fromThrowable(error).getCode()).isEqualTo(codigo));
  }
}
