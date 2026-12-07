package ec.edu.mentora.idn.domain.access;

import java.util.Objects;
import java.util.UUID;

/** Whether the login screen offers one provider. */
public record ProviderSetting(UUID providerId, boolean enabled) {
  public ProviderSetting {
    Objects.requireNonNull(providerId, "providerId");
  }
}
