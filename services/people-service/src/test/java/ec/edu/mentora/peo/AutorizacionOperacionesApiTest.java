package ec.edu.mentora.peo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.application.port.in.PerfilesUseCase;
import ec.edu.mentora.peo.application.port.in.VinculosUseCase;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AutorizacionOperacionesApiTest extends ContextoPersonasApi {
  private static final UUID PERSONA = UUID.fromString("018f0000-0000-7000-8000-000000000001");
  private static final UUID REPRESENTANTE = UUID.fromString("018f0000-0000-7000-8000-000000000002");
  private static final String CIFRADOS = "{\"datosCifrados\":\"YQ==\"}";
  private static final String PERFIL = "{\"codigoInstitucional\":\"codigo\"}";
  private static final String VINCULO =
      "{\"representanteId\":\"" + REPRESENTANTE + "\",\"tipo\":\"MADRE\"}";

  @MockitoBean private PerfilesUseCase perfiles;
  @MockitoBean private VinculosUseCase vinculos;

  @Test
  void protegeCadaOperacionYPermiteLosTresRolesInstitucionales() throws Exception {
    var persona = new PersonaResumen(PERSONA, EstadoPersona.ACTIVA, Set.of());
    var vinculo =
        new VinculoEstudianteRepresentante(
            PERSONA, REPRESENTANTE, VinculoEstudianteRepresentante.TipoVinculo.MADRE, false);
    when(gestion().listar(any())).thenReturn(new PaginaPersonas(List.of(), 0, 20, 0, 0));
    when(gestion().crear(any())).thenReturn(persona);
    when(gestion().consultar(any())).thenReturn(persona);
    when(gestion().actualizar(any(), any())).thenReturn(persona);
    when(perfiles.estudiante(any(), anyString())).thenReturn(persona);
    when(perfiles.docente(any(), anyString())).thenReturn(persona);
    when(perfiles.representante(any())).thenReturn(persona);
    when(vinculos.consultar(any())).thenReturn(List.of(vinculo));
    when(vinculos.asociar(any(), any(), any(), anyBoolean())).thenReturn(vinculo);

    for (int operacion = 0; operacion < 9; operacion++) {
      mvc().perform(solicitud(operacion)).andExpect(status().isUnauthorized());
      mvc()
          .perform(
              solicitud(operacion)
                  .with(
                      jwt()
                          .authorities(new SimpleGrantedAuthority("ROLE_EST"))
                          .jwt(token -> token.claim("tid", PERSONA.toString()))))
          .andExpect(status().isForbidden());
      for (String rol : List.of("ADM", "AUT", "SEC")) {
        int esperado = operacion == 1 || operacion == 8 ? 201 : 200;
        mvc()
            .perform(
                solicitud(operacion)
                    .with(
                        jwt()
                            .authorities(new SimpleGrantedAuthority("ROLE_" + rol))
                            .jwt(token -> token.claim("tid", PERSONA.toString()))))
            .andExpect(status().is(esperado));
      }
    }
  }

  private MockHttpServletRequestBuilder solicitud(int operacion) {
    String persona = "/v1/personas/" + PERSONA;
    return switch (operacion) {
      case 0 -> get("/v1/personas");
      case 1 -> post("/v1/personas").contentType(MediaType.APPLICATION_JSON).content(CIFRADOS);
      case 2 -> get(persona);
      case 3 -> put(persona).contentType(MediaType.APPLICATION_JSON).content(CIFRADOS);
      case 4 ->
          put(persona + "/perfiles/estudiante")
              .contentType(MediaType.APPLICATION_JSON)
              .content(PERFIL);
      case 5 ->
          put(persona + "/perfiles/docente")
              .contentType(MediaType.APPLICATION_JSON)
              .content(PERFIL);
      case 6 -> put(persona + "/perfiles/representante");
      case 7 -> get(persona + "/representantes");
      case 8 ->
          post(persona + "/representantes")
              .contentType(MediaType.APPLICATION_JSON)
              .content(VINCULO);
      default -> throw new IllegalArgumentException("Operación desconocida");
    };
  }
}
