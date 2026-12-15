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
 * roles, those of their custom roles and their direct grants, with the scopes of the same
 * permission joined, less what is denied to them: a denial wins. The grants are in alphabetical
 * order and the version only changes when the grants or the denials do.
 */
public record EffectivePermissions(String version, List<Grant> grants, List<Grant> denials) {
  private static final int VERSION_LENGTH = 16;

  public EffectivePermissions {
    grants = List.copyOf(grants);
    denials = List.copyOf(denials);
  }

  /**
   * Computes the permissions of somebody who holds those role codes.
   *
   * @param held base codes and {@code CUSTOM:<uuid>}; any other code adds nothing
   * @param active the custom roles the institution has: a held one that is not among them, such as
   *     one of another institution, adds nothing
   * @param direct what was given or denied to this person apart from their roles
   */
  public static EffectivePermissions of(
      Set<String> held, Collection<CustomRole> active, Collection<DirectPermission> direct) {
    Map<String, Set<Scope>> joined = new TreeMap<>();
    add(joined, BaseRolePermissions.baseline());
    add(joined, BaseRolePermissions.of(held));
    for (CustomRole role : active) {
      if (held.contains(role.tokenValue())) {
        add(joined, ofCustomRole(role));
      }
    }
    Map<String, Set<Scope>> denied = new TreeMap<>();
    for (DirectPermission one : direct) {
      // A permission the matrix no longer has reaches nothing.
      if (!one.reach().isEmpty()) {
        Map<String, Set<Scope>> into =
            one.effect() == DirectPermission.Effect.DENY ? denied : joined;
        add(into, List.of(new Grant(one.permission(), one.reach())));
      }
    }
    denied.forEach(
        (permission, scopes) ->
            joined.computeIfPresent(
                permission,
                (key, scopesHeld) -> {
                  scopesHeld.removeAll(scopes);
                  return scopesHeld.isEmpty() ? null : scopesHeld;
                }));
    List<Grant> grants = grantsOf(joined);
    List<Grant> denials = grantsOf(denied);
    return new EffectivePermissions(versionOf(grants, denials), grants, denials);
  }

  private static List<Grant> grantsOf(Map<String, Set<Scope>> byPermission) {
    return byPermission.entrySet().stream()
        .map(entry -> new Grant(entry.getKey(), entry.getValue()))
        .toList();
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

  /** The start of the SHA-256 of the grants and then the denials, written one per line. */
  private static String versionOf(List<Grant> grants, List<Grant> denials) {
    StringBuilder content = new StringBuilder();
    write(content, "", grants);
    write(content, "-", denials);
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(content.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest).substring(0, VERSION_LENGTH);
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException("SHA-256 is not available", missing);
    }
  }

  private static void write(StringBuilder content, String mark, List<Grant> grants) {
    for (Grant grant : grants) {
      content.append(mark).append(grant.permission()).append(':');
      grant.scopes().forEach(scope -> content.append(scope.code()));
      content.append('\n');
    }
  }
}
