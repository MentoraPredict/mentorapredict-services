package ec.edu.mentora.aud.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.mentora.aud.Entries;
import ec.edu.mentora.aud.application.ServiceUnavailableException;
import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.platform.permission.PermissionEvaluator;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The routes, their authorization and how failures are answered. The use cases are mocked. */
@SpringBootTest
@AutoConfigureMockMvc
class AuditApiTest {
  private static final String RECORDS = "/v1/audit-records";

  @Autowired private MockMvc mvc;
  @MockitoBean private QueryRecordsUseCase queries;
  @MockitoBean private IntegrityUseCase integrity;
  @MockitoBean private AnomalyUseCase anomalies;
  @MockitoBean private PermissionEvaluator permissions;

  private final UUID tenant = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();

  @Test
  void withoutATokenEveryRouteAnswers401() throws Exception {
    mvc.perform(get(RECORDS)).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/integrity-checkpoints")).andExpect(status().isUnauthorized());
    mvc.perform(post("/v1/integrity-verifications")).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/anomaly-alerts")).andExpect(status().isUnauthorized());
  }

  @Test
  void aTokenWithoutTheRoleIsForbiddenOnEveryRoute() throws Exception {
    JwtRequestPostProcessor teacher = token("DOC");

    mvc.perform(get(RECORDS).with(teacher)).andExpect(status().isForbidden());
    mvc.perform(get(RECORDS + "/" + UUID.randomUUID()).with(teacher))
        .andExpect(status().isForbidden());
    mvc.perform(get("/v1/integrity-checkpoints").with(teacher)).andExpect(status().isForbidden());
    mvc.perform(post("/v1/integrity-verifications").with(teacher))
        .andExpect(status().isForbidden());
    mvc.perform(get("/v1/anomaly-alerts").with(teacher)).andExpect(status().isForbidden());
    verify(queries, never()).list(any(), any(), any(Integer.class), any());
  }

  @Test
  void anAdministratorWhoWasDeniedTheTrailIsRefusedOnEveryRoute() throws Exception {
    when(permissions.denies("aud.log.read")).thenReturn(true);
    JwtRequestPostProcessor admin = token("ADM");

    mvc.perform(get(RECORDS).with(admin)).andExpect(status().isForbidden());
    mvc.perform(get(RECORDS + "/" + UUID.randomUUID()).with(admin))
        .andExpect(status().isForbidden());
    mvc.perform(get("/v1/integrity-checkpoints").with(admin)).andExpect(status().isForbidden());
    mvc.perform(post("/v1/integrity-verifications").with(admin)).andExpect(status().isForbidden());
    mvc.perform(get("/v1/anomaly-alerts").with(admin)).andExpect(status().isForbidden());
    verify(queries, never()).list(any(), any(), any(Integer.class), any());
  }

