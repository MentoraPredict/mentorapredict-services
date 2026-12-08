package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * Small helpers shared by the persistence adapters.
 *
 * <p>Every transaction sets {@code app.tenant_id} before touching a table, because the RLS policy
 * of the schema reads it. Spring's transaction manager lets the nested jOOQ transaction join the
 * one opened by the caller, so the outbox row and the change that produced it commit together.
 */
public final class AulSql {

  private AulSql() {}

  public static <T> T enTransaccion(
      DSLContext dsl, UUID tenantId, Function<DSLContext, T> trabajo) {
    return dsl.transactionResult(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          fijarTenant(transaction, tenantId);
          return trabajo.apply(transaction);
        });
  }

  public static void ejecutar(DSLContext dsl, UUID tenantId, Consumer<DSLContext> trabajo) {
    dsl.transaction(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          fijarTenant(transaction, tenantId);
          trabajo.accept(transaction);
        });
  }

  /**
   * Business time of an event, ready to bind as a parameter.
   *
   * <p>jOOQ's {@code execute(String, Object...)} renders an {@link OffsetDateTime} as text, so a
   * plain {@code ?} parameter would reach PostgreSQL as {@code varchar}. The SQL that binds this
   * value must cast the placeholder: {@code cast(? as timestamptz)}. The rendered value keeps its
   * offset, so the cast preserves the instant regardless of the session time zone.
   */
  public static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }

  private static void fijarTenant(DSLContext transaction, UUID tenantId) {
    transaction.execute("select set_config('app.tenant_id', ?, true)", tenantId.toString());
  }
}
