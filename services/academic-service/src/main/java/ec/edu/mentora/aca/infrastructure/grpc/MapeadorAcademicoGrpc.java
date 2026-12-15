package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.domain.GradoCurso;
import ec.edu.mentora.aca.domain.NivelEducativo;
import ec.edu.mentora.aca.domain.ParaleloGrupo;
import ec.edu.mentora.aca.domain.PeriodoAcademico;
import ec.edu.mentora.contracts.academic.v1.Capacity;
import ec.edu.mentora.contracts.academic.v1.Course;
import ec.edu.mentora.contracts.academic.v1.CourseState;
import ec.edu.mentora.contracts.academic.v1.EducationLevel;
import ec.edu.mentora.contracts.academic.v1.Group;
import ec.edu.mentora.contracts.academic.v1.GroupState;
import ec.edu.mentora.contracts.academic.v1.LevelState;
import ec.edu.mentora.contracts.academic.v1.Period;
import ec.edu.mentora.contracts.academic.v1.PeriodState;

/** Maps academic domain values to the candidate transport contract. */
final class MapeadorAcademicoGrpc {
  private MapeadorAcademicoGrpc() {}

  static Period periodo(PeriodoAcademico p) {
    return Period.newBuilder()
        .setId(p.id().toString())
        .setCode(p.codigo().valor())
        .setName(p.nombre())
        .setStartDate(p.fechaInicio().toString())
        .setEndDate(p.fechaFin().toString())
        .setVersion(p.version())
        .setState(
            switch (p.estado()) {
              case PLANIFICADO -> PeriodState.PERIOD_STATE_PLANNED;
              case ACTIVO -> PeriodState.PERIOD_STATE_ACTIVE;
              case CERRADO -> PeriodState.PERIOD_STATE_CLOSED;
              case ANULADO -> PeriodState.PERIOD_STATE_CANCELLED;
            })
        .build();
  }

  static EducationLevel nivel(NivelEducativo n) {
    return EducationLevel.newBuilder()
        .setId(n.id().toString())
        .setCode(n.codigo().valor())
        .setName(n.nombre())
        .setOrder(n.orden())
        .setState(
            switch (n.estado()) {
              case ACTIVO -> LevelState.LEVEL_STATE_ACTIVE;
              case INACTIVO -> LevelState.LEVEL_STATE_INACTIVE;
            })
        .build();
  }

  static Course curso(GradoCurso c) {
    return Course.newBuilder()
        .setId(c.id().toString())
        .setLevelId(c.nivelEducativoId().toString())
        .setCode(c.codigo().valor())
        .setName(c.nombre())
        .setOrder(c.orden())
        .setState(
            switch (c.estado()) {
              case ACTIVO -> CourseState.COURSE_STATE_ACTIVE;
              case INACTIVO -> CourseState.COURSE_STATE_INACTIVE;
            })
        .build();
  }

  static Group grupo(ParaleloGrupo g) {
    return Group.newBuilder()
        .setId(g.id().toString())
        .setPeriodId(g.periodoAcademicoId().toString())
        .setCourseId(g.gradoCursoId().toString())
        .setCode(g.codigo().valor())
        .setVersion(g.version())
        .setCapacity(
            Capacity.newBuilder()
                .setTotal(g.cupo().capacidad())
                .setOccupied(g.cupo().ocupados())
                .build())
        .setState(
            switch (g.estado()) {
              case PLANIFICADO -> GroupState.GROUP_STATE_PLANNED;
              case ABIERTO -> GroupState.GROUP_STATE_OPEN;
              case CERRADO -> GroupState.GROUP_STATE_CLOSED;
            })
        .build();
  }
}
