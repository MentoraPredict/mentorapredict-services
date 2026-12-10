package ec.edu.mentora.idn.interfaces.rest.signin;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The address a sign-in comes from. Behind proxies it is read from {@code X-Forwarded-For},
 * counting from the right as many entries as trusted proxies add to it: whatever is further left
 * was written by the client and proves nothing.
 */
@Component
class ClientAddress {
  private static final int MAX_LENGTH = 64;

  private final HttpServletRequest request;
  private final int forwardedHops;

  ClientAddress(
      HttpServletRequest request, @Value("${mentora.sign-in.forwarded-hops:0}") int forwardedHops) {
    this.request = request;
    this.forwardedHops = forwardedHops;
  }

  String current() {
    String address = forwarded();
    return address.length() > MAX_LENGTH ? address.substring(0, MAX_LENGTH) : address;
  }

  private String forwarded() {
    String header = request.getHeader("X-Forwarded-For");
    if (forwardedHops > 0 && header != null) {
      String[] entries = header.split(",", -1);
      if (entries.length >= forwardedHops) {
        return entries[entries.length - forwardedHops].strip();
      }
    }
    return request.getRemoteAddr();
  }
}
