package ec.edu.mentora.tenant.domain.parameter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One value that a parameter had, from the day it started. A version is only ever added: it never
 * changes, and the day it stops is the day before the next version starts.
 *
 * @param code the parameter
 * @param value what it was set to; it belongs to the same parameter
 * @param validFrom the first day it applies
 * @param authorId who added it, or null when the installation did or the token has no person
 * @param createdAt when it was added
 * @param supportingDocument optional text that backs the change, such as a resolution number
 */
public record ParameterVersion(
    ParameterCode code,
    ParameterValue value,
    LocalDate validFrom,
    @Nullable UUID authorId,
    Instant createdAt,
    @Nullable String supportingDocument) {
  /** The longest supporting document. */
  public static final int DOCUMENT_MAX = 200;

  /** Checks that the value belongs to the parameter and the document is not empty or too long. */
  public ParameterVersion {
    if (value.code() != code) {
      throw new IllegalArgumentException("The value does not belong to " + code);
    }
    requireUsefulDocument(supportingDocument);
  }

  /**
   * Checks a supporting document before a version exists, so a request can be refused early.
   *
   * @throws IllegalArgumentException when the text is only spaces or longer than {@value
   *     #DOCUMENT_MAX} characters
   */
  public static void requireUsefulDocument(@Nullable String supportingDocument) {
    if (supportingDocument != null
        && (supportingDocument.isBlank() || supportingDocument.length() > DOCUMENT_MAX)) {
      throw new IllegalArgumentException(
          "The supporting document must have from 1 to " + DOCUMENT_MAX + " characters");
    }
  }
}
