package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.domain.session.SessionClient;
import java.util.Objects;

/** A one-time code and the proof that the application presenting it is the one that started. */
public record CodeExchange(String code, String codeVerifier, SessionClient client) {
  public CodeExchange {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(codeVerifier, "codeVerifier");
    Objects.requireNonNull(client, "client");
  }

  /** Both values are credentials, so they are never printed. */
  @Override
  public String toString() {
    return "CodeExchange[client=" + client + "]";
  }
}
