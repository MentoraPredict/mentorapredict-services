package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.application.translation.Translators;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The records that audit-service derives from the business events that exist today. */
class TranslatorsTest {
  private final Translators translators = Translators.standard();
  private final UUID tenant = UUID.randomUUID();
  private final UUID eventId = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final Instant time = Instant.parse("2026-12-11T15:00:00Z");

  @Test
  void aCreatedUserBecomesAChangeOfTheAccountWithTheIdOfTheEvent() {
    AuditEntry entry =
        translate(
            "EVT-IDN-UsuarioCreado",
            "urn:mentora:identity-service",
            Map.of("personId", person.toString(), "accountId", account.toString()),
            null);

    assertThat(entry.id()).isEqualTo(eventId);
    assertThat(entry.tenantId()).isEqualTo(tenant);
    assertThat(entry.kind()).isEqualTo(RecordKind.CHANGE);
    assertThat(entry.origin()).isEqualTo(RecordOrigin.DERIVED);
    assertThat(entry.producer()).isEqualTo("identity-service");
    assertThat(entry.producerSequence()).isNull();
    assertThat(entry.resourceType()).isEqualTo("USER_ACCOUNT");
    assertThat(entry.resourceId()).isEqualTo(account);
    assertThat(entry.occurredAt()).isEqualTo(time);
    assertThat(entry.details()).containsEntry("personId", person.toString());
    assertThat(entry.changes())
        .singleElement()
        .satisfies(change -> assertThat(change.after()).isEqualTo("CREATED"));
  }

  @Test
  void withoutAnActorInTheEnvelopeTheSystemIsTheActor() {
    AuditEntry entry =
        translate(
            "EVT-IDN-UsuarioCreado",
            "urn:mentora:identity-service",
            Map.of("personId", person.toString(), "accountId", account.toString()),
            null);

    assertThat(entry.actorType()).isEqualTo(ActorType.SYSTEM);
    assertThat(entry.actorId()).isNull();
  }

  @Test
  void anActorNamedInTheEnvelopeIsKept() {
    UUID actor = UUID.randomUUID();
    AuditEntry entry =
        translate(
            "EVT-IDN-SesionesRevocadas",
            "urn:mentora:identity-service",
            Map.of(
                "personId",
                person.toString(),
                "accountId",
                account.toString(),
                "revokedBefore",
                "2026-12-11T15:00:00Z"),
            actor);

    assertThat(entry.actorType()).isEqualTo(ActorType.USER);
    assertThat(entry.actorId()).isEqualTo(actor);
    assertThat(entry.resourceType()).isEqualTo("USER_SESSIONS");
    assertThat(entry.details()).containsEntry("revokedBefore", "2026-12-11T15:00:00Z");
  }

  @Test
  void aModuleChangeIsAChangeOfTheInstitutionWithTheModuleInTheField() {
    AuditEntry on =
        translate(
            "EVT-TEN-ModuloActivado",
            "urn:mentora:tenant-service",
            Map.of("tenantId", tenant.toString(), "modulo", "MOD-05"),
            null);
    AuditEntry off =
        translate(
            "EVT-TEN-ModuloDesactivado",
            "urn:mentora:tenant-service",
            Map.of("tenantId", tenant.toString(), "modulo", "MOD-05"),
            null);

    assertThat(on.resourceType()).isEqualTo("INSTITUTION_MODULE");
    assertThat(on.resourceId()).isEqualTo(tenant);
    assertThat(on.changes())
        .containsExactly(new FieldChange("module.MOD-05", null, null, "INACTIVE", "ACTIVE"));
    assertThat(off.changes())
        .containsExactly(new FieldChange("module.MOD-05", null, null, "ACTIVE", "INACTIVE"));
    assertThat(on.purpose()).isEqualTo("MODULE_ACTIVATION");
    assertThat(off.purpose()).isEqualTo("MODULE_DEACTIVATION");
  }

