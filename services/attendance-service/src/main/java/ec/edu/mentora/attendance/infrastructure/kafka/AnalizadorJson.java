package ec.edu.mentora.attendance.infrastructure.kafka;

import ec.edu.mentora.attendance.application.evento.EventoCabecera;
import ec.edu.mentora.attendance.application.port.out.AnalizadorEventos;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads the provisional JSON wire format.
 *
 * <p>The shared CloudEvents/Avro envelope belongs to MPC-133/MPC-135. Until it is published, the
 * listeners accept the JSON representation of the payload with the envelope fields on the root.
 * Both the camel-case and the lower-case CloudEvents spellings are accepted.
 */
@Component
public class AnalizadorJson implements AnalizadorEventos {

  private final ObjectMapper mapper;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "ObjectMapper is a shared, thread-safe Spring bean; the reference is intended.")
  public AnalizadorJson(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public EventoCabecera cabecera(String mensaje) {
    JsonNode root = leer(mensaje);
    return new EventoCabecera(
        UUID.fromString(texto(root, "id")),
        texto(root, "type"),
        UUID.fromString(texto(root, "tenantId", "tenantid")),
        texto(root, "correlationId", "correlationid"),
        Instant.parse(texto(root, "time", "occurredAt", "ocurridoEn")));
  }

  @Override
  public <T> T datos(String mensaje, Class<T> tipo) {
    return mapper.treeToValue(leer(mensaje).required("data"), tipo);
  }

  private JsonNode leer(String mensaje) {
    try {
      return mapper.readTree(mensaje);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The event is not valid JSON", exception);
    }
  }

  private static String texto(JsonNode root, String... nombres) {
    for (String nombre : nombres) {
      JsonNode nodo = root.get(nombre);
      if (nodo != null && !nodo.isNull()) {
        return nodo.asString();
      }
    }
    throw new IllegalArgumentException("Missing envelope field " + String.join("/", nombres));
  }
}
