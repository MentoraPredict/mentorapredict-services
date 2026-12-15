package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.in.VinculosUseCase;
import ec.edu.mentora.peo.interfaces.rest.api.VinculosApi;
import ec.edu.mentora.peo.interfaces.rest.model.CrearVinculoFamiliar;
import ec.edu.mentora.peo.interfaces.rest.model.VinculoFamiliar;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VinculosController implements VinculosApi {
  private final VinculosUseCase vinculos;

  public VinculosController(VinculosUseCase vinculos) {
    this.vinculos = vinculos;
  }

  @Override
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public List<VinculoFamiliar> consultarRepresentantes(UUID estudianteId) {
    return VinculoRestMapper.respuestas(vinculos.consultar(estudianteId));
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public VinculoFamiliar asociarRepresentante(UUID estudianteId, CrearVinculoFamiliar body) {
    var vinculo = VinculoRestMapper.vinculo(estudianteId, body);
    return VinculoRestMapper.respuesta(
        vinculos.asociar(
            estudianteId, vinculo.representanteId(), vinculo.tipo(), vinculo.principal()));
  }
}
