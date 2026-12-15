package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import ec.edu.mentora.peo.interfaces.rest.api.AcademicoApi;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoActualizarCupo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoActualizarCurso;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoActualizarNivel;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoActualizarPeriodo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCrearCurso;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCrearNivel;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCrearParalelo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCrearPeriodo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoCurso;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoEstructura;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoNivel;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPaginaCursos;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPaginaNiveles;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPaginaParalelos;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPaginaPeriodos;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoParalelo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoPeriodo;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoVersionEsperada;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Contract-only facade: no academic permission has been approved yet. */
@RestController
@ConditionalOnProperty(name = "peo.academia.rest.enabled", havingValue = "true")
@PreAuthorize("denyAll()")
public class AcademicoController implements AcademicoApi {
  private final AcademiaPort academia;

  public AcademicoController(AcademiaPort academia) {
    this.academia = academia;
  }

  private static int size(@Nullable Integer value) {
    return value == null ? 0 : value;
  }

  private static String token(@Nullable String value) {
    return value == null ? "" : value;
  }

  private static Optional<String> id(@Nullable UUID value) {
    return Optional.ofNullable(value).map(UUID::toString);
  }

  @Override
  public AcademicoParalelo abrirParaleloAcademico(UUID id, AcademicoVersionEsperada b) {
    return MapeadorAcademicoRest.paralelo(
        academia.openGroup(
            new AcademiaPort.OpenGroupRequest(id.toString(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoPeriodo activarPeriodoAcademico(UUID id, AcademicoVersionEsperada b) {
    return MapeadorAcademicoRest.periodo(
        academia.activatePeriod(
            new AcademiaPort.ActivatePeriodRequest(
                id.toString(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoParalelo actualizarCupoAcademico(UUID id, AcademicoActualizarCupo b) {
    return MapeadorAcademicoRest.paralelo(
        academia.updateCapacity(
            new AcademiaPort.UpdateCapacityRequest(
                id.toString(), b.getCupo(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoCurso actualizarCursoAcademico(UUID id, AcademicoActualizarCurso b) {
    return MapeadorAcademicoRest.curso(
        academia.updateCourse(
            new AcademiaPort.UpdateCourseRequest(
                id.toString(),
                b.getNivelId().toString(),
                b.getCodigo(),
                b.getNombre(),
                b.getOrden(),
                switch (b.getEstado()) {
                  case ACTIVO -> AcademiaPort.CourseState.COURSE_STATE_ACTIVE;
                  case INACTIVO -> AcademiaPort.CourseState.COURSE_STATE_INACTIVE;
                })));
  }

  @Override
  public AcademicoNivel actualizarNivelAcademico(UUID id, AcademicoActualizarNivel b) {
    return MapeadorAcademicoRest.nivel(
        academia.updateLevel(
            new AcademiaPort.UpdateLevelRequest(
                id.toString(),
                b.getCodigo(),
                b.getNombre(),
                b.getOrden(),
                switch (b.getEstado()) {
                  case ACTIVO -> AcademiaPort.LevelState.LEVEL_STATE_ACTIVE;
                  case INACTIVO -> AcademiaPort.LevelState.LEVEL_STATE_INACTIVE;
                })));
  }

  @Override
  public AcademicoPeriodo actualizarPeriodoAcademico(UUID id, AcademicoActualizarPeriodo b) {
    return MapeadorAcademicoRest.periodo(
        academia.updatePeriod(
            new AcademiaPort.UpdatePeriodRequest(
                id.toString(),
                b.getCodigo(),
                b.getNombre(),
                b.getFechaInicio().toString(),
                b.getFechaFin().toString(),
                Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoPeriodo anularPeriodoAcademico(UUID id, AcademicoVersionEsperada b) {
    return MapeadorAcademicoRest.periodo(
        academia.cancelPeriod(
            new AcademiaPort.CancelPeriodRequest(
                id.toString(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoParalelo cerrarParaleloAcademico(UUID id, AcademicoVersionEsperada b) {
    return MapeadorAcademicoRest.paralelo(
        academia.closeGroup(
            new AcademiaPort.CloseGroupRequest(
                id.toString(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  public AcademicoPeriodo cerrarPeriodoAcademico(UUID id, AcademicoVersionEsperada b) {
    return MapeadorAcademicoRest.periodo(
        academia.closePeriod(
            new AcademiaPort.ClosePeriodRequest(
                id.toString(), Optional.of(b.getVersionEsperada()))));
  }

  @Override
  @PreAuthorize("@politicaAcademicaPeo.permite(authentication, 'consultarEstructuraAcademica')")
  public AcademicoEstructura consultarEstructuraAcademica() {
    return MapeadorAcademicoRest.estructura(academia.getAcademicStructure());
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  public AcademicoCurso crearCursoAcademico(AcademicoCrearCurso b) {
    return MapeadorAcademicoRest.curso(
        academia.createCourse(
            new AcademiaPort.CreateCourseRequest(
                b.getNivelId().toString(), b.getCodigo(), b.getNombre(), b.getOrden())));
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  public AcademicoNivel crearNivelAcademico(AcademicoCrearNivel b) {
    return MapeadorAcademicoRest.nivel(
        academia.createLevel(
            new AcademiaPort.CreateLevelRequest(b.getCodigo(), b.getNombre(), b.getOrden())));
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  public AcademicoParalelo crearParaleloAcademico(AcademicoCrearParalelo b) {
    return MapeadorAcademicoRest.paralelo(
        academia.createGroup(
            new AcademiaPort.CreateGroupRequest(
                b.getPeriodoId().toString(),
                b.getCursoId().toString(),
                b.getCodigo(),
                b.getCupo())));
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  public AcademicoPeriodo crearPeriodoAcademico(AcademicoCrearPeriodo b) {
    return MapeadorAcademicoRest.periodo(
        academia.createPeriod(
            new AcademiaPort.CreatePeriodRequest(
                b.getCodigo(),
                b.getNombre(),
                b.getFechaInicio().toString(),
                b.getFechaFin().toString())));
  }

  @Override
  public AcademicoPaginaCursos listarCursosAcademicos(
      @Nullable Integer tamano, @Nullable String token, @Nullable UUID nivelId) {
    return paginaCursos(
        academia.listCourses(
            new AcademiaPort.ListCoursesRequest(id(nivelId), size(tamano), token(token))));
  }

  @Override
  public AcademicoPaginaNiveles listarNivelesAcademicos(
      @Nullable Integer tamano, @Nullable String token) {
    return paginaNiveles(
        academia.listLevels(new AcademiaPort.ListLevelsRequest(size(tamano), token(token))));
  }

  @Override
  public AcademicoPaginaParalelos listarParalelosAcademicos(
      @Nullable Integer tamano, @Nullable String token, @Nullable UUID periodoId) {
    return paginaParalelos(
        academia.listGroups(
            new AcademiaPort.ListGroupsRequest(id(periodoId), size(tamano), token(token))));
  }

  @Override
  @PreAuthorize("@politicaAcademicaPeo.permite(authentication, 'listarPeriodosAcademicos')")
  public AcademicoPaginaPeriodos listarPeriodosAcademicos(
      @Nullable Integer tamano, @Nullable String token) {
    return paginaPeriodos(
        academia.listPeriods(new AcademiaPort.ListPeriodsRequest(size(tamano), token(token))));
  }

  @Override
  public AcademicoCurso obtenerCursoAcademico(UUID id) {
    return MapeadorAcademicoRest.curso(academia.getCourse(id.toString()));
  }

  @Override
  public AcademicoParalelo obtenerParaleloAcademico(UUID id) {
    return MapeadorAcademicoRest.paralelo(academia.getGroup(id.toString()));
  }

  @Override
  @PreAuthorize("@politicaAcademicaPeo.permite(authentication, 'obtenerPeriodoAcademico')")
  public AcademicoPeriodo obtenerPeriodoAcademico(UUID id) {
    return MapeadorAcademicoRest.periodo(academia.getPeriod(id.toString()));
  }

  private static AcademicoPaginaCursos paginaCursos(AcademiaPort.ListCoursesResponse p) {
    return new AcademicoPaginaCursos(
        p.courses().stream().map(MapeadorAcademicoRest::curso).toList(), p.nextPageToken());
  }

  private static AcademicoPaginaNiveles paginaNiveles(AcademiaPort.ListLevelsResponse p) {
    return new AcademicoPaginaNiveles(
        p.levels().stream().map(MapeadorAcademicoRest::nivel).toList(), p.nextPageToken());
  }

  private static AcademicoPaginaParalelos paginaParalelos(AcademiaPort.ListGroupsResponse p) {
    return new AcademicoPaginaParalelos(
        p.groups().stream().map(MapeadorAcademicoRest::paralelo).toList(), p.nextPageToken());
  }

  private static AcademicoPaginaPeriodos paginaPeriodos(AcademiaPort.ListPeriodsResponse p) {
    return new AcademicoPaginaPeriodos(
        p.periods().stream().map(MapeadorAcademicoRest::periodo).toList(), p.nextPageToken());
  }
}
