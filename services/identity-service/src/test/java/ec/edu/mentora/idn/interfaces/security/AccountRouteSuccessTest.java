package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase.CreateAccountResult;
import ec.edu.mentora.idn.application.port.in.account.PersonAccountUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Verifies successful authorization and the source of the institution. */
@ConfiguredApiTest
class AccountRouteSuccessTest {
  @Autowired private TestApi api;
  @MockitoBean private PersonAccountUseCase accounts;

  @Test
  void anAdministratorUsesTheInstitutionFromTheToken() {
    UUID institution = TestInstallation.INSTITUTION;
    UUID person = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    String other = UUID.randomUUID().toString();
    when(accounts.createAccount(institution, person, "person@example.com"))
        .thenReturn(new CreateAccountResult(CreateAccountResult.Status.CREATED, account));

    TestApi.Reply reply =
        api.post(
            "/v1/accounts?tid=" + other + "&tenantId=" + other,
            TestAuthority.token(TestAuthority.claims(institution)),
            Map.of("X-Tenant-Id", other),
            "{\"personId\":\"%s\",\"email\":\"person@example.com\"}".formatted(person));

    assertThat(reply.status()).isEqualTo(201);
    assertThat(reply.body()).contains(account.toString());
    verify(accounts).createAccount(institution, person, "person@example.com");
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void mapsAccountOutcomesToTheDocumentedHttpStatuses() {
    UUID institution = TestInstallation.INSTITUTION;
    UUID person = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    when(accounts.createAccount(institution, person, "person@example.com"))
        .thenReturn(
            new CreateAccountResult(CreateAccountResult.Status.ALREADY_CREATED, account),
            new CreateAccountResult(CreateAccountResult.Status.PERSON_NOT_CONFIRMED, null),
            new CreateAccountResult(CreateAccountResult.Status.CONFLICT, null))
        .thenThrow(new ServiceUnavailableException("down"));
    String token = TestAuthority.token(TestAuthority.claims(institution));
    String request = "{\"personId\":\"%s\",\"email\":\"person@example.com\"}".formatted(person);

    assertThat(api.post("/v1/accounts", token, Map.of(), request).status()).isEqualTo(200);
    assertThat(api.post("/v1/accounts", token, Map.of(), request).status()).isEqualTo(404);
    assertThat(api.post("/v1/accounts", token, Map.of(), request).status()).isEqualTo(409);
    assertThat(api.post("/v1/accounts", token, Map.of(), request).status()).isEqualTo(503);
    assertThat(TenantContext.current()).isEmpty();
  }
}
