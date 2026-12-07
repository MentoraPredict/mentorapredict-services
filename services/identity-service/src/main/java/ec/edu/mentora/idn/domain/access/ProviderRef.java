package ec.edu.mentora.idn.domain.access;

import java.util.Objects;
import java.util.UUID;

/** One access provider configured by an institution. */
public record ProviderRef(UUID institutionId, UUID providerId, ProviderKind kind) {
  public ProviderRef {
    Objects.requireNonNull(institutionId, "institutionId");
    Objects.requireNonNull(providerId, "providerId");
    Objects.requireNonNull(kind, "kind");
  }
}
