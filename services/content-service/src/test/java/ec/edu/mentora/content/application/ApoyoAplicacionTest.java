package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Tenant propagation, access rules and idempotency-key validation. */
@SuppressWarnings("NullAway")
class ApoyoAplicacionTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID OTRO_TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000002");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID ARCHIVO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void theRequestTenantIsSetDuringTheWorkAndRestoredAfterwards() {
    TenantContext.set(TENANT);

    String visto =
        ContextoSolicitud.enTenant(
            OTRO_TENANT, () -> TenantContext.current().orElseThrow().toString());

    assertThat(visto).isEqualTo(OTRO_TENANT.toString());
    assertThat(TenantContext.current()).contains(TENANT);

    TenantContext.clear();
    ContextoSolicitud.ejecutarEnTenant(
        OTRO_TENANT, () -> assertThat(TenantContext.require()).isEqualTo(OTRO_TENANT));
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void theTenantIsRestoredEvenWhenTheWorkFails() {
    TenantContext.set(TENANT);

    assertThatThrownBy(
            () ->
                ContextoSolicitud.enTenant(
                    OTRO_TENANT,
                    () -> {
                      throw new IllegalStateException("fallo");
                    }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(TenantContext.current()).contains(TENANT);
  }

  @Test
  void idempotencyKeysAreTrimmedAndBounded() {
    assertThat(ClavesIdempotencia.validar("  clave-1  ")).isEqualTo("clave-1");
    assertThatThrownBy(() -> ClavesIdempotencia.validar(null))
        .isInstanceOf(ec.edu.mentora.platform.error.ValidationException.class);
    assertThatThrownBy(() -> ClavesIdempotencia.validar(" "))
        .isInstanceOf(ec.edu.mentora.platform.error.ValidationException.class);
    assertThatThrownBy(() -> ClavesIdempotencia.validar("x".repeat(101)))
        .isInstanceOf(ec.edu.mentora.platform.error.ValidationException.class);
  }

  @Test
  void accessRequiresAKnownClassroomAndItsTitularTeacher() {
    ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
    ArchivosEnMemoria archivos = new ArchivosEnMemoria();
    AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
    Actor docente = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));

    assertThatThrownBy(() -> acceso.exigirDocenteTitular(docente, AULA))
        .isInstanceOfSatisfying(
            NotFoundException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-NO-ENCONTRADA"));
    assertThat(acceso.estadoArchivo(null)).isEqualTo(EstadoArchivo.PENDIENTE);
    assertThat(acceso.estadoArchivo(ARCHIVO)).isEqualTo(EstadoArchivo.PENDIENTE);

    proyecciones.aulaConTitular(AULA, DOCENTE);
    assertThat(acceso.exigirDocenteTitular(docente, AULA).esTitular(DOCENTE)).isTrue();
    assertThat(acceso.aulaCerrada(AULA)).isFalse();

    Actor estudiante = new Actor(ESTUDIANTE, TENANT, Set.of(Rol.ESTUDIANTE));
    assertThatThrownBy(() -> acceso.exigirDocenteTitular(estudiante, AULA))
        .isInstanceOf(AccessDeniedException.class);

    Contenido borrador =
        Contenido.nuevo(
            UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1"),
            TENANT,
            AULA,
            UNIDAD,
            "Titulo",
            null,
            TipoContenido.TEXTO,
            "Texto",
            null,
            null,
            DOCENTE,
            AHORA);
    assertThat(acceso.puedeLeer(docente, borrador)).isTrue();
    assertThat(acceso.puedeLeer(estudiante, borrador)).isFalse();
    assertThat(acceso.puedeLeer(estudiante, borrador.enviarARevision(AHORA).publicar(1, AHORA)))
        .isTrue();
  }

  @Test
  void aClosedClassroomIsDetectedAndRejectsWriteAccess() {
    ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
    ArchivosEnMemoria archivos = new ArchivosEnMemoria();
    AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
    Actor docente = new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
    proyecciones.aulaConTitular(AULA, DOCENTE);
    proyecciones.marcarAulaCerrada(AULA, AHORA);

    assertThat(acceso.aulaCerrada(AULA)).isTrue();
    assertThatThrownBy(() -> acceso.exigirDocenteTitular(docente, AULA))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));
    assertThatThrownBy(() -> acceso.exigirAulaAbierta(AULA))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));
  }

  @Test
  void theIdentifierGeneratorIsUsableByTheEventFactory() {
    IdGenerator generator = UUID::randomUUID;
    assertThat(generator.newId()).isNotNull();
  }
}
