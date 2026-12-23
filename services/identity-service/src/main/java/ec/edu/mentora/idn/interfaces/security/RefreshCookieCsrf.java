package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.interfaces.rest.signin.RefreshCookie;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.DefaultCsrfToken;

/**
 * Protection against CSRF of the requests a browser authenticates by itself: those that change
 * something and carry the refresh cookie. They must send the header {@code X-Mentora-CSRF: 1}.
 *
 * <p>The value is not a secret. A page of another site cannot add a header of its own without a
 * preflight, and CORS only grants it to the origins of the web application. A token per session
 * would ask that application to read it first, which it cannot do from a cookie of another domain.
 *
 * <p>The other requests are not checked: their credential is in the body or in the {@code
 * Authorization} header, which no browser fills in by itself.
 */
final class RefreshCookieCsrf implements Customizer<CsrfConfigurer<HttpSecurity>> {
  static final String HEADER = "X-Mentora-CSRF";
  static final String VALUE = "1";

  private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

  @Override
  public void customize(CsrfConfigurer<HttpSecurity> csrf) {
    csrf.requireCsrfProtectionMatcher(RefreshCookieCsrf::isChangeWithTheCookie)
        .csrfTokenRepository(new HeaderValue())
        .csrfTokenRequestHandler(new HeaderOnly());
  }

  private static boolean isChangeWithTheCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    return !READS.contains(request.getMethod())
        && cookies != null
        && Arrays.stream(cookies).anyMatch(cookie -> RefreshCookie.NAME.equals(cookie.getName()));
  }

  /** The same value for everybody, so nothing is kept in a session or in another cookie. */
  private static final class HeaderValue implements CsrfTokenRepository {
    @Override
    public CsrfToken generateToken(HttpServletRequest request) {
      return new DefaultCsrfToken(HEADER, "_csrf", VALUE);
    }

    @Override
    public void saveToken(
        @Nullable CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
      // There is nothing to keep.
    }

    @Override
    public CsrfToken loadToken(HttpServletRequest request) {
      return generateToken(request);
    }
  }

  /**
   * Reads the value from the header only. By default it is also read from a parameter, which a form
   * of another site can send.
   */
  private static final class HeaderOnly extends CsrfTokenRequestAttributeHandler {
    @Override
    public @Nullable String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
      return request.getHeader(token.getHeaderName());
    }
  }
}
