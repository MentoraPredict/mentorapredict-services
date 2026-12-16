package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.interfaces.rest.api.AccessReportsApi;
import ec.edu.mentora.aud.interfaces.rest.model.AccessReportPage;
import ec.edu.mentora.aud.interfaces.security.Caller;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Who accessed one resource, by role. */
@RestController
class AccessReportsController implements AccessReportsApi {
  private final QueryRecordsUseCase queries;

  AccessReportsController(QueryRecordsUseCase queries) {
    this.queries = queries;
  }

  @Override
  public ResponseEntity<AccessReportPage> readAccessReport(
      String resourceType, UUID resourceId, Integer limit, @Nullable String cursor) {
    return ResponseEntity.ok(
        RestMappers.accesses(
            queries.accessReport(Caller.id(), resourceType, resourceId, limit, cursor)));
  }
}