  @Test
  void aRoleTakenKeepsTheRoleItWasAndWhoTookIt() {
    UUID administrator = UUID.randomUUID();
    AuditEntry entry =
        translate(
            "EVT-IDN-PermisosModificados",
            "urn:mentora:identity-service",
            Map.of(
                "personId",
                person.toString(),
                "accountId",
                account.toString(),
                "role",
                "DOC",
                "before",
                "DOC"),
            administrator);

    assertThat(entry.resourceType()).isEqualTo("USER_PERMISSIONS");
    assertThat(entry.resourceId()).isEqualTo(account);
    assertThat(entry.actorId()).isEqualTo(administrator);
    assertThat(entry.purpose()).isEqualTo("ROLE_CHANGE");
    assertThat(entry.changes()).containsExactly(new FieldChange("role", null, null, "DOC", null));
  }

  @Test
  void aDirectPermissionKeepsTheScopesBeforeAndAfter() {
    AuditEntry entry =
        translate(
            "EVT-IDN-PermisosModificados",
            "urn:mentora:identity-service",
            Map.of(
                "personId",
                person.toString(),
                "accountId",
                account.toString(),
                "permission",
                "grd.grade.update",
                "effect",
                "DENY",
                "before",
                "c",
                "after",
                "ct"),
            null);

    assertThat(entry.purpose()).isEqualTo("PERMISSION_CHANGE");
    assertThat(entry.changes())
        .containsExactly(
            new FieldChange("permission.deny:grd.grade.update", null, null, "c", "ct"));
  }

  @Test
  void aRedefinedCustomRoleKeepsThePermissionsAddedAndTakenAway() {
    UUID role = UUID.randomUUID();
    AuditEntry entry =
        translate(
            "EVT-IDN-PermisosModificados",
            "urn:mentora:identity-service",
            Map.of(
                "role",
                "CUSTOM:" + role,
                "before",
                "grd.grade.read,grd.grade.update",
                "after",
                "att.attendance.read,grd.grade.read"),
            null);

    assertThat(entry.resourceType()).isEqualTo("ROLE_DEFINITION");
    assertThat(entry.resourceId()).isEqualTo(role);
    assertThat(entry.purpose()).isEqualTo("ROLE_DEFINITION_CHANGE");
    assertThat(entry.changes())
        .containsExactly(
            new FieldChange("permission:grd.grade.update", null, null, "GRANTED", null),
            new FieldChange("permission:att.attendance.read", null, null, null, "GRANTED"));
  }

  @Test
  void aParameterChangeKeepsBothValues() {
    AuditEntry entry =
        translate(
            "EVT-TEN-ParametroModificado",
            "urn:mentora:tenant-service",
            Map.of(
                "tenantId",
                tenant.toString(),
                "parametro",
                "GRADING_PERIODS",
                "accion",
                "VERSION_AGREGADA",
                "vigenteDesde",
                "2027-01-04",
                "valorAnterior",
                "{\"count\": 3}",
                "valorNuevo",
                "{\"count\": 2}"),
            null);

    assertThat(entry.resourceType()).isEqualTo("INSTITUTION_PARAMETER");
    assertThat(entry.resourceId()).isEqualTo(tenant);
    assertThat(entry.purpose()).isEqualTo("PARAMETER_CHANGE");
    assertThat(entry.changes())
        .containsExactly(
            new FieldChange(
                "parameter.GRADING_PERIODS", null, null, "{\"count\": 3}", "{\"count\": 2}"));
  }

  @Test
  void dataThatIsNotWhatTheContractSaysIsRefused() {
    assertThatThrownBy(
            () ->
                translate(
                    "EVT-IDN-PermisosModificados",
                    "urn:mentora:identity-service",
                    Map.of(
                        "personId",
                        person.toString(),
                        "accountId",
                        account.toString(),
                        "role",
                        "DOC"),
                    null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                translate(
                    "EVT-IDN-UsuarioCreado",
                    "urn:mentora:identity-service",
                    Map.of("personId", person.toString()),
                    null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                translate(
                    "EVT-IDN-UsuarioCreado",
                    "https://example.org/identity",
                    Map.of("personId", person.toString(), "accountId", account.toString()),
                    null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aTypeWithoutATranslatorHasNone() {
    assertThat(translators.forType("EVT-IDN-InvitacionSolicitada")).isEmpty();
  }

  private AuditEntry translate(
      String type, String source, Map<String, Object> data, @Nullable UUID actor) {
    BusinessEvent event = new BusinessEvent(eventId, type, source, tenant, time, actor, data);
    return translators.forType(type).orElseThrow().translate(event);
  }
}
