package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import ec.edu.mentora.platform.authorization.EveryRoute;
import ec.edu.mentora.platform.authorization.TestAuthorizationState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** No route that needs a token is served without checking the authorization state. */
@SpringBootTest(properties = {"mentora.authorization-state.enabled=true"})
@AutoConfigureMockMvc
@Import({
  TokenStateRoutesTest.State.class,
  NoSessionRevocations.class,
  TestInstallation.class,
  NoDenials.class
})
class TokenStateRoutesTest {
  private static final UUID TENANT = TestInstallation.INSTITUTION;

  private static final Set<String> PUBLIC_ROUTES =
      Set.of(
          "GET /v1/login-methods",
          "GET /oauth2/jwks",
          "POST /v1/emergency-activations",
          "POST /v1/emergency-activations/confirmation",
          "POST /v1/emergency-sessions",
          "POST /v1/sessions",
          "POST /v1/sessions/renewal",
          "POST /v1/sessions/closure",
          "GET /v1/redirect-sign-ins",
          "GET /v1/redirect-sign-ins/callback",
          "POST /v1/redirect-sign-ins/sessions");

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
    Map<String, Integer> healthy = answersWithTheStateAllowing();
    state.unavailable();

    Map<String, Integer> answers = EveryRoute.answers(mvc, mappings, token);

    assertThat(answers).isNotEmpty();
    assertThat(notAnswering(answers, 503)).isSubsetOf(PUBLIC_ROUTES);
    assertThat(publicOnes(answers)).isEqualTo(publicOnes(healthy));
  }

  @Test
  void aTokenOfAnEndedSessionOpensNoProtectedRoute() {
    Map<String, Integer> healthy = answersWithTheStateAllowing();
    state.sessionEnded(TENANT);

    Map<String, Integer> answers = EveryRoute.answers(mvc, mappings, token);

    assertThat(notAnswering(answers, 401)).isSubsetOf(PUBLIC_ROUTES);
    assertThat(publicOnes(answers)).isEqualTo(publicOnes(healthy));
  }

  private Map<String, Integer> answersWithTheStateAllowing() {
    state.allows(TENANT);
    return EveryRoute.answers(mvc, mappings, token);
  }

  private static Map<String, Integer> publicOnes(Map<String, Integer> answers) {
    Map<String, Integer> publicAnswers = new TreeMap<>(answers);
    publicAnswers.keySet().retainAll(PUBLIC_ROUTES);
    assertThat(publicAnswers).hasSameSizeAs(PUBLIC_ROUTES);
    return publicAnswers;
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
