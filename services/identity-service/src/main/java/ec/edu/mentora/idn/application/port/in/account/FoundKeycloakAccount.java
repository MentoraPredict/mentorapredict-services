package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An account of Keycloak and, when it has one, the user already linked to it. */
public record FoundKeycloakAccount(KeycloakAccount account, @Nullable UUID linkedUserId) {}
