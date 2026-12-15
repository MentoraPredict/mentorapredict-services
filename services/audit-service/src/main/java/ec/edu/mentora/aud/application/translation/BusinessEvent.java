package ec.edu.mentora.aud.application.translation;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A business event of another service, as its CloudEvents envelope says it.
 *
 * @param id the event id
 * @param type the CloudEvent type, such as {@code EVT-IDN-UsuarioCreado}
 * @param source the CloudEvent source, such as {@code urn:mentora:identity-service}
 * @param tenantId the institution
 * @param time when it happened
 * @param actorId who caused it, when the envelope says so
 * @param data the data of the event
 */
public record BusinessEvent(
    UUID id,
    String type,
    String source,
    UUID tenantId,
    Instant time,
    @Nullable UUID actorId,
    Map<String, Object> data) {
  public BusinessEvent {
    data = Map.copyOf(data);
  }
}
