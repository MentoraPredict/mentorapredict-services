package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Optional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/** The authorization code flow against the Keycloak an institution uses at this moment. */
@Component
final class KeycloakAuthorizations {
  private final KeycloakConnections connections;
  private final RedirectSignInSettings redirects;
  private final KeycloakIdTokenCache idTokens;

  KeycloakAuthorizations(
      KeycloakConnections connections,
      RedirectSignInSettings redirects,
      KeycloakIdTokenCache idTokens) {
    this.connections = connections;
    this.redirects = redirects;
    this.idTokens = idTokens;
  }

  KeycloakAuthorization of(UUID institutionId) {
    var keycloak = connections.of(institutionId);
    return new KeycloakAuthorization(
        keycloak.settings(), keycloak.address(), redirects, idTokens.of(keycloak));
  }

  /** The two ends of the authorization code flow with the client of identity-service. */
  private static class KeycloakAuthorization {
    private final KeycloakSettings settings;
    private final KeycloakPublicAddress address;
    private final RedirectSignInSettings redirects;
    private final KeycloakCodeExchange codes;
    private final KeycloakIdTokens idTokens;

    KeycloakAuthorization(
        KeycloakSettings settings,
        KeycloakPublicAddress address,
        RedirectSignInSettings redirects,
        KeycloakIdTokens idTokens) {
      this.settings = settings;
      this.address = address;
      this.redirects = redirects;
      this.codes = new KeycloakCodeExchange(settings);
      this.idTokens = idTokens;
    }

