package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** A valid token stops working once the sessions of its user are revoked. */
@ConfiguredApiTest
class RevokedSessionTest {
  private static final String ROUTE = "/v1/permissions";

  @Autowired private TestApi api;
  @MockitoBean private SessionRevocationStorePort store;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final UUID user = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);
  private final Instant issuedAt =
      Instant.ofEpochSecond((Long) Objects.requireNonNull(claims.get("iat")));

  @Test
  void aTokenIssuedBeforeTheRevocationIsRejected() {
    revokedBefore(issuedAt.plusSeconds(1));

    TestApi.Reply reply = call();

    assertThat(reply.status()).isEqualTo(401);
    assertThat(reply.challenge()).isEqualTo("Bearer error=\"invalid_token\"");
    assertThat(reply.body()).isEmpty();
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aTokenIssuedAfterTheRevocationIsAccepted() {
    revokedBefore(issuedAt.minusSeconds(1));

    assertThat(call().status()).isEqualTo(200);
  }

  @Test
  void theRevocationOfAnotherInstitutionDoesNotApply() {
    when(store.find(UUID.randomUUID(), user))
        .thenReturn(Optional.of(new SessionRevocation(issuedAt.plusSeconds(1))));

    assertThat(call().status()).isEqualTo(200);
  }

  @Test
  void aTokenWithoutTheMomentOfIssueNeverReachesTheRevocations() {
    claims.remove("iat");

    assertThat(call().status()).isEqualTo(401);
    verifyNoInteractions(store);
  }

  @Test
  void whenTheRevocationsCannotBeReadNothingIsServed() {
    when(store.find(any(), any())).thenThrow(new ServiceUnavailableException("down"));

    TestApi.Reply reply = call();

    assertThat(reply.status()).isEqualTo(503);
    assertThat(reply.body()).isEmpty();
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aSubjectThatIsNotAnAccountIsRejected() {
    claims.put("sub", "not-an-account");

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(401);
    verifyNoInteractions(store);
  }

  @Test
  void aTokenOfAnEndedSessionIsRejected() {
    UUID session = UUID.randomUUID();
    claims.put("sid", session.toString());
    when(store.isSessionEnded(institution, session)).thenReturn(true);

    assertThat(call().status()).isEqualTo(401);
  }

  @Test
  void aTokenOfAnotherSessionOfTheSameUserIsAccepted() {
    claims.put("sid", UUID.randomUUID().toString());
    when(store.isSessionEnded(institution, UUID.randomUUID())).thenReturn(true);

    assertThat(call().status()).isEqualTo(200);
  }

  private void revokedBefore(Instant moment) {
    when(store.find(institution, user)).thenReturn(Optional.of(new SessionRevocation(moment)));
  }

  private TestApi.Reply call() {
    claims.put("sub", user.toString());
    return api.call("GET", ROUTE, TestAuthority.token(claims));
  }
}
