package ec.edu.mentora.aca.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CrearPeriodoServiceTest {
  private static final UUID PERIOD_ID = UUID.fromString("018f0000-0000-7000-8000-000000000010");

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }

  @Test
  void creaPeriodoPlanificadoConIdCompartidoYLoPersiste() {
    PeriodoAcademicoRepositoryPort repositorio = mock(PeriodoAcademicoRepositoryPort.class);
    IdGenerator ids = () -> PERIOD_ID;
    CrearPeriodoService servicio = new CrearPeriodoService(repositorio, ids);
    TenantContext.set(UUID.fromString("018f0000-0000-7000-8000-000000000011"));

    var periodo =
        servicio.crear(
            new CrearPeriodoCommand(
                "2027-A",
                "Periodo 2027-A",
                LocalDate.parse("2027-09-01"),
                LocalDate.parse("2028-06-30")));

    assertThat(periodo.id()).isEqualTo(PERIOD_ID);
    assertThat(periodo.estado().name()).isEqualTo("PLANIFICADO");
    verify(repositorio).guardar(periodo);
  }

  @Test
  void exigeTenantAntesDeProcesarElCasoDeUso() {
    CrearPeriodoService servicio =
        new CrearPeriodoService(mock(PeriodoAcademicoRepositoryPort.class), () -> PERIOD_ID);

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () ->
                servicio.crear(
                    new CrearPeriodoCommand(
                        "2027-A",
                        "Periodo 2027-A",
                        LocalDate.parse("2027-09-01"),
                        LocalDate.parse("2028-06-30"))))
        .isInstanceOf(IllegalStateException.class);
  }
}
