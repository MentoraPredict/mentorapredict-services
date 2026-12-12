package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.ChangeResult;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.NewVersion;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import ec.edu.mentora.tenant.domain.parameter.ParameterRules.Reason;
import ec.edu.mentora.tenant.interfaces.rest.api.ParametersApi;
import ec.edu.mentora.tenant.interfaces.rest.model.ParameterChange;
import ec.edu.mentora.tenant.interfaces.rest.model.ParameterHistory;
import ec.edu.mentora.tenant.interfaces.rest.model.ParameterList;
import ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the parameters of the institution of the installation. */
@RestController
public class ParameterController implements ParametersApi {

  private final ParameterUseCase parameters;

  public ParameterController(ParameterUseCase parameters) {
    this.parameters = parameters;
  }

  @Override
  public ResponseEntity<ParameterList> listParameters() {
    return ResponseEntity.ok(ParameterMapper.list(parameters.list(TenantContext.require())));
  }

  @Override
  public ResponseEntity<ParameterVersion> readParameterAt(String code, @Nullable LocalDate at) {
    return parameters
        .valueAt(TenantContext.require(), known(code), at)
        .map(found -> ResponseEntity.ok(ParameterMapper.version(found)))
        .orElseThrow(
            () -> problem(HttpStatus.NOT_FOUND, "The parameter had no version on that day"));
  }

  @Override
  public ResponseEntity<ParameterHistory> readParameterHistory(String code) {
    return ResponseEntity.ok(
        ParameterMapper.history(parameters.history(TenantContext.require(), known(code))));
  }

  @Override
  public ResponseEntity<ParameterVersion> changeParameter(String code, ParameterChange change) {
    ParameterCode parameter = known(code);
    ChangeResult result =
        parameters.change(TenantContext.require(), SignedInUser.id(), parameter, request(change));
    Reason reason = result.verdict().reason();
    return switch (reason) {
      case ALLOWED ->
          ResponseEntity.ok(ParameterMapper.version(Objects.requireNonNull(result.added())));
      case VALID_FROM_IN_THE_PAST ->
          throw new RuleRejection(
              HttpStatus.CONFLICT,
              reason.name(),
              "The version cannot start before today",
              List.of());
      case VALID_FROM_NOT_AFTER_LATEST ->
          throw new RuleRejection(
              HttpStatus.CONFLICT,
              reason.name(),
              "The version has to start after the newest one",
              List.of());
    };
  }

  private static NewVersion request(ParameterChange change) {
    try {
      return ParameterMapper.newVersion(change);
    } catch (IllegalArgumentException invalid) {
      // The domain refuses what the schema cannot say, such as a supporting document of spaces.
      throw problem(HttpStatus.BAD_REQUEST, "The supporting document cannot be empty");
    }
  }

  private static ParameterCode known(String code) {
    return ParameterCode.find(code)
        .orElseThrow(() -> problem(HttpStatus.NOT_FOUND, "There is no such parameter"));
  }

  private static ErrorResponseException problem(HttpStatus status, String detail) {
    return new ErrorResponseException(
        status, ProblemDetail.forStatusAndDetail(status, detail), null);
  }
}
