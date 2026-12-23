package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Which addresses an administrator may give. Any https server is accepted, so an institution can
 * use its own Keycloak, but not one that points back into this server or to the metadata of the
 * cloud. Plain http is only for the addresses the operator of the installation listed.
 */
@Component
final class KeycloakAddressPolicy {
  private final Set<String> listed;

  KeycloakAddressPolicy(@Value("${mentora.keycloak.allowed-base-urls:}") String listed) {
    this.listed =
        Arrays.stream(listed.split(",", -1))
            .map(value -> KeycloakConnection.withoutTrailingSlashes(value.strip()))
            .filter(value -> !value.isEmpty())
            .collect(Collectors.toUnmodifiableSet());
  }

  boolean permits(KeycloakConnection connection) {
    return callable(connection.baseUrl()) && visitable(connection.publicUrl());
  }

  /** An address this service will send the secret to. */
  private boolean callable(URI address) {
    return wellFormed(address)
        && (listed.contains(address.toString())
            || ("https".equals(address.getScheme()) && !internal(address.getHost())));
  }

  /** An address only browsers open; http is enough on the machine of the person. */
  private boolean visitable(URI address) {
    return wellFormed(address)
        && ("https".equals(address.getScheme())
            || "localhost".equals(address.getHost())
            || listed.contains(address.toString()));
  }

  private static boolean wellFormed(URI address) {
    return address.getHost() != null
        && address.getUserInfo() == null
        && address.getQuery() == null
        && address.getFragment() == null
        && ("https".equals(address.getScheme()) || "http".equals(address.getScheme()));
  }

  /** A name that does not resolve is left for the connection check to report. */
  private static boolean internal(String host) {
    try {
      return Arrays.stream(InetAddress.getAllByName(host))
          .anyMatch(
              ip ->
                  ip.isLoopbackAddress()
                      || ip.isLinkLocalAddress()
                      || ip.isAnyLocalAddress()
                      || ip.isMulticastAddress()
                      || uniqueLocal(ip));
    } catch (UnknownHostException unresolved) {
      return false;
    }
  }

  /** The private addresses of IPv6, fc00::/7: the metadata service of the cloud is one of them. */
  private static boolean uniqueLocal(InetAddress ip) {
    return ip instanceof Inet6Address && (ip.getAddress()[0] & 0xfe) == 0xfc;
  }
}
