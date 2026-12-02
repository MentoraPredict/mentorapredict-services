package ec.edu.mentora.idn.interfaces.security;

import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.INVALID;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.LAST_ACTIVE_METHOD;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.METHOD_UNAVAILABLE;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.SAVED;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.UNAVAILABLE;
import static ec.edu.mentora.idn.domain.AccessMethodType.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.AccessMethodType.FEDERATION;
import static ec.edu.mentora.idn.domain.AccessMethodType.OWN_ACCOUNTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult;
import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Contract and role checks of the access method routes, with tokens that are valid. */
@ConfiguredApiTest
class AccessMethodRoutesTest {
  private static final String BODY =
      """
      {"methods":[
        {"method":"ACTIVE_DIRECTORY","enabled":true},
        {"method":"OWN_ACCOUNTS","enabled":true},
        {"method":"FEDERATION","enabled":false}]}
      """;

  @Autowired private TestApi api;
  @MockitoBean private ReadAccessMethodsUseCase read;
  @MockitoBean private ConfigureAccessMethodsUseCase configure;

  private final UUID institution = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void anAdministratorReadsTheMethodsOfTheInstitutionInTheToken() {
    String other = UUID.randomUUID().toString();
    when(read.execute(institution))
        .thenReturn(
            List.of(
                new AccessMethodView(OWN_ACCOUNTS, true, true),
                new AccessMethodView(FEDERATION, false, false),
                new AccessMethodView(ACTIVE_DIRECTORY, false, false)));

    TestApi.Reply reply =
        api.call(
            "GET",
            "/v1/access-methods?tid=" + other,
            TestAuthority.token(claims),
            Map.of("X-Tenant-Id", other));

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .contains("\"method\":\"OWN_ACCOUNTS\",\"enabled\":true,\"available\":true")
        .contains("\"method\":\"ACTIVE_DIRECTORY\",\"enabled\":false,\"available\":false");
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void savesTheMethodsAndTheirOrderForTheInstitutionInTheToken() {
    when(configure.execute(any(), any())).thenReturn(new ConfigureAccessMethodsResult(SAVED));
    when(read.execute(institution))
        .thenReturn(
            List.of(
                new AccessMethodView(ACTIVE_DIRECTORY, true, true),
                new AccessMethodView(OWN_ACCOUNTS, true, true),
                new AccessMethodView(FEDERATION, false, true)));

    TestApi.Reply reply =
        api.put("/v1/access-methods", TestAuthority.token(claims), Map.of(), BODY);

    assertThat(reply.status()).isEqualTo(200);
    verify(configure)
        .execute(
            institution,
            List.of(
                new AccessMethodSetting(ACTIVE_DIRECTORY, true),
                new AccessMethodSetting(OWN_ACCOUNTS, true),
                new AccessMethodSetting(FEDERATION, false)));
    assertThat(reply.body().indexOf("ACTIVE_DIRECTORY"))
        .isLessThan(reply.body().indexOf("OWN_ACCOUNTS"));
  }

  @Test
  void mapsEveryOutcomeOfASaveToTheDocumentedStatus() {
    when(configure.execute(any(), any()))
        .thenReturn(
            new ConfigureAccessMethodsResult(INVALID),
            new ConfigureAccessMethodsResult(LAST_ACTIVE_METHOD),
            new ConfigureAccessMethodsResult(METHOD_UNAVAILABLE),
            new ConfigureAccessMethodsResult(UNAVAILABLE));
    String token = TestAuthority.token(claims);

    assertThat(api.put("/v1/access-methods", token, Map.of(), BODY).status()).isEqualTo(400);
    TestApi.Reply last = api.put("/v1/access-methods", token, Map.of(), BODY);
    assertThat(last.status()).isEqualTo(409);
    assertThat(last.body()).contains("At least one access method must stay active");
    TestApi.Reply unavailable = api.put("/v1/access-methods", token, Map.of(), BODY);
    assertThat(unavailable.status()).isEqualTo(409);
    assertThat(unavailable.body()).contains("not available");
    assertThat(api.put("/v1/access-methods", token, Map.of(), BODY).status()).isEqualTo(503);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"methods\":[]}",
        "{\"methods\":[{\"method\":\"OWN_ACCOUNTS\",\"enabled\":true}]}",
        "{\"methods\":[{\"method\":\"PASSKEYS\",\"enabled\":true},{\"method\":\"OWN_ACCOUNTS\","
            + "\"enabled\":true},{\"method\":\"FEDERATION\",\"enabled\":true}]}",
        "{\"methods\":[{\"method\":\"OWN_ACCOUNTS\"},{\"method\":\"FEDERATION\",\"enabled\":true},"
            + "{\"method\":\"ACTIVE_DIRECTORY\",\"enabled\":true}]}",
        "not json"
      })
  void aMalformedRequestIsRejectedBeforeTheUseCase(String body) {
    assertThat(api.put("/v1/access-methods", TestAuthority.token(claims), Map.of(), body).status())
        .isEqualTo(400);

    verifyNoInteractions(configure);
  }
}
