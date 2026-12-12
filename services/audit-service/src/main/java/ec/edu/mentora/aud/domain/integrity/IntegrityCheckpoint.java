package ec.edu.mentora.aud.domain.integrity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * A signed seal over the records stored since the previous one.
 *
 * @param id the checkpoint
 * @param number the position among the checkpoints of the institution, from 1
 * @param fromRecordNumber the first record covered
 * @param toRecordNumber the last record covered
 * @param recordsHash the hash of the last record covered, which depends on all the ones before it
 * @param previousCheckpointHash the hash of the previous checkpoint; sixty-four zeros in the first
 * @param signedAt when it was signed
 * @param keyId which key signed it
 * @param signature the signature of {@link #signedContent(UUID)} in base64
 */
public record IntegrityCheckpoint(
    UUID id,
    long number,
    long fromRecordNumber,
    long toRecordNumber,
    String recordsHash,
    String previousCheckpointHash,
    Instant signedAt,
    String keyId,
    String signature) {

  /** The hash that stands for "no previous record" or "no previous checkpoint". */
  public static final String ZERO_HASH = "0".repeat(64);

  /** The text that is signed. It names the institution so a checkpoint cannot move to another. */
  public String signedContent(UUID tenantId) {
    return String.join(
        "|",
        "mentora-audit-checkpoint-v1",
        tenantId.toString(),
        Long.toString(number),
        Long.toString(fromRecordNumber),
        Long.toString(toRecordNumber),
        recordsHash,
        previousCheckpointHash,
        signedAt.toString());
  }

  /** The same checkpoint with the key and the signature that vouch for it. */
  public IntegrityCheckpoint signedWith(String signingKeyId, String signatureValue) {
    return new IntegrityCheckpoint(
        id,
        number,
        fromRecordNumber,
        toRecordNumber,
        recordsHash,
        previousCheckpointHash,
        signedAt,
        signingKeyId,
        signatureValue);
  }

  /** The hash the next checkpoint carries as its previous one: it covers the signature too. */
  public String hash(UUID tenantId) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      digest.update(signedContent(tenantId).getBytes(StandardCharsets.UTF_8));
      digest.update((byte) '|');
      digest.update(signature.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("Every Java platform has SHA-256", impossible);
    }
  }
}
