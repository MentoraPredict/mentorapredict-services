package ec.edu.mentora.idn.domain.access;

import java.util.List;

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
