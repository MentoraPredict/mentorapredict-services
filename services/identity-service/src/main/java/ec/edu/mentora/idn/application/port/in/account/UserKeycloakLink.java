package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import org.jspecify.annotations.Nullable;

/**
 * The link of a user.
 *
 * @param account null when the Keycloak in use no longer has that account
 */
public record UserKeycloakLink(String subject, @Nullable KeycloakAccount account) {}
