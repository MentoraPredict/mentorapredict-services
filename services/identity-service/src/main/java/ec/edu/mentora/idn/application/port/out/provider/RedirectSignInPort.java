package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Signs in by sending the person to the page of the provider, which sees the password. */
public interface RedirectSignInPort extends AccessProviderPort {

  /**
   * Where to send the person to sign in.
   *
   * @throws ServiceUnavailableException when the provider is not set up or cannot be reached
   */
  RedirectStart start(ProviderRef provider, RedirectStartRequest request);

  /**
   * Checks what the person brought back from the provider.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  SignInOutcome complete(ProviderRef provider, RedirectReturn answer);

  /**
   * What a provider says about a sign-in. Being authenticated gives no access by itself: the
   * subject must be linked to a user of the institution.
   */
  sealed interface SignInOutcome {

    /** The provider confirms who the person is, with a stable identifier and the methods used. */
    record Authenticated(String externalSubject, Set<String> authenticationMethods)
        implements SignInOutcome {
      public Authenticated {
        if (externalSubject.isBlank()) {
          throw new IllegalArgumentException("A subject is required");
        }
        authenticationMethods = Set.copyOf(authenticationMethods);
      }
    }

    /** The credentials or the answer of the provider are not valid. No reason is given. */
    record Rejected() implements SignInOutcome {}
  }

  /**
   * What came back from the provider, with the state sent at the start. The parameters carry
   * one-time codes or assertions, so they are never printed.
   */
  record RedirectReturn(String state, Map<String, String> parameters) {
    public RedirectReturn {
      Objects.requireNonNull(state, "state");
      parameters = Map.copyOf(parameters);
    }

    @Override
    public String toString() {
      return "RedirectReturn[redacted]";
    }
  }

  /** The page of the provider where the person signs in. */
  record RedirectStart(URI location) {
    public RedirectStart {
      Objects.requireNonNull(location, "location");
    }
  }

  /** Where the provider has to send the person back, and the value that ties both steps. */
  record RedirectStartRequest(URI returnTo, String state) {
    public RedirectStartRequest {
      Objects.requireNonNull(returnTo, "returnTo");
      Objects.requireNonNull(state, "state");
    }
  }
}
