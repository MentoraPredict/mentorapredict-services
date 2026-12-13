package ec.edu.mentora.idn.domain.role;

import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What one member of an institution may do: the baseline of every member, the grants of their base
 * roles and those of their custom roles, with the scopes of the same permission joined. The grants
 * are in alphabetical order and the version only changes when they do. Direct grants and denials do
 * not exist yet (MPC-147).
 */
public record EffectivePermissions(String version, List<Grant> grants) {
  private static final int VERSION_LENGTH = 16;

  public EffectivePermissions {
    grants = List.copyOf(grants);
  }

  /**
   * Computes the permissions of somebody who holds those role codes.
   *
   * @param held base codes and {@code CUSTOM:<uuid>}; any other code adds nothing
   * @param active the custom roles the institution has: a held one that is not among them, such as
   *     one of another institution, adds nothing
   */
  public static EffectivePermissions of(Set<String> held, Collection<CustomRole> active) {
    Map<String, Set<Scope>> joined = new TreeMap<>();
    add(joined, BaseRolePermissions.baseline());
    add(joined, BaseRolePermissions.of(held));
    for (CustomRole role : active) {
      if (held.contains(role.tokenValue())) {
        add(joined, ofCustomRole(role));
      }
    }
    List<Grant> grants =
        joined.entrySet().stream()
            .map(entry -> new Grant(entry.getKey(), entry.getValue()))
            .toList();
    return new EffectivePermissions(versionOf(grants), grants);
  }

  /** A custom role names no scope: it reaches the widest one some base role has. */
  private static List<Grant> ofCustomRole(CustomRole role) {
    return role.permissions().stream()
        .map(permission -> new Grant(permission, BaseRolePermissions.ceiling(permission)))
        .toList();
  }

  private static void add(Map<String, Set<Scope>> into, List<Grant> grants) {
    for (Grant grant : grants) {
      into.computeIfAbsent(grant.permission(), key -> EnumSet.noneOf(Scope.class))
          .addAll(grant.scopes());
    }
  }

  /** The start of the SHA-256 of the grants written one per line. */
  private static String versionOf(List<Grant> grants) {
    StringBuilder content = new StringBuilder();
    for (Grant grant : grants) {
      content.append(grant.permission()).append(':');
      grant.scopes().forEach(scope -> content.append(scope.code()));
      content.append('\n');
    }
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(content.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest).substring(0, VERSION_LENGTH);
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException("SHA-256 is not available", missing);
    }
  }
}
