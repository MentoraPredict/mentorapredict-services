package ec.edu.mentora.platform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class TokenStateFilterTest {
  private static final UUID TENANT = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");

  private static final String OWN = TENANT.toString();

  private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/things");
  private final MockHttpServletResponse response = new MockHttpServletResponse();
  private final MockFilterChain chain = new MockFilterChain();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  private static TokenStateFilter filter(AuthorizationStateStore store) {
    return new TokenStateFilter(
        new TokenStateFilter.Checks(store, "mentora-api", Duration.ofMinutes(5), Clock.systemUTC()),
        List.of(sent -> "/v1/public".equals(sent.getRequestURI())));
  }

  private static void authenticate(String token) {
    Jwt jwt =
        Jwt.withTokenValue(token)
            .header("alg", "RS256")
            .subject("user")
            .issuedAt(Instant.now())
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
  }

  private static AuthorizationStateStore holding(AuthorizationState state) {
    return (tenant, subject, sessionId) -> state;
  }

  private int status(AuthorizationStateStore store) throws ServletException, IOException {
    authenticate(TestAuthorizationState.token(TENANT));
    filter(store).doFilter(request, response, chain);
    return response.getStatus();
  }

  @Test
  void letsThroughATokenNothingStops() throws Exception {
    var state = new AuthorizationState("1", OWN, "1", null, "ACTIVE");

    assertThat(status(holding(state))).isEqualTo(200);
    assertThat(chain.getRequest()).isNotNull();
  }

  static Stream<Arguments> refusedStates() {
    return Stream.of(
        arguments(new AuthorizationState(null, OWN, null, null, "ACTIVE"), 503),
        arguments(new AuthorizationState("0", OWN, null, null, "ACTIVE"), 503),
        arguments(new AuthorizationState("1", null, null, null, "ACTIVE"), 503),
        arguments(new AuthorizationState("1", OWN, "soon", null, "ACTIVE"), 503),
        arguments(new AuthorizationState("1", "other", null, null, "ACTIVE"), 403),
        arguments(new AuthorizationState("1", OWN, "99999999999", null, "ACTIVE"), 401),
        arguments(new AuthorizationState("1", OWN, null, "1", "ACTIVE"), 401),
        arguments(new AuthorizationState("1", OWN, null, null, "SUSPENDED"), 403),
        arguments(new AuthorizationState("1", OWN, null, null, null), 403));
  }

  @ParameterizedTest
  @MethodSource("refusedStates")
  void refusesAsTheContractSays(AuthorizationState state, int expected) throws Exception {
    assertThat(status(holding(state))).isEqualTo(expected);
    assertThat(chain.getRequest()).isNull();
    assertThat(response.getContentAsString()).startsWith("{\"message\":");
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void answers503WhenTheStateCannotBeRead() throws Exception {
    assertThat(status(new TestAuthorizationState())).isEqualTo(503);
    assertThat(chain.getRequest()).isNull();
  }

  @Test
  void answers401ToATokenWithoutTheRequiredClaims() throws Exception {
    authenticate("opaque");

    filter(new TestAuthorizationState()).doFilter(request, response, chain);

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeader("WWW-Authenticate")).startsWith("Bearer");
  }

  @Test
  void leavesARequestWithoutATokenToTheRulesOfTheService() throws Exception {
    filter(new TestAuthorizationState()).doFilter(request, response, chain);

    assertThat(chain.getRequest()).isNotNull();
  }

  @Test
  void doesNotCheckAPublicRoute() throws Exception {
    request.setRequestURI("/v1/public");

    assertThat(status(new TestAuthorizationState())).isEqualTo(200);
    assertThat(chain.getRequest()).isNotNull();
  }

  @Test
  void answers503WhenTheKeysOfTheIssuerCannotBeObtained() throws Exception {
    new KeysUnavailableFilter()
        .doFilter(
            request,
            response,
            (sent, answered) -> {
              throw new AuthenticationServiceException("no keys");
            });

    assertThat(response.getStatus()).isEqualTo(503);
  }
}
