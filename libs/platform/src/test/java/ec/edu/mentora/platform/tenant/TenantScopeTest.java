package ec.edu.mentora.platform.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantScopeTest {

  @AfterEach
  void clearContext() {
    TenantContext.clear();
  }

  @Test
  void setsAndRestoresThePreviousTenant() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    TenantContext.set(first);

    String result =
        TenantScope.enTenant(
            second,
            () -> {
              assertThat(TenantContext.current()).contains(second);
              return "done";
            });

    assertThat(result).isEqualTo("done");
    assertThat(TenantContext.current()).contains(first);
  }

  @Test
  void clearsTheContextWhenThereWasNoPreviousTenant() {
    UUID tenantId = UUID.randomUUID();

    TenantScope.enTenant(tenantId, () -> assertThat(TenantContext.current()).contains(tenantId));

    assertThat(TenantContext.current()).isEmpty();
  }
}
