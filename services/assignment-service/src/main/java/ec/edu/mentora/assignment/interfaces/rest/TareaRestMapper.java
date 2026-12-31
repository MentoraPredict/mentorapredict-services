package ec.edu.mentora.assignment.interfaces.rest;

import ec.edu.mentora.assignment.application.CriterioRubricaCommand;
import ec.edu.mentora.assignment.domain.CriterioRubrica;
import ec.edu.mentora.assignment.domain.Rubrica;
import ec.edu.mentora.assignment.domain.Tarea;
import ec.edu.mentora.assignment.domain.ZonaHorariaInstitucion;
import ec.edu.mentora.assignment.interfaces.rest.model.CriterioRubricaRequest;
import ec.edu.mentora.assignment.interfaces.rest.model.CriterioRubricaResponse;
import ec.edu.mentora.assignment.interfaces.rest.model.RubricaRequest;
import ec.edu.mentora.assignment.interfaces.rest.model.RubricaResponse;
import ec.edu.mentora.assignment.interfaces.rest.model.TareaResponse;
import ec.edu.mentora.platform.error.ValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Maps domain records to the generated OpenAPI models. */
final class TareaRestMapper {

  private TareaRestMapper() {}

  static TareaResponse respuesta(Tarea tarea, ZonaHorariaInstitucion zona, Instant ahora) {
    TareaResponse respuesta = new TareaResponse();
    respuesta.setTareaId(tarea.id());
    respuesta.setAulaId(tarea.aulaId());
    respuesta.setUnidadId(tarea.unidadId());
    respuesta.setTitulo(tarea.titulo());
    respuesta.setDescripcion(tarea.descripcion());
    respuesta.setPuntajeMaximo(tarea.puntajeMaximo().toPlainString());
    respuesta.setVenceEn(fecha(tarea.venceEn()));
    respuesta.setVenceEnInstitucion(tarea.venceEnInstitucion(zona));
    respuesta.setZonaHorariaInstitucion(zona.zona().getId());
    respuesta.setVencida(tarea.estaVencida(ahora, zona));
    respuesta.setPublicadaEn(fechaOpcional(tarea.publicadaEn()));
    respuesta.setPermiteEntregaTardia(tarea.permiteEntregaTardia());
    respuesta.setEstado(
        ec.edu.mentora.assignment.interfaces.rest.model.EstadoTarea.valueOf(tarea.estado().name()));
    respuesta.setRubrica(tarea.rubrica() == null ? null : rubrica(tarea.rubrica()));
    respuesta.setVersion(tarea.version());
    respuesta.setCreadaEn(fecha(tarea.creadaEn()));
    respuesta.setActualizadaEn(fecha(tarea.actualizadaEn()));
    return respuesta;
  }

  static RubricaResponse rubrica(Rubrica rubrica) {
    RubricaResponse respuesta = new RubricaResponse();
    respuesta.setRubricaId(rubrica.id());
    respuesta.setCriterios(rubrica.criterios().stream().map(TareaRestMapper::criterio).toList());
    respuesta.setTotalPorcentaje(rubrica.totalPorcentaje().toPlainString());
    return respuesta;
  }

  static @Nullable List<CriterioRubricaCommand> criterios(@Nullable RubricaRequest rubrica) {
    if (rubrica == null) {
      return null;
    }
    List<CriterioRubricaRequest> criterios = rubrica.getCriterios();
    if (criterios == null) {
      return List.of();
    }
    return criterios.stream()
        .map(
            criterio ->
                new CriterioRubricaCommand(
                    criterio.getDescripcion(), decimal(criterio.getPorcentaje(), "porcentaje")))
        .toList();
  }

  static BigDecimal decimal(@Nullable String valor, String campo) {
    if (valor == null || valor.isBlank()) {
      throw new ValidationException("ASG-VALIDACION", "El campo " + campo + " es obligatorio");
    }
    try {
      return new BigDecimal(valor.trim());
    } catch (NumberFormatException exception) {
      throw new ValidationException(
          "ASG-VALIDACION", "El campo " + campo + " debe ser un número decimal válido");
    }
  }

  static long versionIfMatch(String ifMatch) {
    String valor = ifMatch == null ? "" : ifMatch.trim();
    if (valor.startsWith("W/")) {
      valor = valor.substring(2);
    }
    if (valor.length() >= 2 && valor.startsWith("\"") && valor.endsWith("\"")) {
      valor = valor.substring(1, valor.length() - 1);
    }
    try {
      long version = Long.parseLong(valor);
      if (version < 0) {
        throw new NumberFormatException("negative");
      }
      return version;
    } catch (NumberFormatException exception) {
      throw new ValidationException(
          "ASG-IF-MATCH", "El encabezado If-Match debe llevar la versión actual de la tarea");
    }
  }

  private static CriterioRubricaResponse criterio(CriterioRubrica criterio) {
    CriterioRubricaResponse respuesta = new CriterioRubricaResponse();
    respuesta.setCriterioId(criterio.id());
    respuesta.setDescripcion(criterio.descripcion());
    respuesta.setPorcentaje(criterio.porcentajeNormalizado().toPlainString());
    return respuesta;
  }

  private static OffsetDateTime fecha(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }

  private static @Nullable OffsetDateTime fechaOpcional(@Nullable Instant instante) {
    return instante == null ? null : fecha(instante);
  }
}
