package ec.edu.mentora.idn.interfaces.security;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersResult;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersResult.Status;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract of reading and arranging the access providers. */
@ConfiguredApiTest
class AccessProviderRoutesTest {
  private static final String ROUTE = "/v1/access-providers";
  private static final UUID PROVIDER = UUID.randomUUID();
  private static final String BODY =
      "{\"providers\":[{\"id\":\"" + PROVIDER + "\",\"enabled\":true}]}";

  @Autowired private TestApi api;
  @MockitoBean private ReadAccessProvidersUseCase read;
  @MockitoBean private ConfigureAccessProvidersUseCase configure;

  private final UUID institution = TestInstallation.INSTITUTION;
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void anAdministratorReadsTheProvidersOfTheInstitutionInTheToken() {
    String other = UUID.randomUUID().toString();
    AccessProvider google = new AccessProvider(PROVIDER, OIDC, "Google", false);
    when(read.execute(institution)).thenReturn(List.of(new AccessProviderView(google, false)));

    TestApi.Reply reply =
        api.call("GET", ROUTE + "?tid=" + other, token(), Map.of("X-Tenant-Id", other));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .contains("\"id\":\"" + PROVIDER + "\"", "\"kind\":\"OIDC\"", "\"name\":\"Google\"")
        .contains("\"enabled\":false", "\"available\":false", "\"mode\":\"FEDERADO\"");
  }

  @Test
  void savesTheOrderForTheInstitutionInTheToken() {
    when(configure.execute(any(), any()))
        .thenReturn(new ConfigureAccessProvidersResult(Status.SAVED));

    assertThat(api.put(ROUTE, token(), Map.of(), BODY).status()).isEqualTo(200);

    verifySaved(false);
  }

  @Test
  void aSaveMayAskToKeepTheLocalAccounts() {
    when(configure.execute(any(), any()))
        .thenReturn(new ConfigureAccessProvidersResult(Status.SAVED));
    String body = BODY.replace("{\"providers\"", "{\"keepLocalAccounts\":true,\"providers\"");

    assertThat(api.put(ROUTE, token(), Map.of(), body).status()).isEqualTo(200);

    verifySaved(true);
  }

  private void verifySaved(boolean keepLocalAccounts) {
    verify(configure)
        .execute(
            eq(institution),
            argThat(
                change ->
                    change.keepLocalAccounts() == keepLocalAccounts
                        && change.settings().getFirst().providerId().equals(PROVIDER)
                        && change.settings().getFirst().enabled()));
  }

  @Test
  void mapsEveryOutcomeOfASaveToTheDocumentedStatus() {
    when(configure.execute(any(), any()))
        .thenReturn(
            new ConfigureAccessProvidersResult(Status.INVALID),
            new ConfigureAccessProvidersResult(Status.LAST_ACTIVE_PROVIDER),
            new ConfigureAccessProvidersResult(Status.PROVIDER_UNAVAILABLE))
        .thenThrow(new ServiceUnavailableException("down"));
    String token = token();

    assertThat(api.put(ROUTE, token, Map.of(), BODY).status()).isEqualTo(400);
    assertThat(api.put(ROUTE, token, Map.of(), BODY).body()).contains("must stay active");
    assertThat(api.put(ROUTE, token, Map.of(), BODY).body()).contains("not available");
    assertThat(api.put(ROUTE, token, Map.of(), BODY).status()).isEqualTo(503);
  }

  @Test
  void aStorageFailureWhenReadingAnswers503() {
    when(read.execute(any())).thenThrow(new ServiceUnavailableException("down"));

    assertThat(api.call("GET", ROUTE, token()).status()).isEqualTo(503);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"providers\":[]}",
        "{\"providers\":[{\"enabled\":true}]}",
        "{\"providers\":[{\"id\":\"not-a-uuid\",\"enabled\":true}]}",
        "{\"providers\":[{\"id\":\"00000000-0000-0000-0000-000000000001\"}]}",
        "not json"
      })
  void aMalformedRequestIsRejectedBeforeTheUseCase(String body) {
    assertThat(api.put(ROUTE, token(), Map.of(), body).status()).isEqualTo(400);

    verifyNoInteractions(configure);
  }

  private String token() {
    return TestAuthority.token(claims);
  }
}
