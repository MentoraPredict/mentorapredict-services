package ec.edu.mentora.tenant.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.ParameterChanged;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

class KafkaEventPublisherTest {
  private final UUID institution = UUID.fromString("4d6f1c6e-52ab-4f0e-9d58-0a6c1d1b7a10");
  private final UUID eventId = UUID.fromString("0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11");
  private final Instant at = Instant.parse("2026-12-11T23:30:00Z");

  @SuppressWarnings("unchecked")
  private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

  private final KafkaEventPublisher publisher = new KafkaEventPublisher(kafka);

  @SuppressWarnings("unchecked")
  private Map<String, Object> envelope(boolean enabled) {
    return JsonMapper.builder()
        .build()
        .readValue(
            publisher.payload(institution, new ModuleSwitched(eventId, "MOD-05", enabled, at)),
            Map.class);
  }

  @SuppressWarnings("unchecked")
  @Test
  void aModuleTurnedOnIsAnActivationWithItsStartDate() {
    Map<String, Object> envelope = envelope(true);

    assertThat(envelope)
        .containsEntry("specversion", "1.0")
        .containsEntry("id", eventId.toString())
        .containsEntry("type", "EVT-TEN-ModuloActivado")
        .containsEntry("source", "urn:mentora:tenant-service")
        .containsEntry("tenantid", institution.toString())
        .containsEntry("time", "2026-12-11T23:30:00Z");
    assertThat((Map<String, Object>) envelope.get("data"))
        .containsEntry("tenantId", institution.toString())
        .containsEntry("modulo", "MOD-05")
        .containsEntry("fechaInicio", "2026-12-11")
        .containsEntry("parametros", Map.of());
  }

  @SuppressWarnings("unchecked")
  @Test
  void aModuleTurnedOffIsADeactivationThatKeepsTheData() {
    Map<String, Object> envelope = envelope(false);

    assertThat(envelope).containsEntry("type", "EVT-TEN-ModuloDesactivado");
    assertThat((Map<String, Object>) envelope.get("data"))
        .containsEntry("modulo", "MOD-05")
        .containsEntry("instante", "2026-12-11T23:30:00Z")
        .containsEntry("politicaDatos", "CONSERVAR");
  }

  @SuppressWarnings("unchecked")
  @Test
  void aChangeOfParameterCarriesBothValuesAndWhoMadeIt() {
    UUID author = UUID.randomUUID();
    ParameterChanged change =
        new ParameterChanged(
            eventId,
            "GRADING_PERIODS",
            ParameterChanged.Change.VERSION_ADDED,
            LocalDate.of(2027, 1, 4),
            "{\"count\": 3}",
            "{\"count\": 2}",
            author,
            at);

    Map<String, Object> envelope =
        JsonMapper.builder().build().readValue(publisher.payload(institution, change), Map.class);

    assertThat(envelope)
        .containsEntry("type", "EVT-TEN-ParametroModificado")
        .containsEntry("actor", author.toString());
    assertThat((Map<String, Object>) envelope.get("data"))
        .containsEntry("parametro", "GRADING_PERIODS")
        .containsEntry("accion", "VERSION_AGREGADA")
        .containsEntry("vigenteDesde", "2027-01-04")
        .containsEntry("valorAnterior", "{\"count\": 3}")
        .containsEntry("valorNuevo", "{\"count\": 2}");
  }

  @Test
  void theKeyIsTheInstitutionAndTheModuleAndItReturnsWhenTheBrokerAnswers() {
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.completedFuture(null));

    publisher.publish(institution, new ModuleSwitched(eventId, "MOD-05", false, at));

    ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
    verify(kafka).send(anyString(), key.capture(), anyString());
    assertThat(key.getValue()).isEqualTo(institution + ":MOD-05");
    verify(kafka).send(eq("mp.a.modulo.v1"), anyString(), anyString());
  }

  private InstitutionRegistered registration() {
    return new InstitutionRegistered(
        eventId,
        "17H00001",
        "Colegio",
        List.of("MOD-01", "MOD-02"),
        LocalDate.of(2026, 12, 11),
        at);
  }

  @SuppressWarnings("unchecked")
  @Test
  void aRegistrationIsAnInstitutionCreatedWithoutPlanNorDataLocation() {
    Map<String, Object> envelope =
        JsonMapper.builder()
            .build()
            .readValue(publisher.payload(institution, registration()), Map.class);

    assertThat(envelope)
        .containsEntry("id", eventId.toString())
        .containsEntry("type", "EVT-TEN-InstitucionCreada")
        .containsEntry("tenantid", institution.toString())
        .containsEntry("time", "2026-12-11T23:30:00Z");
    assertThat((Map<String, Object>) envelope.get("data"))
        .containsEntry("tenantId", institution.toString())
        .containsEntry("amie", "17H00001")
        .containsEntry("nombre", "Colegio")
        .containsEntry("modulosContratados", List.of("MOD-01", "MOD-02"))
        .containsEntry("fechaInicio", "2026-12-11")
        .doesNotContainKeys("plan", "ubicacionDatos");
  }

  @Test
  void aRegistrationGoesToItsOwnTopicKeyedByTheInstitution() {
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.completedFuture(null));

    publisher.publish(institution, registration());

    verify(kafka).send(eq("mp.a.institucion.v1"), eq(institution.toString()), anyString());
  }

  @Test
  void aBrokerThatFailsIsReportedAsUnavailable() {
    when(kafka.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

    assertThatThrownBy(
            () -> publisher.publish(institution, new ModuleSwitched(eventId, "MOD-05", true, at)))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
