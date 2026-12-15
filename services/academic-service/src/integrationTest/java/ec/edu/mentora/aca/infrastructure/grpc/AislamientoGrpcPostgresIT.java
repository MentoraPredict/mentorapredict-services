package ec.edu.mentora.aca.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.contracts.academic.v1.AcademicServiceGrpc;
import ec.edu.mentora.contracts.academic.v1.CreateLevelRequest;
import ec.edu.mentora.contracts.academic.v1.CreatePeriodRequest;
import ec.edu.mentora.contracts.academic.v1.IdRequest;
import ec.edu.mentora.contracts.academic.v1.ListLevelsRequest;
import ec.edu.mentora.contracts.academic.v1.ListLevelsResponse;
import io.grpc.Status;
import org.junit.jupiter.api.Test;

class AislamientoGrpcPostgresIT extends BaseGrpcPostgresIT {
  @Test
  void tenantsSeparanLecturasEscriturasYCursores() {
    var a = clienteA();
    var b = clienteB();
    var periodo =
        a.createPeriod(
            CreatePeriodRequest.newBuilder()
                .setCode("P")
                .setName("Periodo")
                .setStartDate("2027-01-01")
                .setEndDate("2027-12-31")
                .build());
    a.createLevel(nivel("A", 1));
    a.createLevel(nivel("B", 2));
    var pagina = a.listLevels(ListLevelsRequest.newBuilder().setPageSize(1).build());
    assertThat(pagina.getNextPageToken()).isNotBlank();
    comprobarPaginaSiguiente(a, pagina);
    assertThat(b.listLevels(ListLevelsRequest.getDefaultInstance()).getLevelsCount()).isZero();
    b.createLevel(nivel("A", 1));
    assertThat(b.listLevels(ListLevelsRequest.getDefaultInstance()).getLevelsCount()).isEqualTo(1);
    assertThatThrownBy(() -> b.getPeriod(IdRequest.newBuilder().setId(periodo.getId()).build()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode()).isEqualTo(Status.Code.NOT_FOUND));
    assertThatThrownBy(
            () ->
                b.listLevels(
                    ListLevelsRequest.newBuilder()
                        .setPageSize(1)
                        .setPageToken(pagina.getNextPageToken())
                        .build()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.INVALID_ARGUMENT));
    assertThatThrownBy(() -> b.createPeriod(CreatePeriodRequest.getDefaultInstance()))
        .satisfies(
            error ->
                assertThat(Status.fromThrowable(error).getCode())
                    .isEqualTo(Status.Code.PERMISSION_DENIED));
  }

  private static void comprobarPaginaSiguiente(
      AcademicServiceGrpc.AcademicServiceBlockingStub cliente, ListLevelsResponse pagina) {
    var siguiente =
        cliente.listLevels(
            ListLevelsRequest.newBuilder()
                .setPageSize(1)
                .setPageToken(pagina.getNextPageToken())
                .build());
    assertThat(siguiente.getLevelsCount()).isEqualTo(1);
    assertThat(siguiente.getLevels(0).getId()).isNotEqualTo(pagina.getLevels(0).getId());
  }

  private static CreateLevelRequest nivel(String codigo, int orden) {
    return CreateLevelRequest.newBuilder().setCode(codigo).setName("Nivel").setOrder(orden).build();
  }
}
