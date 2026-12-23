package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.application.translation.ParameterChangedTranslator;
import ec.edu.mentora.aud.application.translation.Translators;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Events that cannot be turned into a record are refused, never stored half read. */
class TranslatorRefusalsTest {
  private static final String PERMISSIONS = "EVT-IDN-PermisosModificados";

  private final Translators translators = Translators.standard();
  private final String person = UUID.randomUUID().toString();
  private final String account = UUID.randomUUID().toString();

  private void assertRefused(String type, String source, Map<String, Object> data, String message) {
    BusinessEvent event =
        new BusinessEvent(
            UUID.randomUUID(), type, source, UUID.randomUUID(), Instant.EPOCH, null, data);

    assertThatThrownBy(() -> translators.forType(type).orElseThrow().translate(event))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(message);
  }

  @Test
  void aPermissionChangeNeedsWhatChanged() {
    assertRefused(
        PERMISSIONS,
        "urn:mentora:identity-service",
        Map.of("personId", person, "accountId", account),
        "needs before or after");
    assertRefused(
        PERMISSIONS,
        "urn:mentora:identity-service",
        Map.of("personId", person, "accountId", account, "after", "DOC"),
        "needs permission");
  }

  @Test
  void onlyACustomRoleCanBeRedefined() {
    assertRefused(
        PERMISSIONS, "urn:mentora:identity-service", Map.of("role", "DOC"), "Only a custom role");
  }

  @Test
  void theSourceAndTheIdentifiersMustHaveTheirForm() {
    assertRefused(
        PERMISSIONS,
        "identity-service",
        Map.of("personId", person, "accountId", account, "role", "DOC", "after", "DOC"),
        "urn:mentora:<service>");
    assertRefused(
        PERMISSIONS,
        "urn:mentora:identity-service",
        Map.of("personId", person.toUpperCase(java.util.Locale.ROOT), "accountId", account),
        "lower case UUID");
  }

  @Test
  void aParameterChangeMustSayAKnownAction() {
    assertRefused(
        "EVT-TEN-ParametroModificado",
        "urn:mentora:tenant-service",
        Map.of("parametro", "grading", "accion", "BORRADA"),
        "unknown accion");
  }

  @Test
  void twoTranslatorsCannotTakeTheSameEvent() {
    ParameterChangedTranslator translator = new ParameterChangedTranslator();

    assertThatThrownBy(() -> new Translators(List.of(translator, translator)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Two translators");
  }
}
