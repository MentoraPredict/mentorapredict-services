package ec.edu.mentora.idn.application.emergency;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.ActivationResult;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.ActivationStatus;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.ConfirmationStatus;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.SignInResult;
import ec.edu.mentora.idn.application.port.in.emergency.EmergencyAdministratorUseCase.SignInStatus;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmergencyAccessTest {
  private static final String SECRET = "installation-secret";
  private static final String PASSWORD = "a long enough password";

  private final UUID institution = UUID.randomUUID();
  private final InMemoryEmergencyAccounts store = new InMemoryEmergencyAccounts();
  private final EmergencyFakes fakes = new EmergencyFakes();
  private final List<AccessGrant> grants = new ArrayList<>();
  private Instant now = Instant.ofEpochSecond(600);

  @Test
  void theFirstAccountIsActivatedAndThenSignsIn() {
    assertThat(begin("rector", PASSWORD, SECRET).status())
        .isEqualTo(ActivationStatus.ENROLLED);
    assertThat(signIn("rector", PASSWORD).status())
        .isEqualTo(SignInStatus.REJECTED);

    assertThat(confirm("rector", PASSWORD)).isEqualTo(ConfirmationStatus.ACTIVATED);
    later();

    assertThat(signIn("Rector", PASSWORD).status())
        .isEqualTo(SignInStatus.SIGNED_IN);
    assertThat(grants)
        .singleElement()
        .satisfies(grant -> assertThat(grant.roles()).containsExactly("ADM"));
  }

  @Test
  void aCodeWorksOnlyOnce() {
    activate();

    assertThat(signIn("rector", PASSWORD).status())
        .isEqualTo(SignInStatus.REJECTED);
  }

  @Test
  void fiveFailuresLockEvenTheRightPassword() {
    activate();
    later();
    for (int attempt = 0; attempt < FailedAttempts.LIMIT; attempt++) {
      signIn("rector", "wrong password here");
    }

    assertThat(signIn("rector", PASSWORD).status())
        .isEqualTo(SignInStatus.REJECTED);
    assertThat(store.uses().getLast().outcome()).isEqualTo(EmergencyUse.Outcome.LOCKED);

    now = now.plus(FailedAttempts.LOCK);
    assertThat(signIn("rector", PASSWORD).status())
        .isEqualTo(SignInStatus.SIGNED_IN);
  }

  @Test
  void theInstallationSecretStopsWorkingOnceAnAccountIsActive() {
    activate();

    assertThat(begin("intruder", PASSWORD, SECRET).status())
        .isEqualTo(ActivationStatus.REJECTED);
  }

  @Test
  void aWrongSecretOrAWeakPasswordStartsNothing() {
    assertThat(begin("rector", PASSWORD, "guess").status())
        .isEqualTo(ActivationStatus.REJECTED);
    assertThat(begin("rector", "short", SECRET).status())
        .isEqualTo(ActivationStatus.INVALID);
    assertThat(signIn("nobody", PASSWORD).status())
        .isEqualTo(SignInStatus.REJECTED);
    assertThat(store.uses()).allMatch(use -> use.outcome() == EmergencyUse.Outcome.REFUSED);
  }

  private void activate() {
    begin("rector", PASSWORD, SECRET);
    confirm("rector", PASSWORD);
  }

  private void later() {
    now = now.plusSeconds(60);
  }

  private ActivationResult begin(String username, String password, String secret) {
    return administrator().beginActivation(institution, credentials(username, password), secret);
  }

  private ConfirmationStatus confirm(String username, String password) {
    return administrator().confirmActivation(institution, credentials(username, password), code());
  }

  private SignInResult signIn(String username, String password) {
    return administrator().signIn(institution, credentials(username, password), code());
  }

  private ManageEmergencyAdministrator administrator() {
    return new ManageEmergencyAdministrator(
        store,
        new EmergencyEnrolment(store, fakes, fakes, SECRET::equals),
        attempts(),
        grant -> {
          grants.add(grant);
          return new IssuedAccessToken("token", now.plusSeconds(300));
        });
  }

  private EmergencyAttempts attempts() {
    return new EmergencyAttempts(store, fakes, fakes, Clock.fixed(now, ZoneOffset.UTC));
  }

  private String code() {
    return Long.toString(now.getEpochSecond() / 60);
  }

  private static PasswordCredentials credentials(String username, String password) {
    return new PasswordCredentials(username, password.toCharArray());
  }
}
