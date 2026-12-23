package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.IssuedSession;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Renewing and closing an open session with its refresh token. */
class SessionRenewalFlowTest {
  private final SessionFlowFixture fixture = new SessionFlowFixture();
  private final AccessProviderUseCase providers = mock(AccessProviderUseCase.class);
  private final ManageSessions sessions =
      new ManageSessions(
          fixture.sessions,
          fixture.values,
          new SessionRenewal(
              new SessionMethods(
                  new SignInMethods(providers, new AccessProviderRegistry(List.of())), providers),
              fixture.issuer,
              fixture.ending,
              fixture.clock),
          fixture.ending);
  private IssuedSession opened;

  @BeforeEach
  void open() {
    offerLocal(true);
    var user =
        fixture.issuer.rolesFor(fixture.institution, fixture.userId, SessionSource.OWN_PASSWORD);
    opened = fixture.issuer.open(fixture.institution, user.orElseThrow(), SessionClient.WEB);
  }

  private void offerLocal(boolean enabled) {
    var local = new AccessProvider(UUID.randomUUID(), ProviderKind.LOCAL, "Accounts", enabled);
    when(providers.read(fixture.institution))
        .thenReturn(List.of(new AccessProviderView(local, true)));
  }

  private SessionResult renew(String token) {
    return sessions.renew(fixture.institution, token, SessionClient.WEB);
  }

  @Test
  void anOpenedSessionCarriesTheRolesAndTheSignInOfItsClient() {
    assertThat(opened.client()).isEqualTo(SessionClient.WEB);
    assertThat(opened.refreshExpiresAt())
        .isEqualTo(fixture.clock.instant().plus(SessionClient.WEB.idle()));
    assertThat(fixture.grants)
        .singleElement()
        .satisfies(
            grant -> {
              assertThat(grant.roles()).containsExactly("DOC");
              assertThat(grant.userId()).isEqualTo(fixture.userId);
              assertThat(grant.signIn().identityProvider()).isEqualTo("propio");
              assertThat(grant.signIn().client()).isEqualTo("mentora-web");
            });
  }

  @Test
  void renewingRotatesTheTokenAndMovesTheExpiry() {
    fixture.clock.advance(Duration.ofMinutes(5));

    SessionResult result = renew(opened.refreshToken());

    assertThat(result.status()).isEqualTo(SessionResult.Status.OPENED);
    assertThat(result.session().refreshToken()).isNotEqualTo(opened.refreshToken());
    assertThat(result.session().refreshExpiresAt())
        .isEqualTo(opened.refreshExpiresAt().plus(Duration.ofMinutes(5)));
  }

  @Test
  void aTokenUsedTwiceEndsTheSession() {
    renew(opened.refreshToken());

    assertThat(renew(opened.refreshToken()).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.sessions.ended).hasSize(1);
    assertThat(fixture.records)
        .singleElement()
        .satisfies(entry -> assertThat(entry.outcome()).isEqualTo(Outcome.REUSED));
  }

  @Test
  void anIdleSessionIsNotRenewed() {
    fixture.clock.advance(SessionClient.WEB.idle());

    assertThat(renew(opened.refreshToken()).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.sessions.ended).isEmpty();
  }

  @Test
  void anUnknownTokenOrAnotherClientIsRejected() {
    assertThat(renew("nothing").status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(
            sessions
                .renew(fixture.institution, opened.refreshToken(), SessionClient.MOBILE)
                .status())
        .isEqualTo(SessionResult.Status.REJECTED);
  }

  @Test
  void whoLosesTheRolesOrTheMethodHasTheSessionEnded() {
    offerLocal(false);

    assertThat(renew(opened.refreshToken()).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.sessions.ended).hasSize(1);
  }

  @Test
  void aSuspendedInstitutionRenewsNothing() {
    when(fixture.institutions.suspended(fixture.institution)).thenReturn(true);

    assertThat(renew(opened.refreshToken()).status()).isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.sessions.ended).hasSize(1);
  }

  @Test
  void aProviderSessionNeedsItsProviderToStayOffered() {
    SessionMethods methods =
        new SessionMethods(
            new SignInMethods(providers, new AccessProviderRegistry(List.of())), providers);
    SessionSource keycloak = SessionSource.of(ProviderKind.KEYCLOAK, Set.of("pwd"));
    when(providers.loginMethods(fixture.institution))
        .thenReturn(
            List.of(new AccessProvider(UUID.randomUUID(), ProviderKind.KEYCLOAK, "K", true)))
        .thenReturn(List.of());

    assertThat(methods.offered(fixture.institution, keycloak)).isTrue();
    assertThat(methods.offered(fixture.institution, keycloak)).isFalse();
  }

  @Test
  void closingEndsTheSessionOfTheTokenOnly() {
    sessions.close(fixture.institution, "nothing");
    assertThat(fixture.sessions.ended).isEmpty();

    sessions.close(fixture.institution, opened.refreshToken());

    assertThat(fixture.sessions.ended).hasSize(1);
  }
}
