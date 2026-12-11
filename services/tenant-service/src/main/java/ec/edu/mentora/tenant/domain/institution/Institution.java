package ec.edu.mentora.tenant.domain.institution;

import java.util.UUID;

/**
 * The institution of an installation. The identifier is the one identity-service gives the
 * installation, so tokens, events and every {@code tenant_id} refer to it.
 *
 * @param id identifier of the installation and of its only institution
 * @param profile the data people can correct
 * @param status whether people of the institution may use the platform
 */
public record Institution(UUID id, InstitutionProfile profile, InstitutionStatus status) {

  /** The same institution with other data. */
  public Institution withProfile(InstitutionProfile corrected) {
    return new Institution(id, corrected, status);
  }
}
