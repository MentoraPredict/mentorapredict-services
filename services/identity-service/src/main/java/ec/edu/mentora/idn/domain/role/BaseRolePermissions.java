package ec.edu.mentora.idn.domain.role;

import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What each base role may do: a permission {@code <service>.<resource>.<action>} plus the scopes it
 * reaches. It is the matrix of {@code libs/contracts/identity/base-role-permissions-v1.md}, and a
 * test keeps both identical. The matrix is also the ceiling of any other grant: nobody can hold a
 * (permission, scope) pair that no base role has.
 *
 * <p>The scope is only named here. Each service turns it into records with its own data.
 */
public final class BaseRolePermissions {
  /** The records a grant reaches inside the institution of the token. */
  public enum Scope {
    INSTITUTION('i'),
    CLASSES('c'),
    TUTORED('t'),
    REPRESENTED('h'),
    OWN('p'),
    BACCALAUREATE('b'),
    PUBLIC('g');

    private final char code;

    Scope(char code) {
      this.code = code;
    }

    /** The letter the contract and the services use for the scope. */
    public char code() {
      return code;
    }

    public static Scope of(char code) {
      for (Scope scope : values()) {
        if (scope.code == code) {
          return scope;
        }
      }
      throw new IllegalArgumentException("Unknown scope " + code);
    }
  }

  /** A permission and the scopes it reaches. */
  public record Grant(String permission, Set<Scope> scopes) {
    public Grant {
      if (scopes.isEmpty()) {
        throw new IllegalArgumentException("A grant needs a scope");
      }
      scopes = Collections.unmodifiableSet(EnumSet.copyOf(scopes));
    }
  }

