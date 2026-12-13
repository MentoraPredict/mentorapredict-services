package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aca.application.DependenciasActivasException;
import ec.edu.mentora.aca.application.DuplicidadAcademicaException;
import ec.edu.mentora.aca.application.EstructuraAcademicaExcedeLimiteException;
import ec.edu.mentora.aca.application.RecursoAcademicoNoEncontradoException;
import ec.edu.mentora.aca.application.VersionPeriodoObsoletaException;
import io.grpc.Status;
import org.junit.jupiter.api.Test;

class FronteraAcademicaGrpcTest {
  @Test
  void traduceErroresSinDetallesInternos() {
    assertThat(
            CodigosAcademicosGrpc.traducir(new DuplicidadAcademicaException("secreto"))
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.ALREADY_EXISTS);
    assertThat(
            CodigosAcademicosGrpc.traducir(new DependenciasActivasException("secreto"))
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.FAILED_PRECONDITION);
    assertThat(
            CodigosAcademicosGrpc.traducir(new VersionPeriodoObsoletaException())
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.ABORTED);
    assertThat(
            CodigosAcademicosGrpc.traducir(new RecursoAcademicoNoEncontradoException("secreto"))
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.NOT_FOUND);
    assertThat(
            CodigosAcademicosGrpc.traducir(new EstructuraAcademicaExcedeLimiteException())
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
    assertThat(
            CodigosAcademicosGrpc.traducir(new IllegalArgumentException("secreto"))
                .getStatus()
                .getCode())
        .isEqualTo(Status.Code.INVALID_ARGUMENT);
    var desconocido = CodigosAcademicosGrpc.traducir(new IllegalStateException("secreto"));
    assertThat(desconocido.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
    assertThat(desconocido.getStatus().getDescription()).isNull();
  }

  @Test
  void validaVersionesYRechazaCursoresSinProteccion() {
    assertThat(ValidacionAcademicaGrpc.version(true, 0)).isZero();
    assertThatThrownBy(() -> ValidacionAcademicaGrpc.version(false, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ValidacionAcademicaGrpc.version(true, -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ValidacionAcademicaGrpc.primeraPagina(50, "token"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(ValidacionAcademicaGrpc.primeraPagina(0, "").tamano()).isEqualTo(50);
  }
}
