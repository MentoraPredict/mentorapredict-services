package ec.edu.mentora.idn.interfaces.rest.signin;

import ec.edu.mentora.idn.application.port.in.session.RedirectSignInUseCase.RedirectAnswer;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Runs the requests of a browser on its way to a provider and back. */
@Component
class RedirectRequests {
  private final InstallationScope installation;
  private final ClientAddress address;

  RedirectRequests(InstallationScope installation, ClientAddress address) {
    this.installation = installation;
    this.address = address;
  }

  RedirectAnswer answer(String state, @Nullable String code) {
    return new RedirectAnswer(
        state, code == null ? Map.of() : Map.of("code", code), address.current());
  }

  <T> T run(Function<UUID, T> operation) {
    return installation.run(operation);
  }
}
