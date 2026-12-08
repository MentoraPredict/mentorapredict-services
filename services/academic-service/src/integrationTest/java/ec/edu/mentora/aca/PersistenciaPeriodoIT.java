package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThatNoException;

import ec.edu.mentora.aca.application.port.out.PeriodoAcademicoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class PersistenciaPeriodoIT {
  @Autowired private PeriodoAcademicoRepositoryPort periodos;

  @Test
  void persistePeriodoConTenantYFechasValidadas() {
    TenantContext.set(UUID.randomUUID());
    try {
      assertThatNoException()
          .isThrownBy(() -> periodos.guardar(DatosPeriodo.periodo(UUID.randomUUID())));
    } finally {
      TenantContext.clear();
    }
  }
}
