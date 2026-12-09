package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;

/**
 * How one access provider knows a person: the provider and the identifier it never changes, such as
 * the {@code sub} of its tokens. An email address is not one, because it can pass to someone else.
 */
public record ExternalIdentity(UUID providerId, String subject) {
  public static final int MAX_SUBJECT_LENGTH = 255;

  public ExternalIdentity {
    Objects.requireNonNull(providerId, "providerId");
    if (subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
      throw new IllegalArgumentException("Invalid external subject");
    }
  }
}
