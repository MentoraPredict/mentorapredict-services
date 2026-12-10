package ec.edu.mentora.idn.domain.access;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.Objects;
import ec.edu.mentora.idn.domain.access.AccessProviders.ProviderSetting;

/**
 * The access providers of one institution, in the order the login screen offers them. Providers
 * that are not offered stay in the list, so their position is kept. The local accounts are at most
 * one of them.
 */
public record AccessProviders(List<AccessProvider> providers) {
  /** Most providers one institution can keep. */
  public static final int MAX_PROVIDERS = 20;

  public AccessProviders {
    providers = List.copyOf(providers);
    if (providers.isEmpty() || providers.size() > MAX_PROVIDERS) {
      throw new IllegalArgumentException("An institution keeps from 1 to 20 providers");
    }
    Set<UUID> ids = new HashSet<>();
    Set<String> names = new HashSet<>();
    for (AccessProvider provider : providers) {
      if (!ids.add(provider.id()) || !names.add(comparable(provider.name()))) {
        throw new IllegalArgumentException("Two providers share an identifier or a name");
      }
    }
    if (providers.stream().filter(AccessProviders::isLocal).count() > 1) {
      throw new IllegalArgumentException("An institution has one provider of local accounts");
    }
  }

  /**
   * What an institution has before it saves anything: the local accounts, offered first, and its
   * Keycloak accounts. The identifiers depend only on the institution, so they stay the same until
   * they are saved.
   */
  public static AccessProviders initial(UUID institutionId) {
    return new AccessProviders(
        List.of(
            new AccessProvider(
                localAccountsId(institutionId), ProviderKind.LOCAL, "Cuentas locales", true),
            keycloakAccounts(institutionId)));
  }

  /** The Keycloak accounts as an institution starts with them. */
  public static AccessProvider keycloakAccounts(UUID institutionId) {
    return new AccessProvider(
        ownAccountsId(institutionId), ProviderKind.KEYCLOAK, "Keycloak", true);
  }

  /** The identifier of the provider that holds the Keycloak accounts of an institution. */
  public static UUID ownAccountsId(UUID institutionId) {
    return UUID.nameUUIDFromBytes(
        ("mentora:keycloak:" + institutionId).getBytes(StandardCharsets.UTF_8));
  }

  private static UUID localAccountsId(UUID institutionId) {
    return UUID.nameUUIDFromBytes(
        ("mentora:local:" + institutionId).getBytes(StandardCharsets.UTF_8));
  }

  /** Tells whether at least one provider is offered, which every institution must keep. */
  public boolean hasEnabledProvider() {
    return providers.stream().anyMatch(AccessProvider::enabled);
  }

  /** Tells whether a provider already has that name, ignoring case. */
  public boolean hasName(String name) {
    String wanted = comparable(name.strip());
    return providers.stream().anyMatch(provider -> comparable(provider.name()).equals(wanted));
  }

  /** Tells whether the local accounts are already among the providers, offered or not. */
  public boolean hasLocalAccounts() {
    return providers.stream().anyMatch(AccessProviders::isLocal);
  }

  /** The same providers followed by a new one. */
  public AccessProviders with(AccessProvider added) {
    List<AccessProvider> all = new ArrayList<>(providers);
    all.add(added);
    return new AccessProviders(all);
  }

  /**
   * The providers as the change asks, or empty when its settings do not name every provider exactly
   * once. Starting to offer another provider turns the local accounts off, unless the change keeps
   * them.
   */
  public Optional<AccessProviders> apply(AccessProviderChange change) {
    Optional<AccessProviders> arranged = arrange(change.settings());
    if (change.keepLocalAccounts()) {
      return arranged;
    }
    return arranged.map(next -> next.startsAnotherThan(this) ? next.withoutLocalAccounts() : next);
  }

  private boolean startsAnotherThan(AccessProviders previous) {
    Set<UUID> offeredBefore =
        previous.providers().stream()
            .filter(AccessProvider::enabled)
            .map(AccessProvider::id)
            .collect(Collectors.toSet());
    return providers.stream()
        .anyMatch(
            provider ->
                provider.enabled() && !isLocal(provider) && !offeredBefore.contains(provider.id()));
  }

  private AccessProviders withoutLocalAccounts() {
    return new AccessProviders(
        providers.stream()
            .map(provider -> isLocal(provider) ? provider.withEnabled(false) : provider)
            .toList());
  }

  private Optional<AccessProviders> arrange(List<ProviderSetting> settings) {
    Map<UUID, AccessProvider> pending = new HashMap<>();
    providers.forEach(provider -> pending.put(provider.id(), provider));
    List<AccessProvider> arranged = new ArrayList<>();
    for (ProviderSetting setting : settings) {
      AccessProvider provider = pending.remove(setting.providerId());
      if (provider == null) {
        return Optional.empty();
      }
      arranged.add(provider.withEnabled(setting.enabled()));
    }
    return pending.isEmpty() ? Optional.of(new AccessProviders(arranged)) : Optional.empty();
  }

  private static boolean isLocal(AccessProvider provider) {
    return provider.kind() == ProviderKind.LOCAL;
  }

  private static String comparable(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  /** Whether the login screen offers one provider. */
  public record ProviderSetting(UUID providerId, boolean enabled) {
    public ProviderSetting {
      Objects.requireNonNull(providerId, "providerId");
    }
  }

  /**
   * What an administrator asks of the providers: their order, which ones are offered and whether the
   * local accounts stay offered next to a provider that starts to be.
   */
  public record AccessProviderChange(List<ProviderSetting> settings, boolean keepLocalAccounts) {

    public AccessProviderChange {
      settings = List.copyOf(Objects.requireNonNull(settings, "settings"));
    }
  }

  /**
   * How the people of an institution sign in, which follows from the providers it offers. The
   * emergency account stays available in every mode.
   */
  public enum AccessMode {
    /** Only with the local accounts. */
    PROPIO,
    /** Only with other providers. */
    FEDERADO,
    /** With the local accounts and other providers. */
    MIXTO;

    /** The mode of an institution that offers the enabled ones of these providers. */
    public static AccessMode of(List<AccessProvider> providers) {
      boolean local = false;
      boolean other = false;
      for (AccessProvider provider : providers) {
        if (provider.enabled() && provider.kind() == ProviderKind.LOCAL) {
          local = true;
        } else if (provider.enabled()) {
          other = true;
        }
      }
      if (!local) {
        return FEDERADO;
      }
      return other ? MIXTO : PROPIO;
    }
  }
}
