package ec.edu.mentora.idn.domain.access;

import java.util.List;
import java.util.Objects;

/**
 * What an administrator asks of the providers: their order, which ones are offered and whether the
 * local accounts stay offered next to a provider that starts to be.
 */
public record AccessProviderChange(List<ProviderSetting> settings, boolean keepLocalAccounts) {

  public AccessProviderChange {
    settings = List.copyOf(Objects.requireNonNull(settings, "settings"));
  }
}