    /** Where the person signs in. */
    URI page(URI callback, String state) {
      String secret = secret();
      Map<String, String> query =
          Map.of(
              "client_id",
              settings.clientId(),
              "response_type",
              "code",
              "scope",
              "openid",
              "redirect_uri",
              callback.toString(),
              "state",
              state,
              "nonce",
              KeycloakSignInSecrets.nonce(secret, state),
              "code_challenge",
              KeycloakSignInSecrets.challenge(KeycloakSignInSecrets.verifier(secret, state)),
              "code_challenge_method",
              "S256");
      return URI.create(
          address.realmAddress(settings.realm())
              + "/protocol/openid-connect/auth?"
              + query.entrySet().stream()
                  .map(
                      entry ->
                          entry.getKey()
                              + "="
                              + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                  .collect(Collectors.joining("&")));
    }

    /** Who Keycloak says came back with that code. */
    SignInOutcome confirm(String code, String state) {
      String secret = secret();
      return codes
          .idToken(
              code,
              redirects.requiredCallback().toString(),
              KeycloakSignInSecrets.verifier(secret, state))
          .map(token -> idTokens.read(token, KeycloakSignInSecrets.nonce(secret, state)))
          .orElseGet(SignInOutcome.Rejected::new);
    }

    private String secret() {
      if (settings.clientSecret().isBlank()) {
        throw new ServiceUnavailableException("Keycloak sign-in is not configured");
      }
      return settings.clientSecret();
    }

    /**
     * Exchanges the code of Keycloak for the ID token and closes the session it opened.
     * identity-service keeps its own sessions, so one left open in Keycloak would only let the next
     * person at the same browser in without a password.
     */
    private static final class KeycloakCodeExchange {
      private final KeycloakTokenEndpoint endpoint;

      KeycloakCodeExchange(KeycloakSettings settings) {
        this.endpoint = new KeycloakTokenEndpoint(settings);
      }

      /** The ID token, or empty when Keycloak does not accept the code. */
      Optional<String> idToken(String code, String callback, String verifier) {
        try {
          var tokens =
              endpoint.exchange(
                  Map.of(
                      "grant_type", "authorization_code",
                      "code", code,
                      "redirect_uri", callback,
                      "code_verifier", verifier));
          String idToken = tokens == null ? null : tokens.idToken();
          if (tokens == null || idToken == null) {
            throw new ServiceUnavailableException("Keycloak did not return an ID token");
          }
          String refreshToken = tokens.refreshToken();
          if (refreshToken != null) {
            endpoint.logout(refreshToken);
          }
          return Optional.of(idToken);
        } catch (HttpClientErrorException.BadRequest refused) {
          return Optional.empty();
        } catch (RestClientException failure) {
          throw new ServiceUnavailableException("Keycloak could not complete the sign-in", failure);
        }
      }
    }

    /**
     * The PKCE verifier and the nonce of one sign-in, derived from its random state with the client
     * secret. They cannot be guessed from the state, which travels in the browser, and nothing has to
     * be stored to know them again when the person comes back.
     */
    private static final class KeycloakSignInSecrets {
      private static final String ALGORITHM = "HmacSHA256";

      private KeycloakSignInSecrets() {}

      static String verifier(String clientSecret, String state) {
        return derive(clientSecret, "pkce:" + state);
      }

      static String nonce(String clientSecret, String state) {
        return derive(clientSecret, "nonce:" + state);
      }

      /** The S256 challenge of a verifier. */
      static String challenge(String verifier) {
        try {
          return encode(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException impossible) {
          throw new IllegalStateException("SHA-256 is not available", impossible);
        }
      }

      private static String derive(String secret, String input) {
        try {
          Mac mac = Mac.getInstance(ALGORITHM);
          mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
          return encode(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
          throw new IllegalStateException("HMAC-SHA256 is not available", impossible);
        }
      }

      private static String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
      }
    }
  }

  /** The calls of the client of identity-service to the token and logout endpoints. */
  private static final class KeycloakTokenEndpoint {
    private static final String PATH = "/realms/{realm}/protocol/openid-connect/";

    private final RestClient http;
    private final KeycloakSettings settings;

    KeycloakTokenEndpoint(KeycloakSettings settings) {
      this.http = KeycloakRestClients.create(settings);
      this.settings = settings;
    }

    @Nullable Tokens exchange(Map<String, String> fields) {
      return post("token", fields).body(Tokens.class);
    }

    /** Ends the session that refresh token belongs to. */
    void logout(String refreshToken) {
      post("logout", Map.of("refresh_token", refreshToken)).toBodilessEntity();
    }

    private RestClient.ResponseSpec post(String endpoint, Map<String, String> fields) {
      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("client_id", settings.clientId());
      form.add("client_secret", settings.clientSecret());
      fields.forEach(form::add);
      return http.post()
          .uri(PATH + endpoint, settings.realm())
          .contentType(MediaType.APPLICATION_FORM_URLENCODED)
          .body(form)
          .retrieve();
    }

    /** What Keycloak returns for a code. Both values are credentials, so they are never printed. */
    record Tokens(
        @JsonProperty("id_token") @Nullable String idToken,
        @JsonProperty("refresh_token") @Nullable String refreshToken) {
      @Override
      public String toString() {
        return "Tokens[redacted]";
      }
    }
  }

  /** Reads who an ID token of Keycloak speaks of, once it answers the sign-in with that nonce. */
  static final class KeycloakIdTokens {
    private final JwtDecoder decoder;

    KeycloakIdTokens(JwtDecoder decoder) {
      this.decoder = decoder;
    }

    SignInOutcome read(String idToken, String nonce) {
      try {
        Jwt token = decoder.decode(idToken);
        String subject = token.getSubject();
        if (subject == null || !nonce.equals(token.getClaimAsString("nonce"))) {
          return new SignInOutcome.Rejected();
        }
        List<String> methods = token.getClaimAsStringList("amr");
        return new SignInOutcome.Authenticated(
            subject, methods == null ? Set.of() : Set.copyOf(methods));
      } catch (BadJwtException invalid) {
        return new SignInOutcome.Rejected();
      } catch (JwtException unreachable) {
        throw new ServiceUnavailableException("The keys of Keycloak cannot be read", unreachable);
      }
    }
  }
}
