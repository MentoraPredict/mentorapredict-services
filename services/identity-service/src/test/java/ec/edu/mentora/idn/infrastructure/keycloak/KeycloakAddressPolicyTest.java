package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeycloakAddressPolicyTest {
  private final KeycloakAddressPolicy policy = new KeycloakAddressPolicy("http://keycloak:8080/");

  @Test
  void acceptsAnHttpsServerOfTheInstitution() {
    assertThat(permits("https://203.0.113.10", "https://login.school.example")).isTrue();
  }

  @Test
  void acceptsPlainHttpOnlyForListedAddressesAndForTheMachineOfThePerson() {
    assertThat(permits("http://keycloak:8080", "http://localhost:8180")).isTrue();
    assertThat(permits("http://203.0.113.10", "https://login.school.example")).isFalse();
    assertThat(permits("https://203.0.113.10", "http://login.school.example")).isFalse();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://localhost",
        "https://127.0.0.1",
        "https://[::1]",
        "https://0.0.0.0",
        "https://169.254.169.254",
        "https://169.254.170.2",
        "https://[fd00:ec2::254]",
        "https://[fd12:3456:789a::1]",
        "https://[fc00::1]",
        "https://user@203.0.113.10",
        "https://203.0.113.10?target=x",
        "ftp://203.0.113.10",
        "/relative"
      })
  void refusesAddressesThatLeadSomewhereElse(String address) {
    assertThat(permits(address, "https://login.school.example")).isFalse();
  }

  @Test
  void acceptsAPrivateIpv6AddressOnlyWhenItIsListed() {
    var listing = new KeycloakAddressPolicy("https://[fd12:3456:789a::1]");

    assertThat(
            listing.permits(
                new KeycloakConnection(
                    URI.create("https://[fd12:3456:789a::1]"),
                    URI.create("https://login.school.example"),
                    "school",
                    "identity-service")))
        .isTrue();
  }

  @Test
  void acceptsAPublicIpv6Address() {
    assertThat(permits("https://[2001:db8::10]", "https://login.school.example")).isTrue();
  }

  private boolean permits(String internal, String external) {
    return policy.permits(
        new KeycloakConnection(
            URI.create(internal), URI.create(external), "school", "identity-service"));
  }
}
