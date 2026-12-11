package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.ProvisioningOutcome;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Creates and disables the users of Keycloak. */
@Component
final class KeycloakAccountProvisioning implements UserProvisioningPort {
  private final KeycloakConnections connections;

  KeycloakAccountProvisioning(KeycloakConnections connections) {
    this.connections = connections;
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public ProvisioningOutcome ensureUser(ProviderRef provider, NewUser user) {
    return accounts(provider)
        .ensure(provider.institutionId(), user)
        .<ProvisioningOutcome>map(ProvisioningOutcome.Ready::new)
        .orElseGet(ProvisioningOutcome.Conflict::new);
  }

  @Override
  public boolean holds(ProviderRef provider, NewUser user, String externalSubject) {
    return accounts(provider).holds(provider.institutionId(), user, externalSubject);
  }

  @Override
  public void disableUser(ProviderRef provider, String externalSubject) {
    accounts(provider).disable(externalSubject);
  }

  private KeycloakInstitutionAccounts accounts(ProviderRef provider) {
    return new KeycloakInstitutionAccounts(connections.of(provider.institutionId()).settings());
  }

  /** Recovers ambiguous creations using a stable username and verifies account ownership. */
  static final class KeycloakInstitutionAccounts {
    private final KeycloakServiceToken token;
    private final KeycloakUserClient users;
    private final KeycloakAccountRequests requests;

    KeycloakInstitutionAccounts(KeycloakSettings settings) {
      var http = KeycloakRestClients.create(settings);
      this.token = new KeycloakServiceToken(http, settings);
      this.users = new KeycloakUserClient(settings);
      this.requests = new KeycloakAccountRequests(http, settings.realm());
    }

    /** The identifier of the account, or empty when another one holds the data of this person. */
    Optional<String> ensure(UUID institutionId, NewUser user) {
      String username = username(institutionId, user.personId());
      try {
        String bearer = token.request();
        requests.create(username, institutionId, user.email(), bearer);
        KeycloakUser[] found = requests.search(username, bearer);
        if (found == null) {
          throw new ServiceUnavailableException("Keycloak did not return an account search result");
        }
        if (found.length != 1 || !matches(found[0], institutionId, username, user.email())) {
          return Optional.empty();
        }
        String accountId = found[0].id();
        if (accountId == null) {
          throw new ServiceUnavailableException("Keycloak did not return the account identifier");
        }
        return Optional.of(UUID.fromString(accountId).toString());
      } catch (RestClientException | IllegalArgumentException failure) {
        throw new ServiceUnavailableException("Keycloak could not provision the account");
      }
    }

    boolean holds(UUID institutionId, NewUser user, String accountId) {
      String username = username(institutionId, user.personId());
      return users
          .find(UUID.fromString(accountId))
          .filter(found -> matches(found, institutionId, username, user.email()))
          .isPresent();
    }

    void disable(String accountId) {
      try {
        requests.disable(accountId, token.request());
      } catch (RestClientException failure) {
        throw new ServiceUnavailableException("Keycloak could not disable the account", failure);
      }
    }

    private static String username(UUID institutionId, UUID personId) {
      return "mp-" + institutionId + "-" + personId;
    }

    private static boolean matches(
        KeycloakUser user, UUID institutionId, String username, String email) {
      return username.equals(user.username())
          && email.equalsIgnoreCase(user.email())
          && List.of(institutionId.toString()).equals(user.attribute("tid"));
    }

    /** Reads users through the Keycloak Admin REST API. */
    static final class KeycloakUserClient {
      private final RestClient http;
      private final KeycloakServiceToken token;
      private final String realm;

      KeycloakUserClient(KeycloakSettings settings) {
        this.http = KeycloakRestClients.create(settings);
        this.token = new KeycloakServiceToken(http, settings);
        this.realm = settings.realm();
      }

      /**
       * The user, or empty when Keycloak says it does not exist.
       *
       * @throws ServiceUnavailableException when Keycloak cannot give an answer
       */
      Optional<KeycloakUser> find(UUID userId) {
        try {
          // A failure to get the token is never read as "the user does not exist".
          String bearer = token.request();
          return read(userId, bearer);
        } catch (RestClientException failure) {
          throw new ServiceUnavailableException("Keycloak could not confirm the account", failure);
        }
      }

      private Optional<KeycloakUser> read(UUID userId, String bearer) {
        KeycloakUser user;
        try {
          user =
              http.get()
                  .uri("/admin/realms/{realm}/users/{userId}", realm, userId)
                  .headers(headers -> headers.setBearerAuth(bearer))
                  .retrieve()
                  .body(KeycloakUser.class);
        } catch (HttpClientErrorException.NotFound missing) {
          return Optional.empty();
        }
        if (user == null || !userId.toString().equals(user.id())) {
          throw new ServiceUnavailableException("Keycloak did not return the requested account");
        }
        return Optional.of(user);
      }
    }

    /** The calls to the Admin API that create, find and disable the account of a person. */
    private static final class KeycloakAccountRequests {
      private static final String USERS = "/admin/realms/{realm}/users";

      private final RestClient http;
      private final String realm;

      KeycloakAccountRequests(RestClient http, String realm) {
        this.http = http;
        this.realm = realm;
      }

      KeycloakUser @Nullable [] search(String username, String bearer) {
        return http.get()
            .uri(
                builder ->
                    builder
                        .path(USERS)
                        .queryParam("username", username)
                        .queryParam("exact", true)
                        .queryParam("briefRepresentation", false)
                        .build(realm))
            .headers(headers -> headers.setBearerAuth(bearer))
            .retrieve()
            .body(KeycloakUser[].class);
      }

      void disable(String accountId, String bearer) {
        http.put()
            .uri(USERS + "/{accountId}", realm, accountId)
            .headers(headers -> headers.setBearerAuth(bearer))
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("enabled", false))
            .retrieve()
            .toBodilessEntity();
      }

      /** An account that already exists is not an error. */
      void create(String username, UUID institutionId, String email, String bearer) {
        try {
          var result =
              http.post()
                  .uri(USERS, realm)
                  .headers(headers -> headers.setBearerAuth(bearer))
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(
                      Map.of(
                          "username",
                          username,
                          "email",
                          email,
                          "enabled",
                          true,
                          "emailVerified",
                          false,
                          "requiredActions",
                          List.of("VERIFY_EMAIL", "UPDATE_PASSWORD"),
                          "attributes",
                          Map.of("tid", List.of(institutionId.toString()))))
                  .retrieve()
                  .toBodilessEntity();
          if (result.getStatusCode().value() != 201) {
            throw new ServiceUnavailableException("Keycloak did not confirm account provisioning");
          }
        } catch (HttpClientErrorException.Conflict duplicate) {
          // The exact search distinguishes reuse of this account from another email conflict.
        }
      }
    }
  }

  /** The account fields used to confirm ownership and recover provisioning attempts. */
  record KeycloakUser(
      @Nullable String id,
      @Nullable String username,
      @Nullable String email,
      @Nullable Map<String, List<String>> attributes) {

    /** Values of a user attribute, or an empty list. */
    List<String> attribute(String name) {
      Map<String, List<String>> all = attributes;
      List<String> values = all == null ? null : all.get(name);
      return values == null ? List.of() : List.copyOf(values);
    }
  }
}
