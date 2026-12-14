package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.out.CifradoDatosPersonalesPort;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "peo.crypto.api.enabled", havingValue = "true")
public class PersonasCifradoBackendService {
  private final RegistrarPersonaService registrar;
  private final ActualizarPersonaService actualizar;
  private final CifradoDatosPersonalesPort cifrado;
  private final IdGenerator ids;

  public PersonasCifradoBackendService(
      RegistrarPersonaService registrar,
      ActualizarPersonaService actualizar,
      CifradoDatosPersonalesPort cifrado,
      IdGenerator ids) {
    this.registrar = registrar;
    this.actualizar = actualizar;
    this.cifrado = cifrado;
    this.ids = ids;
  }

  @Transactional
  public PersonaResumen crear(String datos) {
    UUID tenant = TenantContext.require();
    UUID id = ids.newId();
    return registrar.crearConId(id, sellar(datos, tenant, id));
  }

  @Transactional
  public PersonaResumen actualizar(UUID id, String datos) {
    UUID tenant = TenantContext.require();
    return actualizar.actualizar(id, sellar(datos, tenant, id));
  }

  private byte[] sellar(String datos, UUID tenant, UUID id) {
    byte[] bytes = datos.getBytes(StandardCharsets.UTF_8);
    try {
      return cifrado.sellar(bytes, tenant, id);
    } finally {
      Arrays.fill(bytes, (byte) 0);
    }
  }
}
