package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.port.in.ActivarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.ActualizarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.AnularPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.CerrarPeriodoUseCase;
import ec.edu.mentora.aca.application.port.in.ConsultarPeriodosUseCase;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoCommand;
import ec.edu.mentora.aca.application.port.in.CrearPeriodoUseCase;
import ec.edu.mentora.contracts.academic.v1.ActivatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.CancelPeriodRequest;
import ec.edu.mentora.contracts.academic.v1.ClosePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.ListPeriodsRequest;
import ec.edu.mentora.contracts.academic.v1.ListPeriodsResponse;
import ec.edu.mentora.contracts.academic.v1.Period;
import ec.edu.mentora.contracts.academic.v1.UpdatePeriodRequest;
import io.grpc.stub.StreamObserver;
import java.util.Optional;

class PeriodosGrpc extends RespuestaAcademicaGrpc {
  record Puertos(
      CrearPeriodoUseCase crear,
      ConsultarPeriodosUseCase consultar,
      ActualizarPeriodoUseCase actualizar,
      ActivarPeriodoUseCase activar,
      CerrarPeriodoUseCase cerrar,
      AnularPeriodoUseCase anular) {}

  private final Puertos periodos;

  PeriodosGrpc(CursoresAcademicosGrpc cursores, Puertos periodos) {
    super(cursores);
    this.periodos = periodos;
  }

  @Override
  public void createPeriod(CreatePeriodRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos
                    .crear()
                    .crear(
                        new CrearPeriodoCommand(
                            r.getCode(),
                            r.getName(),
                            ValidacionAcademicaGrpc.fecha(r.getStartDate()),
                            ValidacionAcademicaGrpc.fecha(r.getEndDate())))));
  }

  @Override
  public void getPeriod(IdRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos.consultar().consultar(ValidacionAcademicaGrpc.id(r.getId()))));
  }

  @Override
  public void listPeriods(ListPeriodsRequest r, StreamObserver<ListPeriodsResponse> o) {
    responder(
        o,
        () -> {
          var p =
              periodos
                  .consultar()
                  .pagina(pagina(r.getPageSize(), r.getPageToken(), "periods", Optional.empty()));
          var salida =
              ListPeriodsResponse.newBuilder()
                  .setNextPageToken(siguiente(p, "periods", Optional.empty()));
          p.elementos().forEach(x -> salida.addPeriods(MapeadorAcademicoGrpc.periodo(x)));
          return salida.build();
        });
  }

  @Override
  public void updatePeriod(UpdatePeriodRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos
                    .actualizar()
                    .actualizar(
                        new ActualizarPeriodoCommand(
                            ValidacionAcademicaGrpc.id(r.getId()),
                            r.getCode(),
                            r.getName(),
                            ValidacionAcademicaGrpc.fecha(r.getStartDate()),
                            ValidacionAcademicaGrpc.fecha(r.getEndDate()),
                            ValidacionAcademicaGrpc.version(
                                r.hasExpectedVersion(), r.getExpectedVersion())))));
  }

  @Override
  public void activatePeriod(ActivatePeriodRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos
                    .activar()
                    .activar(
                        ValidacionAcademicaGrpc.id(r.getId()),
                        ValidacionAcademicaGrpc.version(
                            r.hasExpectedVersion(), r.getExpectedVersion()))));
  }

  @Override
  public void closePeriod(ClosePeriodRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos
                    .cerrar()
                    .ejecutar(
                        ValidacionAcademicaGrpc.id(r.getId()),
                        ValidacionAcademicaGrpc.version(
                            r.hasExpectedVersion(), r.getExpectedVersion()))));
  }

  @Override
  public void cancelPeriod(CancelPeriodRequest r, StreamObserver<Period> o) {
    responder(
        o,
        () ->
            MapeadorAcademicoGrpc.periodo(
                periodos
                    .anular()
                    .ejecutar(
                        ValidacionAcademicaGrpc.id(r.getId()),
                        ValidacionAcademicaGrpc.version(
                            r.hasExpectedVersion(), r.getExpectedVersion()))));
  }
}
