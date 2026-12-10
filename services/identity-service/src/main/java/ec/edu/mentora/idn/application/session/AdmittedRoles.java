package ec.edu.mentora.idn.application.session;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.application.session.SessionIssuer.SessionRoles;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The roles a user may open a session with, given how the user signed in. */
@UseCase
public final class AdmittedRoles {
  private final UserRoleStorePort roles;
  private final SignInPolicy policy;

  public AdmittedRoles(UserRoleStorePort roles, SignInPolicy policy) {
    this.roles = roles;
    this.policy = policy;
  }

  /** Empty when the roles of the user ask for more than that way of signing in gives. */
  Optional<SessionRoles> of(UUID institutionId, UUID userId, SessionSource source) {
    Set<String> held = roles.find(institutionId, userId).orElseGet(Set::of);
    return source.admits(held, policy.administratorPassword())
        ? Optional.of(new SessionRoles(userId, held, source))
        : Optional.empty();
  }

  /**
   * What this installation accepts at sign-in.
   *
   * @param administratorPassword whether an administrator may sign in with a local password alone.
   *     It is a temporary exception until the second factor of MPC-84 exists.
   */
  public record SignInPolicy(boolean administratorPassword) {}
}
