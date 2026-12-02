package ec.edu.mentora.classroom;

import java.time.Instant;
import java.util.UUID;

/** Builds the provisional JSON messages the integration tests feed to the consumers. */
final class MensajesAul {

  private static final UUID DOCENTE_1 = UUID.fromString("0190f2b4-0000-7000-8000-00000000dd01");
  private static final UUID DOCENTE_2 = UUID.fromString("0190f2b4-0000-7000-8000-00000000dd02");
  private static final UUID DOCENTE_3 = UUID.fromString("0190f2b4-0000-7000-8000-00000000dd03");

  private MensajesAul() {}

  static String sobre(UUID tenant, UUID evento, String tipo, Instant ocurrido, String datos) {
    return "{\"id\":\""
        + evento
        + "\",\"type\":\""
        + tipo
        + "\",\"tenantId\":\""
        + tenant
        + "\",\"correlationId\":\"corr-"
        + evento
        + "\",\"time\":\""
        + ocurrido
        + "\",\"data\":"
        + datos
        + "}";
  }

  static String persona(UUID persona) {
    return "{\"personaId\":\"" + persona + "\",\"nombreVisible\":\"Ana Torres\",\"version\":1}";
  }

  static String matricula(UUID estudiante, UUID paralelo) {
    return "{\"matriculaId\":\""
        + UUID.randomUUID()
        + "\",\"estudianteId\":\""
        + estudiante
        + "\",\"paraleloId\":\""
        + paralelo
        + "\",\"nombreVisible\":\"Ana Torres\"}";
  }

  static String anulada(UUID estudiante, UUID paralelo) {
    return "{\"matriculaId\":\""
        + UUID.randomUUID()
        + "\",\"estudianteId\":\""
        + estudiante
        + "\",\"paraleloId\":\""
        + paralelo
        + "\",\"motivo\":\"retiro\"}";
  }

  static String traslado(UUID estudiante, UUID anterior, UUID nuevo) {
    return "{\"trasladoId\":\""
        + UUID.randomUUID()
        + "\",\"estudianteId\":\""
        + estudiante
        + "\",\"paraleloAnteriorId\":\""
        + anterior
        + "\",\"paraleloNuevoId\":\""
        + nuevo
        + "\",\"nombreVisible\":\"Ana Torres\"}";
  }

  static String distributivo(UUID anio, UUID paralelo, UUID... asignaturas) {
    StringBuilder lista = new StringBuilder();
    UUID[] docentes = {DOCENTE_1, DOCENTE_2, DOCENTE_3};
    for (int i = 0; i < asignaturas.length; i++) {
      if (i > 0) {
        lista.append(',');
      }
      lista
          .append("{\"asignaturaId\":\"")
          .append(asignaturas[i])
          .append("\",\"asignaturaNombre\":\"Materia ")
          .append(i + 1)
          .append("\",\"docenteId\":\"")
          .append(docentes[i])
          .append("\"}");
    }
    return "{\"anioId\":\""
        + anio
        + "\",\"anioLectivo\":2026,\"paraleloId\":\""
        + paralelo
        + "\",\"paraleloNombre\":\"2A\",\"asignaciones\":["
        + lista
        + "]}";
  }

  static String cerrado(UUID periodo, UUID anio) {
    return "{\"periodoId\":\"" + periodo + "\",\"anioId\":\"" + anio + "\",\"anioLectivo\":2026}";
  }

  static String abierto(UUID periodo, UUID anio) {
    return "{\"periodoId\":\""
        + periodo
        + "\",\"anioId\":\""
        + anio
        + "\",\"anioLectivo\":2026,"
        + "\"tipo\":\"TRIMESTRE\",\"iniciaEn\":\"2026-09-01\",\"terminaEn\":\"2026-12-15\"}";
  }

  static String horario(UUID paralelo) {
    return "{\"paraleloId\":\""
        + paralelo
        + "\",\"version\":1,\"bloques\":[{\"dia\":\"LUNES\","
        + "\"inicio\":\"07:00\",\"fin\":\"08:00\",\"asignaturaId\":\""
        + UUID.randomUUID()
        + "\"}]}";
  }

  static String vinculoCreado(UUID vinculo, UUID representante, UUID estudiante) {
    return "{\"vinculoId\":\""
        + vinculo
        + "\",\"representanteId\":\""
        + representante
        + "\",\"estudianteId\":\""
        + estudiante
        + "\",\"tipoRelacion\":\"MADRE\"}";
  }

  static String vinculoRevocado(UUID vinculo, UUID representante, UUID estudiante) {
    return "{\"vinculoId\":\""
        + vinculo
        + "\",\"representanteId\":\""
        + representante
        + "\",\"estudianteId\":\""
        + estudiante
        + "\",\"motivo\":\"fin\"}";
  }
}
