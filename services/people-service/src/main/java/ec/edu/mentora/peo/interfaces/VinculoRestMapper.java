package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.peo.interfaces.rest.model.CrearVinculoFamiliar;
import ec.edu.mentora.peo.interfaces.rest.model.TipoVinculo;
import java.util.List;
import java.util.UUID;

final class VinculoRestMapper {
  static VinculoEstudianteRepresentante vinculo(UUID estudianteId, CrearVinculoFamiliar body) {
    return new VinculoEstudianteRepresentante(
        estudianteId,
        body.getRepresentanteId(),
        VinculoEstudianteRepresentante.TipoVinculo.valueOf(body.getTipo().name()),
        Boolean.TRUE.equals(body.getPrincipal()));
  }

  static ec.edu.mentora.peo.interfaces.rest.model.VinculoFamiliar respuesta(
      VinculoEstudianteRepresentante vinculo) {
    return new ec.edu.mentora.peo.interfaces.rest.model.VinculoFamiliar(
        vinculo.estudianteId(),
        vinculo.representanteId(),
        TipoVinculo.valueOf(vinculo.tipo().name()),
        vinculo.principal());
  }

  static List<ec.edu.mentora.peo.interfaces.rest.model.VinculoFamiliar> respuestas(
      List<VinculoEstudianteRepresentante> vinculos) {
    return vinculos.stream().map(VinculoRestMapper::respuesta).toList();
  }

  private VinculoRestMapper() {}
}
