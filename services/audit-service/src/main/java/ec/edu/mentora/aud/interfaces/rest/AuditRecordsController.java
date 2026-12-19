package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.interfaces.rest.api.AuditRecordsApi;
import ec.edu.mentora.aud.interfaces.rest.model.AuditRecord;
import ec.edu.mentora.aud.interfaces.rest.model.AuditRecordPage;
import ec.edu.mentora.aud.interfaces.rest.model.RecordKind;
import ec.edu.mentora.aud.interfaces.security.Caller;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Reads the records of the institution of the token. */
@RestController
class AuditRecordsController implements AuditRecordsApi {
  private final QueryRecordsUseCase queries;

  AuditRecordsController(QueryRecordsUseCase queries) {
    this.queries = queries;
  }

  @Override
  @SuppressWarnings("checkstyle:ParameterNumber") // The signature comes from the contract.
  public ResponseEntity<AuditRecordPage> listAuditRecords(
      @Nullable UUID actorId,
      @Nullable String resourceType,
      @Nullable UUID resourceId,
      @Nullable RecordKind kind,
      @Nullable String producer,
      @Nullable OffsetDateTime from,
      @Nullable OffsetDateTime to,
      Integer limit,
      @Nullable String cursor) {
    RecordFilter filter =
        new RecordFilter(
            actorId,
            resourceType,
            resourceId,
            kind == null ? null : ec.edu.mentora.aud.domain.record.RecordKind.valueOf(kind.name()),
            producer,
            from == null ? null : from.toInstant(),
            to == null ? null : to.toInstant());
    return ResponseEntity.ok(RestMappers.records(queries.list(Caller.id(), filter, limit, cursor)));
  }

  @Override
  public ResponseEntity<AuditRecord> readAuditRecord(UUID recordId) {
    return queries
        .read(Caller.id(), recordId)
        .map(record -> ResponseEntity.ok(RestMappers.record(record)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}
