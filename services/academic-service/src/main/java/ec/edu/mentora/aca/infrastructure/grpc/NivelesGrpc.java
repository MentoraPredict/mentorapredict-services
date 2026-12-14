package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.ActualizarNivelCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarNivelUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarNivelesUseCase;
import ec.edu.mentora.aca.application.port.in.CrearNivelCommand;
import ec.edu.mentora.aca.application.port.in.CrearNivelUseCase;
import ec.edu.mentora.aca.domain.EstadoNivelEducativo;
import ec.edu.mentora.contracts.academic.v1.CreateLevelRequest;
import ec.edu.mentora.contracts.academic.v1.EducationLevel;
import ec.edu.mentora.contracts.academic.v1.ListLevelsRequest;
import ec.edu.mentora.contracts.academic.v1.ListLevelsResponse;
import ec.edu.mentora.contracts.academic.v1.UpdateLevelRequest;
import io.grpc.stub.StreamObserver;
import java.util.Optional;

class NivelesGrpc extends PeriodosGrpc {
  record PuertosNivel(
      CrearNivelUseCase crear,
      ConsultarNivelesUseCase consultar,
      ActualizarNivelUseCase actualizar) {}

  private final PuertosNivel niveles;

  NivelesGrpc(CursoresAcademicosGrpc cursores, Puertos periodos, PuertosNivel niveles) {
    super(cursores, periodos);
    this.niveles = niveles;
  }

  @Override
  public void createLevel(CreateLevelRequest r, StreamObserver<EducationLevel> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.nivel(
                niveles
                    .crear()
                    .crear(new CrearNivelCommand(r.getCode(), r.getName(), r.getOrder()))));
  }

  @Override
  public void listLevels(ListLevelsRequest r, StreamObserver<ListLevelsResponse> o) {
    responder(
        o,
        () -> {
          var p =
              niveles
                  .consultar()
                  .pagina(pagina(r.getPageSize(), r.getPageToken(), "levels", Optional.empty()));
          var salida =
              ListLevelsResponse.newBuilder()
                  .setNextPageToken(siguiente(p, "levels", Optional.empty()));
          p.elementos().forEach(x -> salida.addLevels(MapeadorAcademicoGrpc.nivel(x)));
          return salida.build();
        });
  }

  @Override
  public void updateLevel(UpdateLevelRequest r, StreamObserver<EducationLevel> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.nivel(
                niveles
                    .actualizar()
                    .actualizar(
                        new ActualizarNivelCommand(
                            ValidacionAcademicaGrpc.id(r.getId()),
                            r.getCode(),
                            r.getName(),
                            r.getOrder(),
                            switch (r.getState()) {
                              case LEVEL_STATE_ACTIVE -> EstadoNivelEducativo.ACTIVO;
                              case LEVEL_STATE_INACTIVE -> EstadoNivelEducativo.INACTIVO;
                              default -> throw new IllegalArgumentException("Invalid level state");
                            }))));
  }
}
