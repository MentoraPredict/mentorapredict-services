package ec.edu.mentora.aud.infrastructure.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * What the service reads from its environment.
 *
 * @param producers the services allowed to write to the audit topic; anything else is rejected
 * @param anomalies when a finding becomes an alert
 * @param signing the keys that sign the checkpoints
 */
@ConfigurationProperties("mentora.audit")
record AuditSettings(
    @DefaultValue({
          "identity-service",
          "tenant-service",
          "people-service",
          "academic-service",
          "admissions-service",
          "enrollment-service",
          "classroom-service",
          "attendance-service",
          "grading-service",
          "assignment-service",
          "quiz-service",
          "content-service",
          "schedule-service",
          "wellbeing-service",
          "family-engagement-service",
          "messaging-service",
          "official-document-service"
        })
        List<String> producers,
    @DefaultValue Anomalies anomalies,
    @DefaultValue Signing signing) {

  /**
   * @param minAccessCount accesses of one actor in 24 hours below which nothing is unusual
   * @param factor how many times the usual daily volume of the actor is unusual
   * @param baselineDays how many days before the window set the usual volume
   * @param gapGrace how long a missing sequence number may still arrive
   * @param silenceWindow how long a producer may be quiet while the others keep publishing
   */
  record Anomalies(
      @DefaultValue("200") long minAccessCount,
      @DefaultValue("5") double factor,
      @DefaultValue("14") int baselineDays,
      @DefaultValue("10m") Duration gapGrace,
      @DefaultValue("1h") Duration silenceWindow) {}

  /**
   * @param privateKeyFile PKCS#8 PEM of the key that signs now; empty means nothing is signed,
   *     except in the dev profile, which makes a key that lasts as long as the process
   * @param keyId the identifier of that key
   * @param publicKeysDirectory a directory with one {@code <keyId>.pub} per key, old ones included
   * @param privateKey the PEM text of the key that signs now, in place of the file, for where
   *     secrets arrive as variables
   * @param publicKey the PEM text of the public key of {@code privateKey}
   */
  record Signing(
      @DefaultValue("") String privateKeyFile,
      @DefaultValue("default") String keyId,
      @DefaultValue("") String publicKeysDirectory,
      @DefaultValue("") String privateKey,
      @DefaultValue("") String publicKey) {}
}
