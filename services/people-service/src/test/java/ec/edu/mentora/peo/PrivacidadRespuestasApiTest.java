package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.port.in.PerfilesUseCase;
import ec.edu.mentora.peo.application.port.in.VinculosUseCase;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class PrivacidadRespuestasApiTest extends ContextoPersonasApi {
  private static final UUID PERSONA = UUID.fromString("018f0000-0000-7000-8000-000000000001");
  private static final UUID REPRESENTANTE = UUID.fromString("018f0000-0000-7000-8000-000000000002");
  private static final String MARCADOR = "SINTETICO_DATO_PRIVADO_497";
  private static final String CIFRADO =
      Base64.getEncoder()
          .encodeToString(MARCADOR.getBytes(java.nio.charset.StandardCharsets.UTF_8));

  @MockitoBean private PerfilesUseCase perfiles;
  @MockitoBean private VinculosUseCase vinculos;

  @Test
  void escriturasPerfilesYVinculosNoExponenDatosPersonales() throws Exception {
    prepararRespuestas();
    for (int operacion = 0; operacion < 7; operacion++) {
      var respuesta =
          mvc()
              .perform(
                  solicitud(operacion)
                      .with(
                          jwt()
                              .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
                              .jwt(token -> token.claim("tid", PERSONA.toString()))))
              .andReturn()
              .getResponse();
      assertThat(respuesta.getStatus()).isEqualTo(operacion == 0 || operacion == 6 ? 201 : 200);
      assertThat(respuesta.getContentAsString())
          .doesNotContain(
              MARCADOR,
              CIFRADO,
              "datosCifrados",
              "nombre",
              "apellido",
              "cedula",
              "direccion",
              "email");
    }
  }

  @Test
  void errorDeValidacionNoReflejaElValorSensible() throws Exception {
    String codigo = MARCADOR.repeat(4);
    var respuesta =
        mvc()
            .perform(
                put("/v1/personas/{id}/perfiles/estudiante", PERSONA)
                    .with(
                        jwt()
                            .authorities(new SimpleGrantedAuthority("ROLE_ADM"))
                            .jwt(token -> token.claim("tid", PERSONA.toString())))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"codigoInstitucional\":\"" + codigo + "\"}"))
            .andReturn()
            .getResponse();
    assertThat(respuesta.getStatus()).isEqualTo(400);
    assertThat(respuesta.getContentAsString())
        .doesNotContain(MARCADOR, "codigoInstitucional", "Exception", "stackTrace", "SELECT ");
  }

  private void prepararRespuestas() {
    var persona = new PersonaResumen(PERSONA, EstadoPersona.ACTIVA, Set.of("ESTUDIANTE"));
    var vinculo =
        new VinculoEstudianteRepresentante(
            PERSONA, REPRESENTANTE, VinculoEstudianteRepresentante.TipoVinculo.MADRE, false);
    when(gestion().crear(any())).thenReturn(persona);
    when(gestion().actualizar(any(), any())).thenReturn(persona);
    when(perfiles.estudiante(any(), anyString())).thenReturn(persona);
    when(perfiles.docente(any(), anyString())).thenReturn(persona);
    when(perfiles.representante(any())).thenReturn(persona);
    when(vinculos.consultar(any())).thenReturn(List.of(vinculo));
    when(vinculos.asociar(any(), any(), any(), anyBoolean())).thenReturn(vinculo);
  }

  private MockHttpServletRequestBuilder solicitud(int operacion) {
    String ruta = "/v1/personas/" + PERSONA;
    String datos = "{\"datosCifrados\":\"" + CIFRADO + "\"}";
    String perfil = "{\"codigoInstitucional\":\"" + MARCADOR + "\"}";
    return switch (operacion) {
      case 0 -> post("/v1/personas").contentType(MediaType.APPLICATION_JSON).content(datos);
      case 1 -> put(ruta).contentType(MediaType.APPLICATION_JSON).content(datos);
      case 2 ->
          put(ruta + "/perfiles/estudiante")
              .contentType(MediaType.APPLICATION_JSON)
              .content(perfil);
      case 3 ->
          put(ruta + "/perfiles/docente").contentType(MediaType.APPLICATION_JSON).content(perfil);
      case 4 -> put(ruta + "/perfiles/representante");
      case 5 -> get(ruta + "/representantes");
      case 6 ->
          post(ruta + "/representantes")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"representanteId\":\"" + REPRESENTANTE + "\",\"tipo\":\"MADRE\"}");
      default -> throw new IllegalArgumentException("Operación desconocida");
    };
  }
}
