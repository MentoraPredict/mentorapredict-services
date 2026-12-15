package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "DB_URL=jdbc:postgresql://localhost:5434/people",
      "DB_USER=peo_app",
      "DB_PASSWORD=peo_app",
      "DB_MIGRATION_USER=peo_migrator",
      "DB_MIGRATION_PASSWORD=peo_migrator",
      "spring.flyway.enabled=false",
      "peo.events.relay-enabled=false"
    })
class PrivacidadErrorInesperadoTest {
  private static final String TOKEN = "jwt-sintetico-privado";
  private static final String MARCADOR = "SINTETICO_INTERNO_497";
  @LocalServerPort private int puerto;
  @MockitoBean private PersonasUseCase personas;
  @MockitoBean private JdbcTemplate jdbc;
  @MockitoBean private JwtDecoder decoder;

  @Test
  void respuestaDeErrorInternoNoExponeDetallesNiTraza() throws Exception {
    UUID persona = UUID.randomUUID();
    Jwt jwt =
        Jwt.withTokenValue(TOKEN)
            .header("alg", "RS256")
            .claim("tid", UUID.randomUUID().toString())
            .claim("roles", List.of("ADM"))
            .subject("synthetic-subject")
            .build();
    when(decoder.decode(TOKEN)).thenReturn(jwt);
    when(personas.consultar(persona))
        .thenThrow(new IllegalStateException(MARCADOR + " SELECT clave FROM tabla_interna"));
    HttpRequest solicitud =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/v1/personas/" + persona))
            .header("Authorization", "Bearer " + TOKEN)
            .GET()
            .build();
    try (HttpClient cliente = HttpClient.newHttpClient()) {
      HttpResponse<String> respuesta =
          cliente.send(solicitud, HttpResponse.BodyHandlers.ofString());
      assertThat(respuesta.statusCode()).isEqualTo(500);
      assertThat(respuesta.body())
          .doesNotContain(
              MARCADOR,
              TOKEN,
              "SELECT",
              "tabla_interna",
              "IllegalStateException",
              "stackTrace",
              "stacktrace",
              "at ec.edu.");
    }
    verifyNoInteractions(jdbc);
  }
}