  /**
   * One row per resource: the resource, then the cell of each base role in the order of {@link
   * BaseRole}. A cell is a list of groups; a group is the letters of the actions, a colon and the
   * scopes: {@code CRU:c R:t}. A dash means no access.
   */
  private static final String MATRIX =
      """
      idn.account|CRUD:i|R:i|-|-|-|-|-|-|-|-
      idn.role|CRUD:i|R:i|-|-|-|-|-|-|-|-
      idn.role-assignment|RCD:i|R:i|-|-|-|-|-|-|-|-
      idn.grant|RCD:i|R:i|-|-|-|-|-|-|-|-
      idn.access-method|CRUD:i|R:i|-|-|-|-|-|-|-|-
      idn.session|RV:i|-|-|-|-|-|-|-|-|-
      idn.support-access|RA:i|R:i|-|-|-|-|-|-|-|-
      idn.history|RC:i|R:i|-|-|-|-|-|-|-|-
      idn.profile|RU:p|RU:p|RU:p|RU:p|RU:p|RU:p|RU:p|RU:p|RU:p|RU:p
      ten.institution|RU:i|R:i|R:i|-|-|-|-|-|-|-
      ten.module|R:i|R:i|R:i|R:i|R:i|R:i|R:i|R:i|R:i|R:i
      aud.log|R:i|R:i|-|-|-|-|R:h|R:p|-|-
      dir.connector|CRU:i|-|-|-|-|-|-|-|-|-
      itg.connector|CRU:i|R:i|-|-|-|-|-|-|-|-
      itg.payment-gateway|-|-|-|-|-|-|-|-|RU:i|-
      bil.charge|-|R:i|-|-|-|-|R:h|-|CRUDA:i|-
      bil.payment|-|-|-|-|-|-|CR:h|-|CR:i|-
      bil.config|RU:i|-|-|-|-|-|-|-|-|-
      dcm.content|R:g|R:g|R:g|R:g|R:g|R:g|R:g|R:g|R:g|R:g
      dcm.comment|C:p|C:p|C:p|C:p|C:p|C:p|C:p|C:p|C:p|C:p
      peo.person|CRUD:i|R:i|CRU:i|R:i|R:c,t|RU:p|RU:h|R:i|-|-
      peo.person-minimal|-|-|-|-|-|-|-|-|R:i|R:b
      peo.person-sensitive|-|-|-|-|-|-|-|R:i|-|-
      peo.data-right|-|-|-|-|-|-|C:h|-|-|-
      aca.plan|CRUD:i|RA:i|R:i|R:i|R:p,t|R:p|R:h|R:i|-|R:i
      enr.enrollment|RU:i|RA:i|CRU:i|-|R:t|R:p|CRU:h|R:i|R:i|-
      msg.message|-|CRA:i|CR:i|CR:i|CR:c,t|R:p C:p|R:h C:p|CR:i|CR:i|CR:b
      msg.template|CRU:i|-|-|-|-|-|-|-|-|-
      msg.preference|-|-|-|-|-|RU:p|RU:p|-|-|-
      wel.case|-|-|-|-|-|-|-|CRUA:i|-|-
      wel.case-summary|-|R:i|-|-|R:t|-|R:h|-|-|-
      wel.referral|-|-|-|C:i|C:c,t|-|-|-|-|-
      wel.help-request|-|-|-|-|-|C:p|-|-|-|-
      cnv.incident|-|RA:i|-|CRU:i|CR:c,t U:t|R:p|R:h|R:i|-|-
      cnv.statement|-|-|-|-|-|C:p|C:h|-|-|-
      cnv.support-report|-|-|-|-|-|-|-|C:i|-|-
      cnv.certificate|-|-|R:i|-|-|-|-|-|-|-
      cnv.config|CRU:i|RA:i|-|-|-|-|-|-|-|-
      doc.document|CRU:i|RA:i|CR:i|R:i|CR:c,t|R:p|R:h|CR:i|CR:i|CR:b
      aul.classroom|CRU:i|RA:i|R:i|-|R:c,t|R:p|R:h|R:i|-|CRU:b
      aul.activity|-|-|-|-|CRUA:c|R:p|R:h|-|-|CRU:b
      aul.submission|-|-|-|-|RU:c|CRU:p|-|-|-|-
      aul.progress|-|R:i|-|-|R:t|-|R:h|R:i|-|-
      grd.grade|-|RA:i|R:i|R:i|CRU:c R:t|R:p|R:h|R:i|-|R:b
      grd.config|RU:i|-|-|-|-|-|-|-|-|-
      att.attendance|-|R:i|R:i|CRU:i|CRU:c R:t|R:p|R:h|R:i|-|R:b
      att.justification|-|RA:i|R:i|RA:i|R:c,t A:t|R:p|CR:h|R:i|-|R:b
      att.config|RU:i|-|-|-|-|-|-|-|-|-
      rsk.risk|-|R:i|-|R:i|R:c,t U:t|-|-|RU:i|-|-
      rsk.risk-aggregate|R:i|-|-|-|-|-|-|-|-|-
      rsk.threshold|RU:i|-|-|-|-|-|-|-|-|-
      anl.report|R:i|R:i|R:i|R:i|R:c,t|-|-|R:i|-|R:b
      anl.finance-report|R:i|R:i|-|-|-|-|-|-|R:i|-
      tec.program|RU:i|R:i|R:i|-|CRU:c|CR:p|R:h|-|-|CRUA:b
      agr.record|RU:i|R:i|-|-|CRU:c|CR:p|R:h|-|-|CRUA:b
      ind.record|RU:i|R:i|-|-|CRU:c|CR:p|R:h|-|-|CRUA:b
      """;

  private static final Map<Character, String> ACTIONS =
      Map.of(
          'R', "read",
          'C', "create",
          'U', "update",
          'D', "delete",
          'A', "approve",
          'V', "revoke");

  private static final Map<BaseRole, Map<String, Set<Scope>>> GRANTS = parse();

  private BaseRolePermissions() {}

