package ec.edu.mentora.classroom.interfaces.rest;

import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.MiembroAula;
import ec.edu.mentora.classroom.interfaces.rest.model.AulaResponse;
import ec.edu.mentora.classroom.interfaces.rest.model.MiembroAulaResponse;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Conversions between the domain and the generated response models. */
final class AulaResponses {

  private AulaResponses() {}

  static AulaResponse aula(Aula aula) {
    return new AulaResponse(
        aula.id(),
        aula.anioLectivo(),
        aula.paraleloId(),
        aula.asignaturaId(),
        aula.docenteId(),
        aula.nombre(),
        aula.codigo(),
        AulaResponse.EstadoEnum.fromValue(aula.estado().name()),
        hora(aula.creadaEn()),
        hora(aula.actualizadaEn()));
  }

  static MiembroAulaResponse miembro(MiembroAula miembro) {
    return new MiembroAulaResponse(
            miembro.aulaId(),
            miembro.usuarioId(),
            MiembroAulaResponse.RolEnum.fromValue(miembro.rol().name()),
            MiembroAulaResponse.EstadoEnum.fromValue(miembro.estado().name()),
            hora(miembro.unidoEn()))
        .nombreVisible(miembro.nombreVisible())
        .retiradoEn(miembro.retiradoEn() == null ? null : hora(miembro.retiradoEn()));
  }

  private static OffsetDateTime hora(java.time.Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
