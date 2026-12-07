package ec.edu.mentora.idn.interfaces.security;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult.Status;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of adding an access provider. */
@ConfiguredApiTest
class AccessProviderCreationRoutesTest {
  private static final String ROUTE = "/v1/access-providers";
  private static final String BODY = "{\"kind\":\"OIDC\",\"name\":\"Google\"}";

  @Autowired private TestApi api;
  @MockitoBean private AddAccessProviderUseCase add;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void addsAProviderThatIsNotOfferedYet() {
    UUID id = UUID.randomUUID();
    AccessProvider google = new AccessProvider(id, OIDC, "Google", false);
    when(add.execute(any(), any(), any()))
        .thenReturn(AddAccessProviderResult.added(new AccessProviderView(google, false)));

    TestApi.Reply reply = post(BODY);

    assertThat(reply.status()).isEqualTo(201);
    assertThat(reply.body())
        .contains("\"id\":\"" + id + "\"", "\"enabled\":false", "\"available\":false");
    verify(add).execute(institution, OIDC, "Google");
  }

  @Test
  void mapsTheOtherOutcomesToTheDocumentedStatus() {
    when(add.execute(any(), any(), any()))
        .thenReturn(
            AddAccessProviderResult.of(Status.INVALID),
            AddAccessProviderResult.of(Status.NAME_TAKEN),
            AddAccessProviderResult.of(Status.LIMIT_REACHED))
        .thenThrow(new ServiceUnavailableException("down"));

    assertThat(post(BODY).status()).isEqualTo(400);
    assertThat(post(BODY).body()).contains("with that name");
    assertThat(post(BODY).body()).contains("cannot keep more");
    assertThat(post(BODY).status()).isEqualTo(503);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"kind\":\"OIDC\"}",
        "{\"kind\":\"LOCAL_EMERGENCY\",\"name\":\"Emergency\"}",
        "{\"kind\":\"PASSKEYS\",\"name\":\"Keys\"}",
        "{\"kind\":\"OIDC\",\"name\":\"\"}",
        "not json"
      })
  void aMalformedRequestIsRejectedBeforeTheUseCase(String body) {
    assertThat(post(body).status()).isEqualTo(400);

    verifyNoInteractions(add);
  }

  private TestApi.Reply post(String body) {
    return api.post(ROUTE, TestAuthority.token(claims), Map.of(), body);
  }
}
