package ec.edu.mentora.aca.infrastructure.grpc;

import ec.edu.mentora.aca.application.CambioConcurrenteException;
import ec.edu.mentora.aca.application.DependenciasActivasException;
import ec.edu.mentora.aca.application.DuplicidadAcademicaException;
import ec.edu.mentora.aca.application.EstadoAcademicoIncompatibleException;
import ec.edu.mentora.aca.application.EstadoGrupoIncompatibleException;
import ec.edu.mentora.aca.application.EstadoPeriodoIncompatibleException;
import ec.edu.mentora.aca.application.EstructuraAcademicaExcedeLimiteException;
import ec.edu.mentora.aca.application.RecursoAcademicoNoEncontradoException;
import ec.edu.mentora.aca.application.VersionGrupoObsoletaException;
import ec.edu.mentora.aca.application.VersionPeriodoObsoletaException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;

/** Maps known failures without disclosing exception details. */
final class CodigosAcademicosGrpc {
  private CodigosAcademicosGrpc() {}

  static StatusRuntimeException traducir(RuntimeException error) {
    Status status;
    if (error instanceof DuplicidadAcademicaException) {
      status = Status.ALREADY_EXISTS;
    } else if (esCambioConcurrente(error)) {
      status = Status.ABORTED;
    } else if (esPrecondicionIncumplida(error)) {
      status = Status.FAILED_PRECONDITION;
    } else if (error instanceof RecursoAcademicoNoEncontradoException) {
      status = Status.NOT_FOUND;
    } else if (error instanceof EstructuraAcademicaExcedeLimiteException) {
      status = Status.RESOURCE_EXHAUSTED;
    } else if (error instanceof IllegalArgumentException) {
      status = Status.INVALID_ARGUMENT;
    } else {
      status = Status.INTERNAL;
    }
    return status.asRuntimeException();
  }

  private static boolean esCambioConcurrente(RuntimeException error) {
    return error instanceof VersionPeriodoObsoletaException
        || error instanceof VersionGrupoObsoletaException
        || error instanceof CambioConcurrenteException;
  }

  private static boolean esPrecondicionIncumplida(RuntimeException error) {
    return error instanceof DependenciasActivasException
        || error instanceof EstadoAcademicoIncompatibleException
        || error instanceof EstadoGrupoIncompatibleException
        || error instanceof EstadoPeriodoIncompatibleException;
  }
}