  @Test
  void noRouteChangesOrRemovesRecords() throws Exception {
    JwtRequestPostProcessor admin = token("ADM");
    String one = RECORDS + "/" + UUID.randomUUID();

    mvc.perform(post(RECORDS).with(admin).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
    mvc.perform(put(one).with(admin).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
    mvc.perform(patch(one).with(admin).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
    mvc.perform(delete(one).with(admin)).andExpect(status().isForbidden());
    mvc.perform(delete(RECORDS).with(admin)).andExpect(status().isForbidden());
  }

  @Test
  void anAdministratorListsTheRecordsOfTheInstitutionOfTheToken() throws Exception {
    AtomicReference<UUID> seenTenant = new AtomicReference<>();
    doAnswer(
            call -> {
              seenTenant.set(TenantContext.require());
              return new Page<>(List.of(record()), "next");
            })
        .when(queries)
        .list(eq(user), any(RecordFilter.class), eq(50), isNull());

    mvc.perform(get(RECORDS).with(token("ADM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].number").value(1))
        .andExpect(jsonPath("$.items[0].producer").value("people-service"))
        .andExpect(jsonPath("$.items[0].hash").value("a".repeat(64)))
        .andExpect(jsonPath("$.nextCursor").value("next"));

    assertThat(seenTenant.get()).isEqualTo(tenant);
    assertThat(TenantContext.current()).as("cleared when the request ends").isEmpty();
  }

  @Test
  void anAdministratorListsTheAlertsFilteredByType() throws Exception {
    when(anomalies.list(eq(AnomalyType.SEQUENCE_GAP), eq(50), isNull()))
        .thenReturn(new Page<>(List.of(), null));

    mvc.perform(get("/v1/anomaly-alerts?type=SEQUENCE_GAP").with(token("ADM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items").isEmpty());

    verify(anomalies).list(eq(AnomalyType.SEQUENCE_GAP), eq(50), isNull());
  }

  @Test
  void theFiltersReachTheUseCase() throws Exception {
    UUID actor = UUID.randomUUID();
    when(queries.list(any(), any(), any(Integer.class), any()))
        .thenReturn(new Page<>(List.of(), null));

    mvc.perform(
            get(RECORDS)
                .with(token("ADM"))
                .param("actorId", actor.toString())
                .param("kind", "CHANGE")
                .param("producer", "people-service")
                .param("from", "2026-12-01T00:00:00Z")
                .param("to", "2026-12-02T00:00:00Z")
                .param("limit", "10")
                .param("cursor", "abc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items").isEmpty());

    ArgumentCaptor<RecordFilter> filter = ArgumentCaptor.forClass(RecordFilter.class);
    verify(queries).list(eq(user), filter.capture(), eq(10), eq("abc"));
    assertThat(filter.getValue().actorId()).isEqualTo(actor);
    assertThat(filter.getValue().kind()).isEqualTo(RecordKind.CHANGE);
    assertThat(filter.getValue().producer()).isEqualTo("people-service");
    assertThat(filter.getValue().from()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    assertThat(filter.getValue().to()).isEqualTo(Instant.parse("2026-12-02T00:00:00Z"));
  }

  @Test
  void aLimitOutsideTheContractAnswers400() throws Exception {
    mvc.perform(get(RECORDS).with(token("ADM")).param("limit", "500"))
        .andExpect(status().isBadRequest());
    mvc.perform(get(RECORDS).with(token("ADM")).param("limit", "0"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void aCursorTheServiceRefusesAnswersAProblem400() throws Exception {
    when(queries.list(any(), any(), any(Integer.class), any()))
        .thenThrow(new IllegalArgumentException("The cursor is not valid"));

    mvc.perform(get(RECORDS).with(token("ADM")).param("cursor", "garbage"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.detail").value("The cursor is not valid"));
  }

  @Test
  void aFailureOfTheStorageAnswers503WithoutDetails() throws Exception {
    when(queries.list(any(), any(), any(Integer.class), any()))
        .thenThrow(new ServiceUnavailableException("jdbc:postgresql://secret-host failed"));

    mvc.perform(get(RECORDS).with(token("ADM")))
        .andExpect(status().isServiceUnavailable())
        .andExpect(content().string(not(containsString("secret-host"))));
  }

  @Test
  void aTokenWhoseSubjectIsNotAUserIsForbiddenBecauseItCannotBeAudited() throws Exception {
    mvc.perform(
            get(RECORDS)
                .with(
                    jwt()
                        .jwt(
                            token ->
                                token.subject("service-account").claim("tid", tenant.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADM"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void aRecordIsReadOrAnswers404() throws Exception {
    UUID known = UUID.randomUUID();
    UUID unknown = UUID.randomUUID();
    when(queries.read(user, known)).thenReturn(Optional.of(record()));
    when(queries.read(user, unknown)).thenReturn(Optional.empty());

    mvc.perform(get(RECORDS + "/" + known).with(token("ADM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.previousHash").value("0".repeat(64)));
    mvc.perform(get(RECORDS + "/" + unknown).with(token("ADM"))).andExpect(status().isNotFound());
  }

  @Test
  void theVerificationStartsFromTheNumberInTheBodyOrFromTheFirst() throws Exception {
    when(integrity.verify(any()))
        .thenReturn(new IntegrityVerification(true, 1, 5, 1, null, null, null));

    mvc.perform(post("/v1/integrity-verifications").with(token("ADM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.intact").value(true))
        .andExpect(jsonPath("$.checkedTo").value(5));
    mvc.perform(
            post("/v1/integrity-verifications")
                .with(token("ADM"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromRecordNumber\":3}"))
        .andExpect(status().isOk());

    verify(integrity).verify(isNull());
    verify(integrity).verify(3L);
  }

  @Test
  void aFailedVerificationNamesTheFirstBrokenRecord() throws Exception {
    when(integrity.verify(any()))
        .thenReturn(
            new IntegrityVerification(
                false, 1, 9, 0, 4L, null, IntegrityVerification.Reason.RECORD_HASH_MISMATCH));

    mvc.perform(post("/v1/integrity-verifications").with(token("ADM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.intact").value(false))
        .andExpect(jsonPath("$.firstBrokenRecordNumber").value(4))
        .andExpect(jsonPath("$.reason").value("RECORD_HASH_MISMATCH"));
  }

  @Test
  void aVerificationStartingBelowOneAnswers400() throws Exception {
    when(integrity.verify(any())).thenThrow(new IllegalArgumentException("start at 1"));

    mvc.perform(
            post("/v1/integrity-verifications")
                .with(token("ADM"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromRecordNumber\":0}"))
        .andExpect(status().isBadRequest());
  }

  private JwtRequestPostProcessor token(String role) {
    return jwt()
        .jwt(token -> token.subject(user.toString()).claim("tid", tenant.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }

  private static AuditRecord record() {
    return new AuditRecord(
        Entries.reported(UUID.randomUUID(), UUID.randomUUID(), "people-service", 1),
        1,
        Entries.AT,
        "0".repeat(64),
        "a".repeat(64));
  }
}
