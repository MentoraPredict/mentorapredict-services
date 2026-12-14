package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase;
import ec.edu.mentora.tenant.application.port.in.InstitutionUseCase.CorrectionResult;
import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.Logo;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.Regime;
import ec.edu.mentora.tenant.interfaces.rest.api.InstitutionApi;
import ec.edu.mentora.tenant.interfaces.rest.model.AreaCode;
import ec.edu.mentora.tenant.interfaces.rest.model.EducationModelCode;
import ec.edu.mentora.tenant.interfaces.rest.model.FundingCode;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionCorrection;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionData;
import ec.edu.mentora.tenant.interfaces.rest.model.InstitutionStatusCode;
import ec.edu.mentora.tenant.interfaces.rest.model.OfferTypeCode;
import ec.edu.mentora.tenant.interfaces.rest.model.RegimeCode;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST adapter for the data of the institution of the installation. */
@RestController
public class InstitutionController implements InstitutionApi {

  private final InstitutionUseCase institutions;

  public InstitutionController(InstitutionUseCase institutions) {
    this.institutions = institutions;
  }

  @Override
  public ResponseEntity<InstitutionData> readInstitution() {
    UUID institution = TenantContext.require();
    return ResponseEntity.ok(
        data(institutions.read(institution)).logo(institutions.logo(institution)));
  }

  @Override
  public ResponseEntity<InstitutionData> correctInstitution(InstitutionCorrection request) {
    UUID institution = TenantContext.require();
    String logo = request.getLogo();
    // Refused before anything is corrected, so a bad logo leaves the institution as it was.
    if (logo != null && !Logo.acceptable(logo)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    CorrectionResult result =
        institutions.correct(institution, SignedInUser.id(), correction(request));
    if (result.outcome() == CorrectionResult.Outcome.CORRECTED && logo != null) {
      institutions.changeLogo(institution, SignedInUser.id(), logo);
    }
    return switch (result.outcome()) {
      case CORRECTED ->
          ResponseEntity.ok(
              data(Objects.requireNonNull(result.institution()))
                  .logo(institutions.logo(institution)));
      case FUNDING_CONFLICTS_WITH_MODULE ->
          throw rejection(
              "FUNDING_CONFLICTS_WITH_MODULE", "The funding does not allow a module that is on");
      case CLASSIFICATION_CONFLICTS_WITH_PERIODS ->
          throw rejection(
              "CLASSIFICATION_CONFLICTS_WITH_PERIODS",
              "An ordinary public school has three grading periods, and the ones in force or"
                  + " scheduled are not three");
    };
  }

  private static Correction correction(InstitutionCorrection request) {
    FundingCode funding = request.getFunding();
    RegimeCode regime = request.getRegime();
    EducationModelCode model = request.getEducationModel();
    OfferTypeCode offer = request.getOfferType();
    AreaCode area = request.getArea();
    return new Correction(
        request.getName(),
        request.getAmie(),
        new Classification(
            funding == null ? null : Funding.valueOf(funding.getValue()),
            regime == null ? null : Regime.valueOf(regime.getValue()),
            model == null ? null : EducationModel.valueOf(model.getValue()),
            offer == null ? null : OfferType.valueOf(offer.getValue())),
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
        .educationModel(code(profile.classification().educationModel()))
        .offerType(code(profile.classification().offerType()))
        .district(profile.location().district())
        .area(code(profile.location().area()))
        .registeredAt(
            institution.registeredAt() == null
                ? null
                : institution.registeredAt().atOffset(ZoneOffset.UTC));
  }

  private static @Nullable FundingCode code(@Nullable Funding funding) {
    return funding == null ? null : FundingCode.fromValue(funding.name());
  }

  private static @Nullable RegimeCode code(@Nullable Regime regime) {
    return regime == null ? null : RegimeCode.fromValue(regime.name());
  }

  private static @Nullable EducationModelCode code(@Nullable EducationModel model) {
    return model == null ? null : EducationModelCode.fromValue(model.name());
  }

  private static @Nullable OfferTypeCode code(@Nullable OfferType offer) {
    return offer == null ? null : OfferTypeCode.fromValue(offer.name());
  }

  private static @Nullable AreaCode code(@Nullable Area area) {
    return area == null ? null : AreaCode.fromValue(area.name());
  }

  /** A 409 whose body names the reason, as the contract says; see {@link ApiErrors}. */
  private static RuleRejection rejection(String code, String detail) {
    return new RuleRejection(HttpStatus.CONFLICT, code, detail, List.of());
  }
}
