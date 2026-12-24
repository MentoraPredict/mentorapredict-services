package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import ec.edu.mentora.peo.application.port.out.AcademiaPort;
import ec.edu.mentora.platform.authorization.EveryRoute;
import ec.edu.mentora.platform.authorization.TestAuthorizationState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** No route that needs a token is served without checking the authorization state. */
@SpringBootTest(
    properties = {
      "mentora.authorization-state.enabled=true",
      "DB_URL=jdbc:postgresql://localhost:5434/people",
      "DB_USER=peo_app",
      "DB_PASSWORD=peo_app",
      "DB_MIGRATION_USER=peo_migrator",
      "DB_MIGRATION_PASSWORD=peo_migrator",
      "spring.flyway.enabled=false",
      "peo.events.relay-enabled=false",
      "peo.academia.rest.enabled=true"
    })
@AutoConfigureMockMvc
@Import(TokenStateRoutesTest.State.class)
@MockitoBean(types = {JdbcTemplate.class, AcademiaPort.class})
class TokenStateRoutesTest {
  private static final UUID TENANT = UUID.randomUUID();

  private static final Set<String> PUBLIC_ROUTES = Set.of();

  @Autowired private MockMvc mvc;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping mappings;

  @Autowired private TestAuthorizationState state;
  @MockitoBean private JwtDecoder decoder;

  private final String token = TestAuthorizationState.token(TENANT);

  @BeforeEach
  void acceptTheSignature() {
    when(decoder.decode(anyString()))
        .thenReturn(
            Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11")
                .claim("tid", TENANT.toString())
                .claim("roles", List.of("ADM", "AUT"))
                .build());
  }

  @Test
  void withoutTheStateOnlyThePublicRoutesAreServed() {
    state.unavailable();

    Map<String, Integer> answers = EveryRoute.answers(mvc, mappings, token);

    assertThat(answers).isNotEmpty();
    assertThat(notAnswering(answers, 503)).containsExactlyInAnyOrderElementsOf(PUBLIC_ROUTES);
  }

  @Test
  void aTokenOfAnEndedSessionOpensNoProtectedRoute() {
    state.sessionEnded(TENANT);

    Map<String, Integer> answers = EveryRoute.answers(mvc, mappings, token);

    assertThat(notAnswering(answers, 401)).containsExactlyInAnyOrderElementsOf(PUBLIC_ROUTES);
  }

  private static Set<String> notAnswering(Map<String, Integer> answers, int status) {
    return answers.entrySet().stream()
        .filter(answer -> answer.getValue() != status)
        .map(Map.Entry::getKey)
        .collect(Collectors.toSet());
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class State {
    @Bean
    TestAuthorizationState authorizationStateStore() {
      return new TestAuthorizationState();
    }
  }
}
