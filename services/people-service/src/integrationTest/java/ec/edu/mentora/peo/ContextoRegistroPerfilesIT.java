package ec.edu.mentora.peo;

import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

abstract class ContextoRegistroPerfilesIT {
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private RegistrarPerfilEstudianteUseCase estudiantes;
  @Autowired private OutboxEventoPeoAdapter outbox;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private ConsultaPerfilesPrueba consultas;

  RegistrarPersonaUseCase personas() {
    return personas;
  }

  RegistrarPerfilEstudianteUseCase estudiantes() {
    return estudiantes;
  }

  OutboxEventoPeoAdapter outbox() {
    return outbox;
  }

  TransactionTemplate transaccion() {
    return transaccion;
  }

  ConsultaPerfilesPrueba consultas() {
    return consultas;
  }

  @AfterEach
  void limpiarTenant() {
    TenantContext.clear();
  }
}
