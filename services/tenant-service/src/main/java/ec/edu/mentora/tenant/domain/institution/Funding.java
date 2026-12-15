package ec.edu.mentora.tenant.domain.institution;

/** How a school is financed (sostenimiento). */
public enum Funding {
  FISCAL,
  FISCOMISIONAL,
  MUNICIPAL,
  PARTICULAR;

  /** Only schools that charge pensions may have the pensions module. */
  public boolean allowsPensions() {
    return this == FISCOMISIONAL || this == PARTICULAR;
  }
}
