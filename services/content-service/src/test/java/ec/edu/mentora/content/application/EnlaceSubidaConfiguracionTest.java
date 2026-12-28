package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Configuration bounds of the signed upload link issuer. */
@SuppressWarnings("NullAway")
class EnlaceSubidaConfiguracionTest {

  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final SagasArchivoEnMemoria sagas = new SagasArchivoEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final FirmadorEnlacesFalso firmador = new FirmadorEnlacesFalso();
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);

  @AfterEach
  void limpiar() {
    TenantContext.clear();
  }

  @Test
  void rejectsNonPositiveConfiguredDeadlines() {
    assertThatThrownBy(
            () ->
                new EnlaceSubidaService(
                    contenidos,
                    archivos,
                    sagas,
                    firmador,
                    acceso,
                    new FixedClockProvider(AHORA),
                    new SequentialIdGenerator(),
                    Duration.ZERO,
                    Duration.ofMinutes(10)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("deadlines");
    assertThatThrownBy(
            () ->
                new EnlaceSubidaService(
                    contenidos,
                    archivos,
                    sagas,
                    firmador,
                    acceso,
                    new FixedClockProvider(AHORA),
                    new SequentialIdGenerator(),
                    Duration.ofMinutes(5),
                    Duration.ofMinutes(-1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("deadlines");
  }
}
