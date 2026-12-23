package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.access.AccessProviderRegistry;
import ec.edu.mentora.idn.application.access.SignInMethods;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.in.session.ExchangeSignInCodeUseCase.CodeExchange;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase.RedirectAnswer;
import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase.RedirectSignInStart;
import ec.edu.mentora.idn.application.port.in.session.SessionUseCase.SessionResult;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Signing in through a provider and trading the code for a session. */
class RedirectSignInFlowTest {
  private static final URI CALLBACK = URI.create("https://idn.example.test/callback");
  private static final URI RETURN_TO = URI.create("https://app.example.test/auth");
  private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
  private static final CodeChallenge CHALLENGE =
      new CodeChallenge("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");

  private final SessionFlowFixture fixture = new SessionFlowFixture();
  private final AccessProviderUseCase providers = mock(AccessProviderUseCase.class);
  private final RedirectSignInPort adapter = mock(RedirectSignInPort.class);
  private final KeycloakLinkUseCase links = mock(KeycloakLinkUseCase.class);
  private final AccessProvider keycloak =
      new AccessProvider(UUID.randomUUID(), ProviderKind.KEYCLOAK, "Keycloak", true);
  private final RedirectFakes.Store store = new RedirectFakes.Store();
  private final OneTimeSignIns signIns = new OneTimeSignIns(store, fixture.values, fixture.clock);
  private SignInMethods methods;
  private RedirectSignIn redirect;

  @BeforeEach
  void offerKeycloak() {
    when(adapter.kind()).thenReturn(ProviderKind.KEYCLOAK);
    when(adapter.start(any(), any()))
        .thenAnswer(
            call -> {
              RedirectSignInPort.RedirectStartRequest request = call.getArgument(1);
              return new RedirectSignInPort.RedirectStart(
                  URI.create("https://sso.example.test/?state=" + request.state()));
            });
    when(providers.loginMethods(fixture.institution)).thenReturn(List.of(keycloak));
    methods = new SignInMethods(providers, new AccessProviderRegistry(List.of(adapter)));
    redirect = redirect(CALLBACK);
  }

  private RedirectSignIn redirect(URI callback) {
    return new RedirectSignIn(
        methods,
        signIns,
        new RedirectSignInSettings(callback, Set.of(RETURN_TO)),
        new RedirectAdmission(
            new LinkedUsers(links, fixture.issuer, fixture.sessions), signIns, fixture.audit));
  }

  private RedirectSignInStart start(UUID method, URI returnTo) {
    return new RedirectSignInStart(method, SessionClient.WEB, returnTo, CHALLENGE);
  }

  private String begin() {
    URI page = redirect.begin(fixture.institution, start(keycloak.id(), RETURN_TO)).orElseThrow();
    return page.getQuery().substring("state=".length());
  }

  private Optional<URI> answer(String state) {
    return redirect.complete(
        fixture.institution,
        new RedirectAnswer(state, Map.of("code", "from-provider"), SessionFlowFixture.ADDRESS));
  }

  private void providerAccepts(Optional<UUID> user) {
    when(adapter.complete(any(), any()))
        .thenReturn(new RedirectSignInPort.SignInOutcome.Authenticated("subject", Set.of("pwd")));
    when(links.resolve(any(), any())).thenReturn(user);
  }

  private SessionResult exchange(String code, String verifier, SessionClient client) {
    return new ExchangeSignInCode(
            signIns, fixture.issuer, new SessionMethods(methods, providers), fixture.sessions)
        .execute(fixture.institution, new CodeExchange(code, verifier, client));
  }

  private String codeFor(UUID user) {
    providerAccepts(Optional.of(user));
    return answer(begin()).orElseThrow().getQuery().substring("code=".length());
  }

  @Test
  void onlyAConfiguredReturnAddressAndAnOfferedMethodStart() {
    assertThat(
            redirect.begin(
                fixture.institution,
                start(keycloak.id(), URI.create("https://evil.example.test/"))))
        .isEmpty();
    assertThat(redirect.begin(fixture.institution, start(UUID.randomUUID(), RETURN_TO))).isEmpty();
    assertThatThrownBy(
            () -> redirect(null).begin(fixture.institution, start(keycloak.id(), RETURN_TO)))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void anAdmittedPersonComesBackWithACodeThatOpensOneSession() {
    String code = codeFor(fixture.userId);

    SessionResult result = exchange(code, VERIFIER, SessionClient.WEB);

    assertThat(result.status()).isEqualTo(SessionResult.Status.OPENED);
    assertThat(fixture.grants.getLast().signIn().identityProvider()).isEqualTo("keycloak");
    assertThat(exchange(code, VERIFIER, SessionClient.WEB).status())
        .isEqualTo(SessionResult.Status.REJECTED);
  }

  @Test
  void theCodeOnlyServesTheApplicationThatAskedForIt() {
    String wrongVerifier = codeFor(fixture.userId);
    assertThat(exchange(wrongVerifier, "x".repeat(43), SessionClient.WEB).status())
        .isEqualTo(SessionResult.Status.REJECTED);

    String wrongClient = codeFor(fixture.userId);
    assertThat(exchange(wrongClient, VERIFIER, SessionClient.MOBILE).status())
        .isEqualTo(SessionResult.Status.REJECTED);
    assertThat(fixture.grants).isEmpty();
  }

  @Test
  void anUnknownPersonOrARefusalGoesBackWithAnError() {
    providerAccepts(Optional.empty());
    assertThat(answer(begin())).hasValue(URI.create(RETURN_TO + "?error=access_denied"));

    when(adapter.complete(any(), any()))
        .thenReturn(new RedirectSignInPort.SignInOutcome.Rejected());
    assertThat(answer(begin())).hasValue(URI.create(RETURN_TO + "?error=access_denied"));

    assertThat(fixture.records).hasSize(2).allSatisfy(entry -> assertThat(entry.userId()).isNull());
  }

  @Test
  void anUnknownStateOrAMethodThatStoppedBeingOfferedGivesNoCode() {
    assertThat(answer("never-asked")).isEmpty();

    String state = begin();
    when(providers.loginMethods(fixture.institution)).thenReturn(List.of());

    assertThat(answer(state)).hasValue(URI.create(RETURN_TO + "?error=access_denied"));
  }
}
