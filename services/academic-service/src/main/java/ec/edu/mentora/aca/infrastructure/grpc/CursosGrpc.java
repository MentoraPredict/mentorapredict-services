package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.ActualizarCursoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCursoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarCursosUseCase;
import ec.edu.mentora.aca.application.port.in.CrearCursoCommand;
import ec.edu.mentora.aca.application.port.in.CrearCursoUseCase;
import ec.edu.mentora.aca.domain.EstadoCurso;
import ec.edu.mentora.contracts.academic.v1.Course;
import ec.edu.mentora.contracts.academic.v1.CreateCourseRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.ListCoursesRequest;
import ec.edu.mentora.contracts.academic.v1.ListCoursesResponse;
import ec.edu.mentora.contracts.academic.v1.UpdateCourseRequest;
import io.grpc.stub.StreamObserver;
import java.util.Optional;

class CursosGrpc extends NivelesGrpc {
  record PuertosCurso(
      CrearCursoUseCase crear,
      ConsultarCursosUseCase consultar,
      ActualizarCursoUseCase actualizar) {}

  private final PuertosCurso cursos;

  CursosGrpc(
      CursoresAcademicosGrpc cursores,
      Puertos periodos,
      PuertosNivel niveles,
      PuertosCurso cursos) {
    super(cursores, periodos, niveles);
    this.cursos = cursos;
  }

  @Override
  public void createCourse(CreateCourseRequest r, StreamObserver<Course> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.curso(
                cursos
                    .crear()
                    .crear(
                        new CrearCursoCommand(
                            ValidacionAcademicaGrpc.id(r.getLevelId()),
                            r.getCode(),
                            r.getName(),
                            r.getOrder()))));
  }

  @Override
  public void getCourse(IdRequest r, StreamObserver<Course> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.curso(
                cursos.consultar().consultar(ValidacionAcademicaGrpc.id(r.getId()))));
  }

  @Override
  public void listCourses(ListCoursesRequest r, StreamObserver<ListCoursesResponse> o) {
    responder(
        o,
        () -> {
          var filtro =
              r.hasLevelId()
                  ? Optional.of(ValidacionAcademicaGrpc.id(r.getLevelId()))
                  : Optional.<java.util.UUID>empty();
          var solicitud = pagina(r.getPageSize(), r.getPageToken(), "courses", filtro);
          var p =
              filtro.isPresent()
                  ? cursos.consultar().paginaPorNivel(filtro.orElseThrow(), solicitud)
                  : cursos.consultar().pagina(solicitud);
          var salida =
              ListCoursesResponse.newBuilder().setNextPageToken(siguiente(p, "courses", filtro));
          p.elementos().forEach(x -> salida.addCourses(MapeadorAcademicoGrpc.curso(x)));
          return salida.build();
        });
  }

  @Override
  public void updateCourse(UpdateCourseRequest r, StreamObserver<Course> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.curso(
                cursos
                    .actualizar()
                    .actualizar(
                        new ActualizarCursoCommand(
                            ValidacionAcademicaGrpc.id(r.getId()),
                            ValidacionAcademicaGrpc.id(r.getLevelId()),
                            r.getCode(),
                            r.getName(),
                            r.getOrder(),
                            switch (r.getState()) {
                              case COURSE_STATE_ACTIVE -> EstadoCurso.ACTIVO;
                              case COURSE_STATE_INACTIVE -> EstadoCurso.INACTIVO;
                              default -> throw new IllegalArgumentException("Invalid course state");
                            }))));
  }
}
