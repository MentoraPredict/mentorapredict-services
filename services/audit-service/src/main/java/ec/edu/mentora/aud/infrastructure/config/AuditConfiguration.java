package ec.edu.mentora.aud.infrastructure.config;

import ec.edu.mentora.aud.application.anomaly.AnomalyPolicy;
import ec.edu.mentora.aud.application.anomaly.AuditAnomalies;
import ec.edu.mentora.aud.application.breach.BreachRegistry;
import ec.edu.mentora.aud.application.integrity.AuditIntegrity;
import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.BreachUseCase;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.application.port.out.AcceptedProducers;
import ec.edu.mentora.aud.application.port.out.ActivityReader;
import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.BreachStore;
import ec.edu.mentora.aud.application.port.out.CheckpointSigner;
import ec.edu.mentora.aud.application.port.out.CheckpointStore;
import ec.edu.mentora.aud.application.port.out.RejectionLog;
import ec.edu.mentora.aud.application.port.out.TenantRegistry;
import ec.edu.mentora.aud.application.record.AuditIngestion;
import ec.edu.mentora.aud.application.record.AuditQueries;
import ec.edu.mentora.aud.application.translation.Translators;
import ec.edu.mentora.aud.infrastructure.crypto.Ed25519CheckpointSigner;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcActivityReader;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcAnomalyStore;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcAuditRecordStore;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcBreachStore;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcCheckpointStore;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcRejectionLog;
import ec.edu.mentora.aud.infrastructure.persistence.JdbcTenantRegistry;
import ec.edu.mentora.aud.infrastructure.persistence.TenantJdbc;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.id.UuidV7Generator;
import ec.edu.mentora.platform.time.ClockProvider;
import ec.edu.mentora.platform.time.SystemClockProvider;
import java.nio.file.Path;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.transaction.PlatformTransactionManager;

/** Assembles the use cases of the service from its adapters. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuditSettings.class)
class AuditConfiguration {

  @Bean
  ClockProvider clockProvider() {
    return new SystemClockProvider();
  }

  @Bean
  IdGenerator idGenerator(ClockProvider clock) {
    return new UuidV7Generator(clock.clock());
  }

  @Bean
  TenantJdbc tenantJdbc(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactions) {
    return new TenantJdbc(dataSources, transactions);
  }

  @Bean
  AuditRecordStore auditRecordStore(TenantJdbc db) {
    return new JdbcAuditRecordStore(db);
  }

  @Bean
  CheckpointStore checkpointStore(TenantJdbc db) {
    return new JdbcCheckpointStore(db);
  }

  @Bean
  AnomalyStore anomalyStore(TenantJdbc db) {
    return new JdbcAnomalyStore(db);
  }

  @Bean
  ActivityReader activityReader(TenantJdbc db) {
    return new JdbcActivityReader(db);
  }

  @Bean
  TenantRegistry tenantRegistry(TenantJdbc db) {
    return new JdbcTenantRegistry(db);
  }

  @Bean
  RejectionLog rejectionLog(TenantJdbc db) {
    return new JdbcRejectionLog(db);
  }

  @Bean
  AcceptedProducers acceptedProducers(AuditSettings settings) {
    Set<String> accepted = Set.copyOf(settings.producers());
    return accepted::contains;
  }

  @Bean
  CheckpointSigner checkpointSigner(AuditSettings settings, Environment environment) {
    AuditSettings.Signing signing = settings.signing();
    if (!signing.privateKey().isBlank()) {
      return Ed25519CheckpointSigner.fromPem(
          signing.privateKey(), signing.keyId(), signing.publicKey());
    }
    if (signing.privateKeyFile().isBlank() && environment.acceptsProfiles(Profiles.of("dev"))) {
      return Ed25519CheckpointSigner.ephemeral();
    }
    return Ed25519CheckpointSigner.fromFiles(
        signing.privateKeyFile().isBlank() ? null : Path.of(signing.privateKeyFile()),
        signing.keyId(),
        signing.publicKeysDirectory().isBlank() ? null : Path.of(signing.publicKeysDirectory()));
  }

  @Bean
  Translators translators() {
    return Translators.standard();
  }

  @Bean
  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  IngestionUseCase ingestionUseCase(
      AuditRecordStore records,
      AcceptedProducers producers,
      RejectionLog rejections,
      Translators translators,
      AnomalyStore alerts,
      IdGenerator ids,
      ClockProvider clock) {
    return new AuditIngestion(records, producers, rejections, translators, alerts, ids, clock);
  }

  @Bean
  BreachStore breachStore(TenantJdbc db) {
    return new JdbcBreachStore(db);
  }

  @Bean
  BreachUseCase breachUseCase(
      BreachStore breaches, AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    return new BreachRegistry(breaches, records, ids, clock);
  }

  @Bean
  QueryRecordsUseCase queryRecordsUseCase(
      AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    return new AuditQueries(records, ids, clock);
  }

  @Bean
  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  IntegrityUseCase integrityUseCase(
      AuditRecordStore records,
      CheckpointStore checkpoints,
      CheckpointSigner signer,
      AnomalyStore alerts,
      TenantRegistry tenants,
      IdGenerator ids,
      ClockProvider clock) {
    return new AuditIntegrity(records, checkpoints, signer, alerts, tenants, ids, clock);
  }

  @Bean
  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  AnomalyUseCase anomalyUseCase(
      ActivityReader activity,
      AnomalyStore alerts,
      TenantRegistry tenants,
      AuditSettings settings,
      IdGenerator ids,
      ClockProvider clock) {
    AuditSettings.Anomalies anomalies = settings.anomalies();
    AnomalyPolicy policy =
        new AnomalyPolicy(
            anomalies.minAccessCount(),
            anomalies.factor(),
            anomalies.baselineDays(),
            anomalies.gapGrace(),
            anomalies.silenceWindow());
    return new AuditAnomalies(activity, alerts, tenants, policy, ids, clock);
  }
}
