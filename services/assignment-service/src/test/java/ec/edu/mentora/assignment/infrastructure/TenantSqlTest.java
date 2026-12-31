package ec.edu.mentora.assignment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.TransactionalCallable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

/** Tenant binding and business-time conversion of the ASG SQL helpers. */
@SuppressWarnings("NullAway") // The jOOQ DSLContext is a mock in these unit tests.
class TenantSqlTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final Instant INSTANTE = Instant.parse("2026-09-01T12:00:00Z");

  @Test
  void bindsTheTenantToThePostgresSetting() {
    DSLContext dsl = mock(DSLContext.class);

    assertThat(TenantSql.enTenant(dsl, TENANT)).isSameAs(dsl);
    verify(dsl).execute(eq("select set_config('app.tenant_id', ?, true)"), eq(TENANT.toString()));
  }

  @Test
  void runsTheWorkInATransactionAndReturnsItsResult() {
    DSLContext dsl = mock(DSLContext.class);
    TransactionalCallable<Object> trabajo = ArgumentMatchers.any();
    when(dsl.transactionResult(trabajo)).thenReturn("ok");

    String resultado = TenantSql.enTransaccion(dsl, TENANT, transaction -> "ok");

    assertThat(resultado).isEqualTo("ok");
    verify(dsl).transactionResult(ArgumentMatchers.<TransactionalCallable<Object>>any());
  }

  @Test
  void horaUsesUtcRegardlessOfTheSystemZone() {
    OffsetDateTime hora = TenantSql.hora(INSTANTE);

    assertThat(hora).isEqualTo(OffsetDateTime.ofInstant(INSTANTE, ZoneOffset.UTC));
    assertThat(hora.getOffset()).isEqualTo(ZoneOffset.UTC);
  }
}
