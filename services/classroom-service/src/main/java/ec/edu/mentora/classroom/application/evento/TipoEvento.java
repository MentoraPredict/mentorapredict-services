package ec.edu.mentora.classroom.application.evento;

import java.util.Arrays;

/** Every domain event the classroom consumes. */
public enum TipoEvento {
  PERSONA_ACTUALIZADA("PersonaActualizada"),
  VINCULO_REPRESENTANTE_CREADO("VinculoRepresentanteCreado"),
  VINCULO_REPRESENTANTE_REVOCADO("VinculoRepresentanteRevocado"),
  MATRICULA_CONFIRMADA("MatriculaConfirmada"),
  MATRICULA_ANULADA("MatriculaAnulada"),
  TRASLADO_COMPLETADO("TrasladoCompletado"),
  PARALELO_CREADO("ParaleloCreado"),
  DISTRIBUTIVO_PUBLICADO("DistributivoPublicado"),
  PERIODO_ABIERTO("PeriodoAbierto"),
  PERIODO_CERRADO("PeriodoCerrado"),
  HORARIO_PUBLICADO("HorarioPublicado");

  private final String etiqueta;

  TipoEvento(String etiqueta) {
    this.etiqueta = etiqueta;
  }

  /**
   * Resolves the event type of the envelope. The producer may write the short name or a qualified
   * name such as {@code EVT-PEO-PersonaActualizada}, so the suffix is what matters.
   */
  public static TipoEvento desde(String tipo) {
    return Arrays.stream(values())
        .filter(evento -> tipo.endsWith(evento.etiqueta))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown event type: " + tipo));
  }

  public String etiqueta() {
    return etiqueta;
  }
}
