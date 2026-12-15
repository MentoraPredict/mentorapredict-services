package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThatNoException;

import ec.edu.mentora.aca.application.port.out.GradoCursoRepositoryPort;
import ec.edu.mentora.aca.application.port.out.NivelEducativoRepositoryPort;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class PersistenciaCatalogoIT {
  @Autowired private NivelEducativoRepositoryPort niveles;
  @Autowired private GradoCursoRepositoryPort cursos;

  @Test
  void persisteNivelYCursoConSuRelacion() {
    UUID tenant = UUID.randomUUID();
    UUID nivelId = UUID.randomUUID();
    TenantContext.set(tenant);
    try {
      assertThatNoException().isThrownBy(() -> niveles.guardar(DatosCatalogo.nivel(nivelId)));
      assertThatNoException()
          .isThrownBy(() -> cursos.guardar(DatosCatalogo.curso(UUID.randomUUID(), nivelId)));
    } finally {
      TenantContext.clear();
    }
  }
}
