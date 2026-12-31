package ec.edu.mentora.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Idempotent projection of the AUL events consumed by ASG. */
class ProcesadorEventosAsgTest {

  private static final UUID EVENTO = UUID.fromString("0190f2b4-0000-7000-8000-000000000901");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID UNIDAD = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant PUBLICADA = Instant.parse("2026-09-01T12:00:00Z");

  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final InboxEnMemoria inbox = new InboxEnMemoria();
  private final ProcesadorEventosAsg procesador = new ProcesadorEventosAsg(inbox, proyecciones);

  @Test
  void projectsACreatedClassroomOnlyOnce() {
    procesador.procesarAulaCreada(EVENTO, TENANT, AULA, DOCENTE, "Aula 1", "ACTIVA");

    AulaProyectada aula = proyecciones.buscarAula(AULA).orElseThrow();
    assertThat(aula.docenteId()).isEqualTo(DOCENTE);
    assertThat(aula.nombre()).isEqualTo("Aula 1");
    assertThat(aula.estado()).isEqualTo("ACTIVA");
    assertThat(inbox.procesados).containsExactly(EVENTO);
    assertThat(TenantContext.current()).isEmpty();

    procesador.procesarAulaCreada(EVENTO, TENANT, AULA, UUID.randomUUID(), "Otro", "CERRADA");

    assertThat(proyecciones.buscarAula(AULA).orElseThrow().docenteId()).isEqualTo(DOCENTE);
    assertThat(proyecciones.buscarAula(AULA).orElseThrow().nombre()).isEqualTo("Aula 1");
    assertThat(inbox.procesados).hasSize(1);
  }

  @Test
  void projectsAClosedClassroomOnlyOnce() {
    UUID cierre = UUID.fromString("0190f2b4-0000-7000-8000-000000000902");
    procesador.procesarAulaCreada(EVENTO, TENANT, AULA, DOCENTE, "Aula 1", "ACTIVA");
    procesador.procesarAulaCerrada(cierre, TENANT, AULA, PUBLICADA);

    AulaProyectada aula = proyecciones.buscarAula(AULA).orElseThrow();
    assertThat(aula.estaCerrada()).isTrue();
    assertThat(aula.estado()).isEqualTo("ARCHIVADA");
    assertThat(aula.docenteId()).isEqualTo(DOCENTE);
    assertThat(aula.nombre()).isEqualTo("Aula 1");
    assertThat(inbox.procesados).containsExactly(EVENTO, cierre);
    assertThat(TenantContext.current()).isEmpty();

    procesador.procesarAulaCerrada(cierre, TENANT, AULA, PUBLICADA.plusSeconds(5));
    assertThat(inbox.procesados).hasSize(2);
  }

  @Test
  void projectsAPublishedUnitOnlyOnce() {
    procesador.procesarUnidadPublicada(EVENTO, TENANT, UNIDAD, AULA, "Unidad 1", 2, PUBLICADA);

    UnidadProyectada unidad = proyecciones.buscarUnidad(UNIDAD).orElseThrow();
    assertThat(unidad.aulaId()).isEqualTo(AULA);
    assertThat(unidad.titulo()).isEqualTo("Unidad 1");
    assertThat(unidad.orden()).isEqualTo(2);
    assertThat(unidad.publicadaEn()).isEqualTo(PUBLICADA);
    assertThat(TenantContext.current()).isEmpty();

    procesador.procesarUnidadPublicada(
        EVENTO, TENANT, UNIDAD, UUID.randomUUID(), "Cambio", 9, PUBLICADA);

    assertThat(proyecciones.buscarUnidad(UNIDAD).orElseThrow().titulo()).isEqualTo("Unidad 1");
    assertThat(inbox.procesados).hasSize(1);
  }
}
