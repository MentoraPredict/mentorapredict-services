package ec.edu.mentora.idn.application.port.out.provider;

import java.util.Set;

/**
 * What a provider says about a sign-in. Being authenticated gives no access by itself: the subject
 * must be linked to a user of the institution.
 */
public sealed interface SignInOutcome {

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
