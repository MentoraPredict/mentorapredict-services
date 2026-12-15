package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.AbrirGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarCupoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarGrupoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarEstructuraAcademicaUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarGruposUseCase;
import ec.edu.mentora.aca.application.port.in.CrearGrupoCommand;
import ec.edu.mentora.aca.application.port.in.CrearGrupoUseCase;
import ec.edu.mentora.contracts.academic.v1.AcademicStructure;
import ec.edu.mentora.contracts.academic.v1.CloseGroupRequest;
import ec.edu.mentora.contracts.academic.v1.CreateGroupRequest;
import ec.edu.mentora.contracts.academic.v1.EmptyRequest;
import ec.edu.mentora.contracts.academic.v1.Group;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.ListGroupsRequest;
import ec.edu.mentora.contracts.academic.v1.ListGroupsResponse;
import ec.edu.mentora.contracts.academic.v1.OpenGroupRequest;
import ec.edu.mentora.contracts.academic.v1.UpdateCapacityRequest;
import io.grpc.stub.StreamObserver;
import java.util.Optional;

final class GruposGrpc extends CursosGrpc {
  record PuertosGrupo(
      CrearGrupoUseCase crear,
      ConsultarGruposUseCase consultar,
      ActualizarCupoUseCase capacidad,
      AbrirGrupoUseCase abrir,
      CerrarGrupoUseCase cerrar,
      ConsultarEstructuraAcademicaUseCase estructura) {}

  private final PuertosGrupo grupos;

  record Catalogo(
      Puertos periodos, PuertosNivel niveles, PuertosCurso cursos, PuertosGrupo grupos) {}

  GruposGrpc(CursoresAcademicosGrpc cursores, Catalogo catalogo) {
    super(cursores, catalogo.periodos(), catalogo.niveles(), catalogo.cursos());
    this.grupos = catalogo.grupos();
  }

  @Override
  public void createGroup(CreateGroupRequest r, StreamObserver<Group> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.grupo(
                grupos
                    .crear()
                    .crear(
                        new CrearGrupoCommand(
                            ValidacionAcademicaGrpc.id(r.getPeriodId()),
                            ValidacionAcademicaGrpc.id(r.getCourseId()),
                            r.getCode(),
                            r.getCapacity()))));
  }

  @Override
  public void getGroup(IdRequest r, StreamObserver<Group> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.grupo(
                grupos.consultar().consultar(ValidacionAcademicaGrpc.id(r.getId()))));
  }

  @Override
  public void listGroups(ListGroupsRequest r, StreamObserver<ListGroupsResponse> o) {
    responder(
        o,
        () -> {
          var filtro =
              r.hasPeriodId()
                  ? Optional.of(ValidacionAcademicaGrpc.id(r.getPeriodId()))
                  : Optional.<java.util.UUID>empty();
          var solicitud = pagina(r.getPageSize(), r.getPageToken(), "groups", filtro);
          var p =
              filtro.isPresent()
                  ? grupos.consultar().paginaPorPeriodo(filtro.orElseThrow(), solicitud)
                  : grupos.consultar().pagina(solicitud);
          var salida =
              ListGroupsResponse.newBuilder().setNextPageToken(siguiente(p, "groups", filtro));
          p.elementos().forEach(x -> salida.addGroups(MapeadorAcademicoGrpc.grupo(x)));
          return salida.build();
        });
  }

  @Override
  public void openGroup(OpenGroupRequest r, StreamObserver<Group> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.grupo(
                grupos
                    .abrir()
                    .ejecutar(
                        ValidacionAcademicaGrpc.id(r.getId()),
                        ValidacionAcademicaGrpc.version(
                            r.hasExpectedVersion(), r.getExpectedVersion()))));
  }

  @Override
  public void closeGroup(CloseGroupRequest r, StreamObserver<Group> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.grupo(
                grupos
                    .cerrar()
                    .ejecutar(
                        ValidacionAcademicaGrpc.id(r.getId()),
                        ValidacionAcademicaGrpc.version(
                            r.hasExpectedVersion(), r.getExpectedVersion()))));
  }

  @Override
  public void updateCapacity(UpdateCapacityRequest r, StreamObserver<Group> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.grupo(
                grupos
                    .capacidad()
                    .actualizar(
                        new ActualizarCupoCommand(
                            ValidacionAcademicaGrpc.id(r.getGroupId()),
                            r.getCapacity(),
                            ValidacionAcademicaGrpc.version(
                                r.hasExpectedVersion(), r.getExpectedVersion())))));
  }

  @Override
  public void getAcademicStructure(EmptyRequest r, StreamObserver<AcademicStructure> o) {
    responder(
        o,
        () -> {
          var estructura = grupos.estructura().consultar();
          var salida = AcademicStructure.newBuilder();
          estructura.periodos().forEach(x -> salida.addPeriods(MapeadorAcademicoGrpc.periodo(x)));
          estructura.niveles().forEach(x -> salida.addLevels(MapeadorAcademicoGrpc.nivel(x)));
          estructura.cursos().forEach(x -> salida.addCourses(MapeadorAcademicoGrpc.curso(x)));
          estructura.grupos().forEach(x -> salida.addGroups(MapeadorAcademicoGrpc.grupo(x)));
          return salida.build();
        });
  }
}
