package ec.edu.mentora.tenant.domain.institution;

/**
 * A module of the platform for one institution.
 *
 * @param code code of the module in the catalogue, such as {@code MOD-01}
 * @param contracted whether the institution may use it
 * @param enabled whether its administrator turned it on; only a contracted module can be on
 */
public record InstitutionModule(String code, boolean contracted, boolean enabled) {}
