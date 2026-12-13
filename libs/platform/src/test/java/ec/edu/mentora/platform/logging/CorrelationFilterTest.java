package ec.edu.mentora.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CorrelationFilterTest {

  private final MockHttpServletRequest request = new MockHttpServletRequest();
  private final MockHttpServletResponse response = new MockHttpServletResponse();

  @AfterEach
  void forgetTheRequest() {
    SecurityContextHolder.clearContext();
    CorrelationContext.clear();
    MDC.clear();
  }

  @Test
  void keepsTheIdItReceivesOnlyWhileTheRequestLasts() throws ServletException, IOException {
    request.addHeader(CorrelationContext.HEADER, "gateway-42");
    AtomicReference<String> context = new AtomicReference<>();
    AtomicReference<String> logged = new AtomicReference<>();

    new CorrelationFilter()
        .doFilter(
            request,
            response,
            (sent, answered) -> {
              context.set(CorrelationContext.current().orElseThrow());
              logged.set(MDC.get("correlationId"));
            });

    assertThat(context).hasValue("gateway-42");
    assertThat(logged).hasValue("gateway-42");
    assertThat(response.getHeader(CorrelationContext.HEADER)).isEqualTo("gateway-42");
    assertThat(CorrelationContext.current()).isEmpty();
    assertThat(MDC.get("correlationId")).isNull();
  }

  @Test
  void replacesAnIdThatCouldForgeALogLine() throws ServletException, IOException {
    for (String forged : List.of("a\r\nERROR forged", "with space", "a".repeat(65), "")) {
      MockHttpServletRequest sent = new MockHttpServletRequest();
      MockHttpServletResponse answered = new MockHttpServletResponse();
      sent.addHeader(CorrelationContext.HEADER, forged);

      new CorrelationFilter().doFilter(sent, answered, (incoming, outgoing) -> {});

      String given = answered.getHeader(CorrelationContext.HEADER);
      assertThat(given).isNotNull().isNotEqualTo(forged);
      assertThat(UUID.fromString(given)).isNotNull();
    }
  }

  @Test
  void cleansUpWhenTheRequestFails() {
    FilterChain failing =
        (sent, answered) -> {
          throw new IllegalStateException("broken");
        };

    assertThatThrownBy(() -> new CorrelationFilter().doFilter(request, response, failing))
        .isInstanceOf(IllegalStateException.class);

    assertThat(CorrelationContext.current()).isEmpty();
    assertThat(MDC.get("correlationId")).isNull();
  }

  @Test
  void addsTheInstitutionAndTheUserOfTheToken() throws ServletException, IOException {
    String tenant = UUID.randomUUID().toString();
    String user = UUID.randomUUID().toString();
    signIn(tenant, user);
    AtomicReference<String> seen = new AtomicReference<>();

    new CorrelationFilter.Caller()
        .doFilter(
            request,
            response,
            (sent, answered) -> seen.set(MDC.get("tenantId") + " " + MDC.get("actorId")));

    assertThat(seen).hasValue(tenant + " " + user);
    assertThat(MDC.get("tenantId")).isNull();
    assertThat(MDC.get("actorId")).isNull();
  }

  @Test
  void leavesOutClaimsThatAreNotIdentifiers() throws ServletException, IOException {
    signIn("not an id", "someone@school.example");
    AtomicReference<Boolean> empty = new AtomicReference<>();

    new CorrelationFilter.Caller()
        .doFilter(
            request,
            response,
            (sent, answered) ->
                empty.set(MDC.get("tenantId") == null && MDC.get("actorId") == null));

    assertThat(empty).hasValue(true);
  }

  private static void signIn(String tenant, String subject) {
    Jwt token =
        Jwt.withTokenValue("token-a")
            .header("alg", "RS256")
            .subject(subject)
            .claim("tid", tenant)
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
  }
}
