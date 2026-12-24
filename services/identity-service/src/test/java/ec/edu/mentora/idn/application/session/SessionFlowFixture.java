package ec.edu.mentora.idn.application.session;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.account.ChosenPasswords;
import ec.edu.mentora.idn.application.account.PasswordCheck;
import ec.edu.mentora.idn.application.port.out.account.LocalCredentialStorePort;
import ec.edu.mentora.idn.application.port.out.account.PasswordBlocklistPort;
import ec.edu.mentora.idn.application.port.out.account.SignInRecordPort;
import ec.edu.mentora.idn.application.port.out.authorizationstate.InstitutionStatePort;
import ec.edu.mentora.idn.application.port.out.emergency.PasswordHashPort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.SignInRecord;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.session.UserSession.PresentedToken;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** The real use cases of a session, over in-memory stores. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class SessionFlowFixture {
  static final String ADDRESS = "203.0.113.7";

  final UUID institution = UUID.randomUUID();
  final UUID userId = UUID.randomUUID();
  final RedirectFakes.MovingClock clock = new RedirectFakes.MovingClock();
  final RedirectFakes.Values values = new RedirectFakes.Values();
  final Sessions sessions = new Sessions();
  final Credentials credentials = new Credentials();
  final List<SignInRecord> records = new ArrayList<>();
  final List<AccessGrant> grants = new ArrayList<>();
  final UserRoleStorePort roles = mock(UserRoleStorePort.class);
  final InstitutionStatePort institutions = mock(InstitutionStatePort.class);
  final PasswordBlocklistPort blocklist = mock(PasswordBlocklistPort.class);

  final SignInRecordPort recordPort = mock(SignInRecordPort.class);
  final SignInAudit audit = new SignInAudit(recordPort);
  final SessionEnding ending = new SessionEnding(sessions, audit, clock);
  final AccessTokenIssuerPort accessTokens =
      grant -> {
        grants.add(grant);
        return new IssuedAccessToken("access", clock.instant().plusSeconds(300));
      };
  final SessionIssuer issuer =
      new SessionIssuer(
          new AdmittedRoles(roles, new AdmittedRoles.SignInPolicy(false)),
          new SessionTokens(sessions, values, accessTokens),
          clock,
          institutions);
  final PasswordHashPort hashes = new Hashes();

  SessionFlowFixture() {
    org.mockito.Mockito.doAnswer(
            call -> {
              records.add(call.getArgument(1));
              return null;
            })
        .when(recordPort)
        .save(any(), any(), any());
    when(roles.find(institution, userId)).thenReturn(Optional.of(Set.of("DOC")));
  }

  PasswordCheck passwordCheck() {
    return new PasswordCheck(credentials, hashes, clock);
  }

  ChosenPasswords chosenPasswords() {
    return new ChosenPasswords(hashes, blocklist);
  }

  /** Gives the user a local account with this password. */
  void account(String password, boolean temporary) {
    credentials.save(
        institution,
        new LocalCredential(
            new LocalAccount(userId, "mjperez", temporary),
            hashes.hash(password.toCharArray()),
            FailedAttempts.none()));
  }

  private static final class Hashes implements PasswordHashPort {
    @Override
    public String hash(char[] password) {
      return "hashed:" + new String(password);
    }

    @Override
    public boolean matches(char[] password, @Nullable String hash) {
      return hash(password).equals(hash);
    }
  }

  static final class Credentials implements LocalCredentialStorePort {
    final Map<UUID, LocalCredential> byUser = new HashMap<>();

    @Override
    public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
      return operation.get();
    }

    @Override
    public Optional<LocalCredential> findByUsername(UUID institutionId, String username) {
      return byUser.values().stream()
          .filter(found -> found.account().username().equals(username))
          .findFirst();
    }

    @Override
    public Optional<LocalCredential> findByUser(UUID institutionId, UUID userId) {
      return Optional.ofNullable(byUser.get(userId));
    }

    @Override
    public void save(UUID institutionId, LocalCredential credential) {
      byUser.put(credential.account().userId(), credential);
    }
  }

  static final class Sessions implements UserSessionStorePort {
    final Map<UUID, UserSession> byId = new HashMap<>();
    private final Map<String, UUID> tokens = new HashMap<>();
    private final Set<String> used = new java.util.HashSet<>();
    final List<UUID> ended = new ArrayList<>();
    @Nullable UUID keptWhenEndingAll;
    int endedAll;

    @Override
    public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
      return operation.get();
    }

    @Override
    public void open(UUID institutionId, UserSession session, String tokenHash) {
      byId.put(session.id(), session);
      tokens.put(tokenHash, session.id());
    }

    @Override
    public Optional<PresentedToken> present(UUID institutionId, String tokenHash) {
      return Optional.ofNullable(tokens.get(tokenHash))
          .map(id -> new PresentedToken(byId.get(id), used.contains(tokenHash)));
    }

    @Override
    public void rotate(UUID institutionId, UserSession renewed, String usedHash, String nextHash) {
      used.add(usedHash);
      byId.put(renewed.id(), renewed);
      tokens.put(nextHash, renewed.id());
    }

    @Override
    public void end(UUID institutionId, UUID sessionId, Instant moment) {
      ended.add(sessionId);
    }

    @Override
    public void endAllOf(UUID institutionId, UUID userId, @Nullable UUID kept, Instant moment) {
      endedAll++;
      keptWhenEndingAll = kept;
    }
  }
}
