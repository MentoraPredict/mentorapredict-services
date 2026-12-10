package ec.edu.mentora.idn.domain.session;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import ec.edu.mentora.idn.domain.role.CustomRole.SecondFactorRoles;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A session of a user in one application, renewable until it is idle too long, ends or expires. */
public record UserSession(
    UUID id,
    UUID userId,
    SessionClient client,
    SessionSource source,
    Instant startedAt,
    Instant idleUntil,
    @Nullable Instant endedAt) {

  public UserSession {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(idleUntil, "idleUntil");
  }

  /** A new session of somebody who typed their local password. */
  public static UserSession open(UUID id, UUID userId, SessionClient client, Instant moment) {
    return new UserSession(
        id, userId, client, SessionSource.OWN_PASSWORD, moment, moment.plus(client.idle()), null);
  }

  /** The same session, opened with that access method. */
  public UserSession openedWith(SessionSource method) {
    return new UserSession(id, userId, client, method, startedAt, idleUntil, endedAt);
  }

  public boolean renewableAt(Instant moment) {
    return endedAt == null && moment.isBefore(idleUntil);
  }

  /** The session after being used: idle time counts again, never past the end of its lifetime. */
  public UserSession renewedAt(Instant moment) {
    Instant expiry = startedAt.plus(client.lifetime());
    Instant idle = moment.plus(client.idle());
    return new UserSession(
        id, userId, client, source, startedAt, idle.isBefore(expiry) ? idle : expiry, endedAt);
  }

  /** The session a renewal token belongs to, and whether that token had been used already. */
  public record PresentedToken(UserSession session, boolean used) {
    public PresentedToken {
      Objects.requireNonNull(session, "session");
    }
  }

  /** A session that was ended, and when. */
  public record EndedSession(UUID sessionId, Instant endedAt) {
    public EndedSession {
      Objects.requireNonNull(sessionId, "sessionId");
      Objects.requireNonNull(endedAt, "endedAt");
    }
  }

  /**
   * The applications of the platform that open sessions, and how long theirs last: without use and
   * altogether (DOC-ARQ-07, section 5.3).
   */
  public enum SessionClient {
    WEB("mentora-web", Duration.ofMinutes(30), Duration.ofHours(10)),
    MOBILE("mentora-mobile", Duration.ofDays(14), Duration.ofDays(90));

    private final String clientId;
    private final Duration idle;
    private final Duration lifetime;

    SessionClient(String clientId, Duration idle, Duration lifetime) {
      this.clientId = clientId;
      this.idle = idle;
      this.lifetime = lifetime;
    }

    /** Value of {@code azp} in the tokens of its sessions. */
    public String clientId() {
      return clientId;
    }

    public Duration idle() {
      return idle;
    }

    public Duration lifetime() {
      return lifetime;
    }
  }

  /** The access method that opened a session and how it authenticated the person. */
  public record SessionSource(ProviderKind method, List<String> authenticationMethods) {
    private static final List<String> PASSWORD = List.of("pwd");
    private static final String PLATFORM_PREFIX = "PLT_";

    /** The user name and password identity-service keeps. */
    public static final SessionSource OWN_PASSWORD =
        new SessionSource(ProviderKind.LOCAL, PASSWORD);

    public SessionSource {
      if (method != ProviderKind.LOCAL && method != ProviderKind.KEYCLOAK) {
        throw new IllegalArgumentException("No session is opened with " + method);
      }
      authenticationMethods = List.copyOf(authenticationMethods);
      if (authenticationMethods.isEmpty()) {
        throw new IllegalArgumentException("A sign-in used at least one method");
      }
    }

    /** A sign-in another provider confirmed. One that reports no method asked for a password. */
    public static SessionSource of(ProviderKind method, Collection<String> reported) {
      return new SessionSource(
          method, reported.isEmpty() ? PASSWORD : reported.stream().sorted().toList());
    }

    /** The value of {@code idp} in the tokens of the session. */
    public String identityProvider() {
      return method == ProviderKind.LOCAL ? "propio" : method.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Whether somebody with these roles may hold a session opened this way. A password alone is not
     * enough for the roles that ask for a second factor; another provider answers for its own
     * second factor. Platform roles never go into a session of an institution.
     */
    public boolean admits(Collection<String> roles) {
      return admits(roles, false);
    }

    /**
     * The same, for an installation that may let the administrator in with a local password alone.
     * Support and platform roles are never part of that exception.
     */
    public boolean admits(Collection<String> roles, boolean administratorPassword) {
      if (method == ProviderKind.LOCAL) {
        return !SecondFactorRoles.anyAmong(
            roles.stream()
                .filter(role -> !(administratorPassword && role.equals(BaseRole.ADM.name())))
                .toList());
      }
      return roles.stream().noneMatch(role -> role.startsWith(PLATFORM_PREFIX));
    }
  }

  /** The end of every session a user had in an institution up to one moment. */
  public record SessionRevocation(Instant revokedBefore) {
    public SessionRevocation {
      Objects.requireNonNull(revokedBefore, "revokedBefore");
    }

    /**
     * Tells whether a token issued at that moment is no longer accepted. A token that does not say
     * when it was issued cannot prove it is newer, so it is not accepted either.
     */
    public boolean covers(@Nullable Instant issuedAt) {
      return issuedAt == null || !issuedAt.isAfter(revokedBefore);
    }

    /** The revocation in force for one user. */
    public record UserRevocation(UUID userId, SessionRevocation revocation) {

      public UserRevocation {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(revocation, "revocation");
      }
    }
  }
}
