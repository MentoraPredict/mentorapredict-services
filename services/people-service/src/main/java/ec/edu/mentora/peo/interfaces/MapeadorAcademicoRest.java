package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCupo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCurso;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoEstructura;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoNivel;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoParalelo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPeriodo;
import java.time.LocalDate;
import java.util.UUID;

/** Maps transport values; ACA remains the source of academic rules. */
final class MapeadorAcademicoRest {
  private MapeadorAcademicoRest() {}

  static AcademicoPeriodo periodo(AcademiaPort.Period p) {
    try {
      return new AcademicoPeriodo(
          UUID.fromString(p.id()),
          p.code(),
          p.name(),
          LocalDate.parse(p.startDate()),
          LocalDate.parse(p.endDate()),
          switch (p.state()) {
            case PERIOD_STATE_PLANNED -> AcademicoPeriodo.EstadoEnum.PLANIFICADO;
            case PERIOD_STATE_ACTIVE -> AcademicoPeriodo.EstadoEnum.ACTIVO;
            case PERIOD_STATE_CLOSED -> AcademicoPeriodo.EstadoEnum.CERRADO;
            case PERIOD_STATE_CANCELLED -> AcademicoPeriodo.EstadoEnum.ANULADO;
            default -> throw invalidResponse();
          },
          p.version());

    } catch (IllegalArgumentException ex) {
      throw invalidResponse();
    }
  }

  static AcademicoNivel nivel(AcademiaPort.EducationLevel n) {
    try {
      return new AcademicoNivel(
          UUID.fromString(n.id()),
          n.code(),
          n.name(),
          n.order(),
          switch (n.state()) {
            case LEVEL_STATE_ACTIVE -> AcademicoNivel.EstadoEnum.ACTIVO;
            case LEVEL_STATE_INACTIVE -> AcademicoNivel.EstadoEnum.INACTIVO;
            default -> throw invalidResponse();
          });

    } catch (IllegalArgumentException ex) {
      throw invalidResponse();
    }
  }

  static AcademicoCurso curso(AcademiaPort.Course c) {
    try {
      return new AcademicoCurso(
          UUID.fromString(c.id()),
          UUID.fromString(c.levelId()),
          c.code(),
          c.name(),
          c.order(),
          switch (c.state()) {
            case COURSE_STATE_ACTIVE -> AcademicoCurso.EstadoEnum.ACTIVO;
            case COURSE_STATE_INACTIVE -> AcademicoCurso.EstadoEnum.INACTIVO;
            default -> throw invalidResponse();
          });

    } catch (IllegalArgumentException ex) {
      throw invalidResponse();
    }
  }

  static AcademicoParalelo paralelo(AcademiaPort.Group g) {
    try {
      return new AcademicoParalelo(
          UUID.fromString(g.id()),
          UUID.fromString(g.periodId()),
          UUID.fromString(g.courseId()),
          g.code(),
          new AcademicoCupo(g.capacity().total(), g.capacity().occupied()),
          switch (g.state()) {
            case GROUP_STATE_PLANNED -> AcademicoParalelo.EstadoEnum.PLANIFICADO;
            case GROUP_STATE_OPEN -> AcademicoParalelo.EstadoEnum.ABIERTO;
            case GROUP_STATE_CLOSED -> AcademicoParalelo.EstadoEnum.CERRADO;
            default -> throw invalidResponse();
          },
          g.version());

    } catch (IllegalArgumentException ex) {
      throw invalidResponse();
    }
  }

  static AcademicoEstructura estructura(AcademiaPort.AcademicStructure s) {
    return new AcademicoEstructura(
        s.periods().stream().map(MapeadorAcademicoRest::periodo).toList(),
        s.levels().stream().map(MapeadorAcademicoRest::nivel).toList(),
        s.courses().stream().map(MapeadorAcademicoRest::curso).toList(),
        s.groups().stream().map(MapeadorAcademicoRest::paralelo).toList());
  }

  static AcademiaException invalidResponse() {
    return new AcademiaException(AcademiaException.Reason.INTERNAL);
  }
}
