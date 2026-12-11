package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult;
import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.Regime;
import ec.edu.mentora.tenant.interfaces.rest.api.InstitutionApi;
import ec.edu.mentora.tenant.interfaces.rest.model.AreaCode;
import ec.edu.mentora.tenant.interfaces.rest.model.FundingCode;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionCorrection;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionData;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionStatusCode;
import ec.edu.mentora.tenant.interfaces.rest.model.RegimeCode;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the data of the institution of the installation. */
@RestController
public class InstitutionController implements InstitutionApi {

  private final InstitutionUseCase institutions;

  public InstitutionController(InstitutionUseCase institutions) {
    this.institutions = institutions;
  }

  @Override
  public ResponseEntity<InstitutionData> readInstitution() {
    return ResponseEntity.ok(data(institutions.read(TenantContext.require())));
  }

  @Override
  public ResponseEntity<InstitutionData> correctInstitution(InstitutionCorrection request) {
    CorrectionResult result =
        institutions.correct(TenantContext.require(), SignedInUser.id(), correction(request));
    return switch (result.outcome()) {
      case CORRECTED -> ResponseEntity.ok(data(Objects.requireNonNull(result.institution())));
      case FUNDING_CONFLICTS_WITH_MODULE ->
          throw rejection("The funding does not allow a module that is on");
    };
  }

  private static Correction correction(InstitutionCorrection request) {
    FundingCode funding = request.getFunding();
    RegimeCode regime = request.getRegime();
    AreaCode area = request.getArea();
    return new Correction(
        request.getName(),
        request.getAmie(),
        new Classification(
            funding == null ? null : Funding.valueOf(funding.getValue()),
            regime == null ? null : Regime.valueOf(regime.getValue())),
        new Location(request.getDistrict(), area == null ? null : Area.valueOf(area.getValue())));
  }

  private static InstitutionData data(Institution institution) {
    InstitutionProfile profile = institution.profile();
    return new InstitutionData(
            institution.id(),
            profile.name(),
            InstitutionStatusCode.fromValue(institution.status().name()))
        .amie(profile.amie())
        .funding(code(profile.classification().funding()))
        .regime(code(profile.classification().regime()))
        .district(profile.location().district())
        .area(code(profile.location().area()));
  }

  private static @Nullable FundingCode code(@Nullable Funding funding) {
    return funding == null ? null : FundingCode.fromValue(funding.name());
  }

  private static @Nullable RegimeCode code(@Nullable Regime regime) {
    return regime == null ? null : RegimeCode.fromValue(regime.name());
  }

  private static @Nullable AreaCode code(@Nullable Area area) {
    return area == null ? null : AreaCode.fromValue(area.name());
  }

  /** A 409 whose body names the reason, as the contract says. */
  private static ErrorResponseException rejection(String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail);
    problem.setProperty("code", "FUNDING_CONFLICTS_WITH_MODULE");
    return new ErrorResponseException(HttpStatus.CONFLICT, problem, null);
  }
}
