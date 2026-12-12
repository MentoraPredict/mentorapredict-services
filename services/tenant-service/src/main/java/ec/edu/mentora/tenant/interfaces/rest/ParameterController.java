package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.ArchiveResult;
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
    ParameterCode parameter = known(code);
    return ResponseEntity.ok(
        ParameterMapper.history(
            parameters.history(TenantContext.require(), parameter),
            parameters.archived(TenantContext.require(), parameter)));
  }

  @Override
  public ResponseEntity<ParameterVersion> changeParameter(String code, ParameterChange change) {
    ParameterCode parameter = known(code);
    ChangeResult result =
        parameters.change(TenantContext.require(), SignedInUser.id(), parameter, request(change));
    Reason reason = result.verdict().reason();
    if (reason == Reason.ALLOWED) {
      return ResponseEntity.ok(ParameterMapper.version(Objects.requireNonNull(result.added())));
    }
    throw new RuleRejection(HttpStatus.CONFLICT, reason.name(), detail(reason), List.of());
  }

  private static String detail(Reason reason) {
    return switch (reason) {
      case ALLOWED -> throw new IllegalArgumentException("An allowed version has no rejection");
      case VALID_FROM_IN_THE_PAST -> "The version cannot start before today";
      case VALID_FROM_NOT_AFTER_LATEST -> "The version has to start after the newest one";
      case VALID_FROM_NOT_AFTER_TODAY ->
          "The grading periods only change for a coming school year: start after today";
      case FUNDING_NOT_REGISTERED ->
          "The funding of the institution is not registered, so its periods are not known";
      case PERIODS_MUST_BE_THREE -> "An ordinary public school has three grading periods";
      case PERIODS_OUT_OF_RANGE -> "The grading periods must be from 2 to 12";
      case VERSION_NOT_FOUND -> "The parameter has no version that starts that day";
      case VERSION_NOT_SCHEDULED -> "Only a version that has not started can be archived";
    };
  }

  @Override
  public ResponseEntity<ParameterVersion> archiveParameterVersion(
      String code, LocalDate validFrom) {
    ArchiveResult result =
        parameters.archive(TenantContext.require(), SignedInUser.id(), known(code), validFrom);
    Reason reason = result.verdict().reason();
    return switch (reason) {
      case ALLOWED ->
          ResponseEntity.ok(ParameterMapper.archived(Objects.requireNonNull(result.archived())));
      case VERSION_NOT_FOUND ->
          throw problem(HttpStatus.NOT_FOUND, "The parameter has no version that starts that day");
      default ->
          throw new RuleRejection(HttpStatus.CONFLICT, reason.name(), detail(reason), List.of());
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
