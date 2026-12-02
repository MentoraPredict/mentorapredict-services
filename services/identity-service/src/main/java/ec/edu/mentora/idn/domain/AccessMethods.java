package ec.edu.mentora.idn.domain;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The access methods of one institution, in the order the login screen offers them. Every method
 * appears exactly once, enabled or not, so the position of a disabled method is kept.
 */
public record AccessMethods(List<AccessMethodSetting> settings) {
  public AccessMethods {
    Objects.requireNonNull(settings, "settings");
    Set<AccessMethodType> listed = EnumSet.noneOf(AccessMethodType.class);
    for (AccessMethodSetting setting : settings) {
      if (!listed.add(setting.type())) {
        throw new IllegalArgumentException("Access method listed twice: " + setting.type());
      }
    }
    if (listed.size() != AccessMethodType.values().length) {
      throw new IllegalArgumentException("Every access method must be listed");
    }
    settings = List.copyOf(settings);
  }

  /** What an institution has before it saves anything: only its own accounts. */
  public static AccessMethods initial() {
    return new AccessMethods(
        List.of(
            new AccessMethodSetting(AccessMethodType.OWN_ACCOUNTS, true),
            new AccessMethodSetting(AccessMethodType.FEDERATION, false),
            new AccessMethodSetting(AccessMethodType.ACTIVE_DIRECTORY, false)));
  }

  /** Tells whether at least one method is enabled, which every institution must keep. */
  public boolean hasActiveMethod() {
    return settings.stream().anyMatch(AccessMethodSetting::enabled);
  }
}
