package ec.edu.mentora.authz.domain.token;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** The token of an {@code Authorization: Bearer <token>} header. */
public final class BearerToken {
  private static final Pattern HEADER =
      Pattern.compile("Bearer ([A-Za-z0-9._~+/=-]+)", Pattern.CASE_INSENSITIVE);

  private BearerToken() {}

  public static String from(@Nullable String header) {
    if (header != null) {
      var matcher = HEADER.matcher(header);
      if (matcher.matches()) {
        return matcher.group(1);
      }
    }
    throw new RefusalException(Reason.NO_BEARER_TOKEN);
  }
}
