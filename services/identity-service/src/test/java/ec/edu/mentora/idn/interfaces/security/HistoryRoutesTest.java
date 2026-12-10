package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.history.HistoryUseCase;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAuthor;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryContent;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ConfiguredApiTest
class HistoryRoutesTest {
  private static final String PATH = "/v1/keycloak-configuration/history";

  @Autowired private TestApi api;
  @MockitoBean private HistoryUseCase history;

  @Test
  void administratorReadsTheNotes() {
    var note =
        new HistoryEntry(
            UUID.randomUUID(),
            Instant.parse("2026-12-07T10:00:00Z"),
            new HistoryAuthor(UUID.randomUUID(), "adminmentorapredict"),
            new HistoryContent(null, List.of(), "Checked with the institution"));
    when(history.latest(
            TestInstallation.INSTITUTION,
            HistorySubject.keycloakConfiguration(TestInstallation.INSTITUTION)))
        .thenReturn(List.of(note));

    var reply = api.call("GET", PATH, administrator());

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .contains("Checked with the institution")
        .contains("\"authorName\":\"adminmentorapredict\"");
  }

  @Test
  void writesANoteButNotAnEmptyOne() {
    String token = administrator();

    assertThat(api.post(PATH, token, Map.of(), "{\"note\":\"   \"}").status()).isEqualTo(400);
    assertThat(api.post(PATH, token, Map.of(), "{\"note\":\"Done\"}").status()).isEqualTo(204);

    verify(history).note(eq(TestInstallation.INSTITUTION), any(), any(), eq("Done"));
  }

  @Test
  void isOnlyForAdministrators() {
    var claims = TestAuthority.claims(TestInstallation.INSTITUTION);
    claims.put("roles", List.of("DOC"));
    String teacher = TestAuthority.token(claims);

    assertThat(api.call("GET", PATH, "").status()).isEqualTo(401);
    assertThat(api.call("GET", PATH, teacher).status()).isEqualTo(403);
    assertThat(api.post(PATH, teacher, Map.of(), "{\"note\":\"Done\"}").status()).isEqualTo(403);
    verifyNoInteractions(history);
  }

  private static String administrator() {
    return TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));
  }
}
