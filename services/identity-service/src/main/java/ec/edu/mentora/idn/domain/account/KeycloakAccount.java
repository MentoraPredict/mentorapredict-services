package ec.edu.mentora.idn.domain.account;

import org.jspecify.annotations.Nullable;

/** An account that exists in Keycloak. It is shown to the administrator and never stored. */
public record KeycloakAccount(
    String subject,
    String username,
    @Nullable String email,
    @Nullable String firstName,
    @Nullable String lastName) {}
