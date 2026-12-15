package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The institution of an installation. The identifier is the one identity-service gives the
 * installation, so tokens, events and every {@code tenant_id} refer to it.
 *
 * @param id identifier of the installation and of its only institution
 * @param profile the data people can correct
 * @param status whether people of the institution may use the platform
 * @param registeredAt when its data became complete, or null while some is missing; once written it
 *     never changes
 */
public record Institution(
    UUID id, InstitutionProfile profile, InstitutionStatus status, @Nullable Instant registeredAt) {

  /** An institution that is not registered yet. */
  public Institution(UUID id, InstitutionProfile profile, InstitutionStatus status) {
    this(id, profile, status, null);
  }

  /** The same institution with other data. */
  public Institution withProfile(InstitutionProfile corrected) {
    return new Institution(id, corrected, status, registeredAt);
  }

  /** The same institution, registered at that moment. */
  public Institution registeredAt(Instant at) {
    return new Institution(id, profile, status, at);
  }

  /** Whether the data is complete and the registration has not happened yet. */
  public boolean readyToRegister() {
    return registeredAt == null && profile.complete();
  }
}
