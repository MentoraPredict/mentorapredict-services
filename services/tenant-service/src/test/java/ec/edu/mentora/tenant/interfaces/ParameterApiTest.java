package ec.edu.mentora.tenant.interfaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.tenant.FakeParameterStore;
import ec.edu.mentora.tenant.domain.institution.EducationModel;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.OfferType;
import ec.edu.mentora.tenant.domain.institution.SchoolCalendar;
import ec.edu.mentora.tenant.domain.parameter.ParameterCode;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The routes of the parameters with the security filters, without a database. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInstitution.class)
class ParameterApiTest {
  private static final String TID = TestInstitution.ID.toString();
  private static final String ADMINISTRATOR = "0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11";
  private static final String MEMBER = "INSTITUTION_MEMBER";
  private static final String PERIODS = "/v1/parameters/GRADING_PERIODS";

  @Autowired private MockMvc mvc;
  @Autowired private FakeParameterStore store;

  /** The context is shared with other tests, so each one starts from the initial values. */
  @BeforeEach
  void resetParameters() {
    store.reset();
  }

  private static LocalDate today() {
    return LocalDate.now(SchoolCalendar.ZONE);
  }

  private static RequestPostProcessor administrator() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", TID))
        .authorities(new SimpleGrantedAuthority(MEMBER), new SimpleGrantedAuthority("ROLE_ADM"));
  }

  private static RequestPostProcessor teacher() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", TID))
        .authorities(new SimpleGrantedAuthority(MEMBER), new SimpleGrantedAuthority("ROLE_DOC"));
  }

  private static RequestPostProcessor ofAnotherInstitution() {
    return jwt()
        .jwt(token -> token.subject(ADMINISTRATOR).claim("tid", UUID.randomUUID().toString()));
  }

  private static String body(int count, String type, LocalDate from, String document) {
    String extra = document == null ? "" : ",\"supportingDocument\":\"" + document + "\"";
    return "{\"value\":{\"count\":%d,\"type\":\"%s\"},\"validFrom\":\"%s\"%s}"
        .formatted(count, type, from, extra);
  }

  private ResultActions change(String body, RequestPostProcessor user) throws Exception {
    return mvc.perform(
        put(PERIODS).with(user).contentType(MediaType.APPLICATION_JSON).content(body));
  }

  @Test
  void anyUserOfTheInstitutionSeesTheCurrentValueOfEveryParameter() throws Exception {
    mvc.perform(get("/v1/parameters").with(teacher()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.parameters.length()").value(1))
        .andExpect(jsonPath("$.parameters[0].code").value("GRADING_PERIODS"))
        .andExpect(jsonPath("$.parameters[0].current.value.count").value(3))
        .andExpect(jsonPath("$.parameters[0].current.value.type").value("TRIMESTRAL"))
        .andExpect(jsonPath("$.parameters[0].current.validFrom").value("2000-01-01"))
        .andExpect(jsonPath("$.parameters[0].current.validUntil").doesNotExist())
        .andExpect(jsonPath("$.parameters[0].current.createdBy").doesNotExist())
        .andExpect(jsonPath("$.parameters[0].scheduled").isEmpty());
  }

  @Test
  void readingNeedsAValidTokenOfThisInstitution() throws Exception {
    mvc.perform(get("/v1/parameters")).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/parameters").with(ofAnotherInstitution()))
        .andExpect(status().isForbidden());
    mvc.perform(get(PERIODS).with(ofAnotherInstitution())).andExpect(status().isForbidden());
    mvc.perform(get(PERIODS)).andExpect(status().isUnauthorized());
  }

  @Test
  void anyMemberReadsTheValueOfADay() throws Exception {
    mvc.perform(get(PERIODS).with(teacher()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.value.count").value(3));
    mvc.perform(get(PERIODS).param("at", "2024-03-01").with(teacher()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.validFrom").value("2000-01-01"));
  }

  @Test
  void aDayBeforeTheFirstVersionAnswers404() throws Exception {
    mvc.perform(get(PERIODS).param("at", "1999-12-31").with(teacher()))
        .andExpect(status().isNotFound());
  }

  @Test
  void aDayThatIsNotADateIsABadRequest() throws Exception {
    mvc.perform(get(PERIODS).param("at", "ayer").with(teacher()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void anUnknownParameterAnswers404OnEveryRoute() throws Exception {
    mvc.perform(get("/v1/parameters/OTHER").with(teacher())).andExpect(status().isNotFound());
    mvc.perform(get("/v1/parameters/OTHER/history").with(administrator()))
        .andExpect(status().isNotFound());
    mvc.perform(
            put("/v1/parameters/OTHER")
                .with(administrator())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(3, "TRIMESTRAL", today(), null)))
        .andExpect(status().isNotFound());
  }

  @Test
  void anAdministratorAddsAVersionAndThePastDoesNotChange() throws Exception {
    LocalDate from = today().plusMonths(8);

    change(body(2, "QUIMESTRAL", from, "Resolución 12"), administrator())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("GRADING_PERIODS"))
        .andExpect(jsonPath("$.value.count").value(2))
        .andExpect(jsonPath("$.value.type").value("QUIMESTRAL"))
        .andExpect(jsonPath("$.validFrom").value(from.toString()))
        .andExpect(jsonPath("$.validUntil").doesNotExist())
        .andExpect(jsonPath("$.createdBy").value(ADMINISTRATOR))
        .andExpect(jsonPath("$.supportingDocument").value("Resolución 12"));

    mvc.perform(get(PERIODS).with(teacher()))
        .andExpect(jsonPath("$.value.count").value(3))
        .andExpect(jsonPath("$.validUntil").value(from.minusDays(1).toString()));
    mvc.perform(get(PERIODS).param("at", from.toString()).with(teacher()))
        .andExpect(jsonPath("$.value.count").value(2));
    mvc.perform(get("/v1/parameters").with(teacher()))
        .andExpect(jsonPath("$.parameters[0].scheduled.length()").value(1));
  }

  @Test
  void theHistoryListsEveryVersionFromTheOldestAndIsOnlyForAnAdministrator() throws Exception {
    change(body(2, "QUIMESTRAL", today().plusMonths(8), null), administrator())
        .andExpect(status().isOk());

    mvc.perform(get(PERIODS + "/history").with(administrator()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("GRADING_PERIODS"))
        .andExpect(jsonPath("$.versions.length()").value(2))
        .andExpect(jsonPath("$.versions[0].validFrom").value("2000-01-01"))
        .andExpect(jsonPath("$.versions[1].value.count").value(2));
    mvc.perform(get(PERIODS + "/history").with(teacher())).andExpect(status().isForbidden());
    mvc.perform(get(PERIODS + "/history")).andExpect(status().isUnauthorized());
  }

  @Test
  void onlyAnAdministratorChangesAParameter() throws Exception {
    String body = body(2, "QUIMESTRAL", today().plusDays(1), null);

    change(body, teacher()).andExpect(status().isForbidden());
    change(body, ofAnotherInstitution()).andExpect(status().isForbidden());
    mvc.perform(put(PERIODS).contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isUnauthorized());

    assertThat(store.history(TestInstitution.ID, ParameterCode.GRADING_PERIODS).all()).hasSize(1);
  }

  @Test
  void aVersionThatStartsBeforeTodayAnswers409WithTheCodeAtTheTop() throws Exception {
    change(body(2, "QUIMESTRAL", today().minusDays(1), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("VALID_FROM_IN_THE_PAST"));
  }

  @Test
  void aVersionThatDoesNotStartAfterTheLatestAnswers409() throws Exception {
    LocalDate from = today().plusDays(20);
    change(body(2, "QUIMESTRAL", from, null), administrator()).andExpect(status().isOk());

    change(body(4, "OTRO", from, null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("VALID_FROM_NOT_AFTER_LATEST"));
    change(body(4, "OTRO", from.minusDays(5), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("VALID_FROM_NOT_AFTER_LATEST"));
  }

  @Test
  void aValueOutsideTheRangeOrAnEmptyDocumentIsABadRequest() throws Exception {
    LocalDate from = today().plusDays(1);

    change(body(13, "OTRO", from, null), administrator()).andExpect(status().isBadRequest());
    change(body(0, "OTRO", from, null), administrator()).andExpect(status().isBadRequest());
    change(body(3, "SEMESTRAL", from, null), administrator()).andExpect(status().isBadRequest());
    change(body(3, "OTRO", from, ""), administrator()).andExpect(status().isBadRequest());
    change(body(3, "OTRO", from, "   "), administrator()).andExpect(status().isBadRequest());
    change(body(3, "OTRO", from, "x".repeat(201)), administrator())
        .andExpect(status().isBadRequest());
    change("{\"value\":{\"count\":3,\"type\":\"OTRO\"}}", administrator())
        .andExpect(status().isBadRequest());
    change("{}", administrator()).andExpect(status().isBadRequest());

    assertThat(store.history(TestInstitution.ID, ParameterCode.GRADING_PERIODS).all()).hasSize(1);
  }

  private void classify(Funding funding, EducationModel model, OfferType offer) {
    store.classify(new Classification(funding, null, model, offer));
  }

  @Test
  void aChangeOfPeriodsThatStartsTodayIsRefusedBecauseItRulesAComingYear() throws Exception {
    change(body(2, "QUIMESTRAL", today(), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("VALID_FROM_NOT_AFTER_TODAY"));
  }

  @Test
  void anOrdinaryPublicSchoolAcceptsOnlyThreePeriods() throws Exception {
    classify(Funding.FISCAL, null, null);

    change(body(2, "OTRO", today().plusDays(30), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PERIODS_MUST_BE_THREE"));
    change(body(3, "TRIMESTRAL", today().plusDays(30), null), administrator())
        .andExpect(status().isOk());
  }

  @Test
  void aBilingualOrExtraordinaryPublicSchoolAcceptsTwoOrMore() throws Exception {
    classify(Funding.FISCAL, EducationModel.INTERCULTURAL_BILINGUE, null);

    change(body(2, "OTRO", today().plusDays(30), null), administrator()).andExpect(status().isOk());
  }

  @Test
  void aSchoolThatIsNotPublicAcceptsTwoToTwelveAndNothingElse() throws Exception {
    classify(Funding.MUNICIPAL, null, null);

    change(body(1, "OTRO", today().plusDays(30), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PERIODS_OUT_OF_RANGE"));
    change(body(13, "OTRO", today().plusDays(30), null), administrator())
        .andExpect(status().isBadRequest());
    change(body(12, "OTRO", today().plusDays(30), null), administrator())
        .andExpect(status().isOk());
  }

  @Test
  void withoutAFundingTheChangeIsRefused() throws Exception {
    classify(null, null, null);

    change(body(3, "TRIMESTRAL", today().plusDays(30), null), administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("FUNDING_NOT_REGISTERED"));
  }

  private ResultActions archive(String day, RequestPostProcessor user) throws Exception {
    return mvc.perform(post(PERIODS + "/versions/" + day + "/archive").with(user));
  }

  @Test
  void anAdministratorArchivesAScheduledVersionAndTheHistoryKeepsIt() throws Exception {
    LocalDate day = today().plusDays(60);
    change(body(4, "OTRO", day, null), administrator()).andExpect(status().isOk());

    archive(day.toString(), administrator())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.validFrom").value(day.toString()))
        .andExpect(jsonPath("$.archivedAt").exists())
        .andExpect(jsonPath("$.archivedBy").value(ADMINISTRATOR))
        .andExpect(jsonPath("$.validUntil").doesNotExist());

    mvc.perform(get("/v1/parameters").with(teacher()))
        .andExpect(jsonPath("$.parameters[0].scheduled").isEmpty());
    mvc.perform(get(PERIODS + "/history").with(administrator()))
        .andExpect(jsonPath("$.versions.length()").value(2))
        .andExpect(jsonPath("$.versions[1].archivedAt").exists());
    change(body(3, "TRIMESTRAL", day, null), administrator()).andExpect(status().isOk());
  }

  @Test
  void aVersionThatAlreadyRulesAnswers409() throws Exception {
    archive("2000-01-01", administrator())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("VERSION_NOT_SCHEDULED"));
  }

  @Test
  void aDayWithoutAVersionOrAnUnknownParameterAnswers404() throws Exception {
    archive(today().plusDays(5).toString(), administrator()).andExpect(status().isNotFound());
    mvc.perform(
            post("/v1/parameters/OTHER/versions/" + today().plusDays(5) + "/archive")
                .with(administrator()))
        .andExpect(status().isNotFound());
  }

  @Test
  void onlyAnAdministratorArchivesAndTheDayHasToBeADate() throws Exception {
    LocalDate day = today().plusDays(60);

    archive(day.toString(), teacher()).andExpect(status().isForbidden());
    archive(day.toString(), ofAnotherInstitution()).andExpect(status().isForbidden());
    mvc.perform(post(PERIODS + "/versions/" + day + "/archive"))
        .andExpect(status().isUnauthorized());
    archive("manana", administrator()).andExpect(status().isBadRequest());
  }
}
