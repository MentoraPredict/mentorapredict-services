package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase;
import ec.edu.mentora.idn.application.port.in.account.LocalAccountUseCase.CreateLocalAccountResult;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ConfiguredApiTest
class AdministrativeAccountRoutesTest {
  private static final String ROUTE = "/v1/administrative-accounts";
  private static final String REQUEST = "{\"username\":\"adminexample\"}";

  @Autowired private TestApi api;
  @MockitoBean private LocalAccountUseCase administrators;

  @Test
  void anAdministratorCreatesAnotherOne() {
    UUID account = UUID.randomUUID();
    when(administrators.createAdministrator(TestInstallation.INSTITUTION, "adminexample"))
        .thenReturn(
            new CreateLocalAccountResult(
                CreateLocalAccountResult.Status.CREATED,
                new CreateLocalAccountResult.Issued(account, "adminexample", "temporary")));

    TestApi.Reply reply = api.post(ROUTE, administrator(), Map.of(), REQUEST);

    assertThat(reply.status()).isEqualTo(201);
    assertThat(reply.body()).contains(account.toString());
  }

  @Test
  void aNameThatNobodyCouldTypeAtSignInIsRefused() {
    String request = "{\"username\":\"mp-person\"}";

    assertThat(api.post(ROUTE, administrator(), Map.of(), request).status()).isEqualTo(400);
    verifyNoInteractions(administrators);
  }

  @Test
  void nobodyElseCreatesOne() {
    var claims = TestAuthority.claims(TestInstallation.INSTITUTION);
    claims.put("roles", List.of("DOC"));

    assertThat(api.post(ROUTE, TestAuthority.token(claims), Map.of(), REQUEST).status())
        .isEqualTo(403);
    assertThat(api.post(ROUTE, "", Map.of(), REQUEST).status()).isEqualTo(401);
    verifyNoInteractions(administrators);
  }

  private static String administrator() {
    return TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));
  }
}
