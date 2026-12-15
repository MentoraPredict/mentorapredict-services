package ec.edu.mentora.tenant.domain.institution;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The data of an institution that its administrator can correct.
 *
 * @param name name of the institution, one to {@value #NAME_MAX} characters
 * @param amie code of the Ministry of Education; empty until it is registered, and once written it
 *     can be corrected but not erased
 * @param classification how it is financed and its school calendar
 * @param location where it is
 */
public record InstitutionProfile(
    String name, @Nullable String amie, Classification classification, Location location) {
  /** Longest name. */
  public static final int NAME_MAX = 200;

  /** Longest AMIE. */
  public static final int AMIE_MAX = 20;

  /** Longest district. */
  public static final int DISTRICT_MAX = 40;

  /**
   * Checks the limits of the fields.
   *
   * @throws IllegalArgumentException when the name is blank or a text is longer than allowed
   */
  public InstitutionProfile {
    name = required(name, NAME_MAX, "name");
    amie = optional(amie, AMIE_MAX, "amie");
  }

  /**
   * Whether the institution can be registered: the AMIE, the funding, the regime, the district and
   * the area are written. The education model and the offer type are not needed, because without
   * them it counts as the national, ordinary one.
   */
  public boolean complete() {
    return amie != null
        && classification.funding() != null
        && classification.regime() != null
        && location.district() != null
        && location.area() != null;
  }

  /**
   * A new institution that has only a name. It starts as a public school ({@link Funding#FISCAL}),
   * the most common, and its administrator changes it if it is another.
   */
  public static InstitutionProfile named(String name) {
    return new InstitutionProfile(
        name, null, new Classification(Funding.FISCAL, null), new Location(null, null));
  }

  /**
   * How the institution is financed, its calendar and what it offers.
   *
   * @param funding sostenimiento, or null while it is not registered
   * @param regime school calendar, or null while it is not registered
   * @param educationModel model it follows, or null while it is not registered: it counts as the
   *     national one
   * @param offerType kind of offer, or null while it is not registered: it counts as ordinary
   */
  public record Classification(
      @Nullable Funding funding,
      @Nullable Regime regime,
      @Nullable EducationModel educationModel,
      @Nullable OfferType offerType) {

    /** A classification that does not say the model or the offer. */
    public Classification(@Nullable Funding funding, @Nullable Regime regime) {
      this(funding, regime, null, null);
    }

    /**
     * Whether it is a public school with the national model and the ordinary offer, the only one
     * whose grading periods are fixed by the regulation.
     */
    public boolean publicOrdinary() {
      return funding == Funding.FISCAL
          && educationModel != EducationModel.INTERCULTURAL_BILINGUE
          && offerType != OfferType.EXTRAORDINARIA;
    }
  }

  /**
   * Where the institution is.
   *
   * @param district district, or null while it is not registered
   * @param area urban or rural, or null while it is not registered
   */
  public record Location(@Nullable String district, @Nullable Area area) {
    /**
     * Checks the limit of the district.
     *
     * @throws IllegalArgumentException when the district is longer than allowed
     */
    public Location {
      district = optional(district, DISTRICT_MAX, "district");
    }
  }

  /**
   * What an administrator asks to change. A field that is null stays as it is.
   *
   * @param name new name
   * @param amie new AMIE
   * @param classification new funding or regime
   * @param location new district or area
   */
  public record Correction(
      @Nullable String name,
      @Nullable String amie,
      Classification classification,
      Location location) {}

  /** The data after the correction. */
  public InstitutionProfile correctedWith(Correction correction) {
    String newName = correction.name();
    return new InstitutionProfile(
        newName != null ? newName : name,
        pick(correction.amie(), amie),
        new Classification(
            pick(correction.classification().funding(), classification.funding()),
            pick(correction.classification().regime(), classification.regime()),
            pick(correction.classification().educationModel(), classification.educationModel()),
            pick(correction.classification().offerType(), classification.offerType())),
        new Location(
            pick(correction.location().district(), location.district()),
            pick(correction.location().area(), location.area())));
  }

  /** What differs between this data and the data that replaces it, field by field. */
  public List<FieldChange> changesTo(InstitutionProfile next) {
    List<FieldChange> changes = new ArrayList<>();
    track(changes, "name", name, next.name());
    track(changes, "amie", amie, next.amie());
    track(changes, "funding", classification.funding(), next.classification().funding());
    track(changes, "regime", classification.regime(), next.classification().regime());
    track(
        changes,
        "educationModel",
        classification.educationModel(),
        next.classification().educationModel());
    track(changes, "offerType", classification.offerType(), next.classification().offerType());
    track(changes, "district", location.district(), next.location().district());
    track(changes, "area", location.area(), next.location().area());
    return List.copyOf(changes);
  }

  /**
   * One field that changed. Values are text; null means the field had no value.
   *
   * @param field name of the field
   * @param before value before the change
   * @param after value after the change
   */
  public record FieldChange(String field, @Nullable String before, @Nullable String after) {}

  private static void track(
      List<FieldChange> changes, String field, @Nullable Object before, @Nullable Object after) {
    if (!Objects.equals(before, after)) {
      changes.add(new FieldChange(field, text(before), text(after)));
    }
  }

  private static @Nullable String text(@Nullable Object value) {
    return value == null ? null : value.toString();
  }

  private static <T> @Nullable T pick(@Nullable T change, @Nullable T current) {
    return change != null ? change : current;
  }

  private static String required(String value, int max, String field) {
    String trimmed = value.strip();
    if (trimmed.isEmpty() || trimmed.length() > max) {
      throw new IllegalArgumentException("The " + field + " must have 1 to " + max + " characters");
    }
    return trimmed;
  }

  private static @Nullable String optional(@Nullable String value, int max, String field) {
    return value == null ? null : required(value, max, field);
  }
}