  /**
   * What every member of the institution may do, with roles or without them: section 3.1 of the
   * contract of the matrix.
   */
  public static List<Grant> baseline() {
    return List.of(
        new Grant("dcm.comment.create", Set.of(Scope.OWN)),
        new Grant("dcm.content.read", Set.of(Scope.PUBLIC)),
        new Grant("idn.profile.read", Set.of(Scope.OWN)),
        new Grant("idn.profile.update", Set.of(Scope.OWN)),
        new Grant("ten.module.read", Set.of(Scope.INSTITUTION)));
  }

  /** The grants of a base role, in alphabetical order of permission. */
  public static List<Grant> of(BaseRole role) {
    return grantsOf(byRole(role));
  }

  /**
   * The grants of all the roles together, with the scopes of the same permission joined. Codes that
   * are not base roles (custom roles, platform roles) add nothing.
   */
  public static List<Grant> of(Collection<String> roleCodes) {
    Map<String, Set<Scope>> joined = new TreeMap<>();
    for (BaseRole role : BaseRole.values()) {
      if (!roleCodes.contains(role.name())) {
        continue;
      }
      for (Map.Entry<String, Set<Scope>> grant : byRole(role).entrySet()) {
        Set<Scope> scopes = joined.computeIfAbsent(grant.getKey(), key -> newScopes());
        scopes.addAll(grant.getValue());
      }
    }
    return grantsOf(joined);
  }

  /** Every permission some base role has, in alphabetical order. */
  public static Set<String> permissions() {
    Set<String> all = new TreeSet<>();
    for (Map<String, Set<Scope>> grants : GRANTS.values()) {
      all.addAll(grants.keySet());
    }
    return Collections.unmodifiableSet(all);
  }

  /** The widest scopes any base role has for the permission; empty if none has it. */
  public static Set<Scope> ceiling(String permission) {
    Set<Scope> scopes = newScopes();
    for (Map<String, Set<Scope>> grants : GRANTS.values()) {
      scopes.addAll(grants.getOrDefault(permission, Set.of()));
    }
    return Collections.unmodifiableSet(scopes);
  }

  private static Map<String, Set<Scope>> byRole(BaseRole role) {
    return Objects.requireNonNull(GRANTS.get(role));
  }

  private static Set<Scope> newScopes() {
    return EnumSet.noneOf(Scope.class);
  }

  private static List<Grant> grantsOf(Map<String, Set<Scope>> byPermission) {
    List<Grant> grants = new ArrayList<>();
    for (Map.Entry<String, Set<Scope>> entry : byPermission.entrySet()) {
      grants.add(new Grant(entry.getKey(), entry.getValue()));
    }
    return List.copyOf(grants);
  }

  private static Map<BaseRole, Map<String, Set<Scope>>> parse() {
    BaseRole[] roles = BaseRole.values();
    List<Map<String, Set<Scope>>> columns = new ArrayList<>();
    for (int i = 0; i < roles.length; i++) {
      columns.add(new TreeMap<>());
    }
    for (String line : MATRIX.strip().split("\n", -1)) {
      String[] cells = line.split("[|]", -1);
      if (cells.length != roles.length + 1) {
        throw new IllegalStateException("Malformed row of the permission matrix: " + line);
      }
      for (int i = 0; i < roles.length; i++) {
        addCell(columns.get(i), cells[0], cells[i + 1]);
      }
    }
    Map<BaseRole, Map<String, Set<Scope>>> grants = new EnumMap<>(BaseRole.class);
    for (int i = 0; i < roles.length; i++) {
      grants.put(roles[i], columns.get(i));
    }
    return grants;
  }

  private static void addCell(Map<String, Set<Scope>> into, String resource, String cell) {
    if (cell.equals("-")) {
      return;
    }
    for (String group : cell.split(" ", -1)) {
      String[] parts = group.split(":", -1);
      for (char letter : parts[0].toCharArray()) {
        String permission = resource + "." + ACTIONS.get(letter);
        Set<Scope> scopes = into.computeIfAbsent(permission, key -> newScopes());
        for (String scope : parts[1].split(",", -1)) {
          scopes.add(Scope.of(scope.charAt(0)));
        }
      }
    }
  }
}
