package ec.edu.mentora.aud.domain.integrity;

/**
 * The first record of a chain that does not match.
 *
 * @param number the record
 * @param reason what does not match
 */
public record ChainBreak(long number, IntegrityVerification.Reason reason) {}
