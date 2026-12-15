package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.port.out.AcademiaException;
import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import ec.edu.mentora.peo.interfaces.AcademicoController;
import ec.edu.mentora.peo.interfaces.ManejadorErroresAcademicos;
import ec.edu.mentora.peo.interfaces.rest.model.AcademicoVersionEsperada;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AcademicoControllerTest {
  @Test
  void mapsEveryPortErrorToHttpStatus() {
    var handler = new ManejadorErroresAcademicos();
    var expected =
        java.util.Map.of(
            AcademiaException.Reason.INVALID_INPUT, 400,
            AcademiaException.Reason.UNAUTHENTICATED, 401,
            AcademiaException.Reason.FORBIDDEN, 403,
            AcademiaException.Reason.NOT_FOUND, 404,
            AcademiaException.Reason.CONFLICT, 409,
            AcademiaException.Reason.UNAVAILABLE, 503,
            AcademiaException.Reason.DEADLINE, 503,
            AcademiaException.Reason.INTERNAL, 500);
    expected.forEach(
        (reason, status) ->
            assertThat(handler.fallaAcademica(new AcademiaException(reason)).getStatus())
                .isEqualTo(status));
  }

  @Test
  void forwardsVersionZeroWithoutDroppingPresence() {
    var port = mock(AcademiaPort.class);
    UUID id = UUID.randomUUID();
    when(port.activatePeriod(any()))
        .thenReturn(
            new AcademiaPort.Period(
                id.toString(),
                "P",
                "Period",
                "2027-01-01",
                "2027-12-31",
                AcademiaPort.PeriodState.PERIOD_STATE_ACTIVE,
                1));
    var response =
        new AcademicoController(port).activarPeriodoAcademico(id, new AcademicoVersionEsperada(0L));
    verify(port)
        .activatePeriod(new AcademiaPort.ActivatePeriodRequest(id.toString(), Optional.of(0L)));
    assertThat(response.getEstado().name()).isEqualTo("ACTIVO");
    assertThat(response.getVersion()).isEqualTo(1L);
  }

  @Test
  void pageAndHttpErrorsAreMappedWithoutRemoteDetails() throws Exception {
    var port = mock(AcademiaPort.class);
    when(port.listPeriods(any()))
        .thenReturn(new AcademiaPort.ListPeriodsResponse(List.of(), "next"));
    var mvc =
        MockMvcBuilders.standaloneSetup(new AcademicoController(port))
            .setControllerAdvice(new ManejadorErroresAcademicos())
            .build();
    mvc.perform(get("/v1/academico/periodos").param("tamano", "17").param("token", "prev"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.siguienteToken").value("next"));
    verify(port).listPeriods(new AcademiaPort.ListPeriodsRequest(17, "prev"));
    when(port.listPeriods(any()))
        .thenThrow(new AcademiaException(AcademiaException.Reason.CONFLICT));
    mvc.perform(get("/v1/academico/periodos"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Academic request could not be completed"));
  }
}
