package ec.edu.mentora.idn.domain.access;

import java.util.Objects;
import java.util.UUID;

/** One way the people of an institution may sign in, as the institution named and set it up. */
public record AccessProvider(UUID id, ProviderKind kind, String name, boolean enabled) {
  /** Longest name the login screen shows. */
  public static final int MAX_NAME_LENGTH = 80;

  public AccessProvider {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    name = name.strip();
    if (kind == ProviderKind.LOCAL_EMERGENCY) {
      throw new IllegalArgumentException("The emergency account is not configured as a provider");
    }
    if (name.isEmpty()
        || name.length() > MAX_NAME_LENGTH
        || name.chars().anyMatch(Character::isISOControl)) {
      throw new IllegalArgumentException("A provider needs a short name in one line");
    }
  }

  /** The same provider, offered or not. */
  public AccessProvider withEnabled(boolean offered) {
    return new AccessProvider(id, kind, name, offered);
  }
}
