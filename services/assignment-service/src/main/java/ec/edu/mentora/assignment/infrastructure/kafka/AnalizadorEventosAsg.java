package ec.edu.mentora.assignment.infrastructure.kafka;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads the provisional JSON wire format of the consumed topics.
 *
 * <p>The shared CloudEvents/Avro envelope belongs to MPC-133/MPC-135. Until it is wired, the
 * listeners accept the JSON representation with envelope fields on the root and both camel-case and
 * lower-case CloudEvents spellings.
 */
@Component
public class AnalizadorEventosAsg {

  private final ObjectMapper mapper;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "ObjectMapper is a shared, thread-safe Spring bean; the reference is intended.")
  public AnalizadorEventosAsg(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  public EventoEntrante parsear(String mensaje) {
    JsonNode root = leer(mensaje);
    JsonNode datos = root.get("data");
    if (datos == null || datos.isNull()) {
      throw new IllegalArgumentException("Missing event field data");
    }
    return new EventoEntrante(
        UUID.fromString(requerido(root, "id")),
        requerido(root, "type"),
        UUID.fromString(requerido(root, "tenantId", "tenantid")),
        Instant.parse(requerido(root, "time", "occurredAt", "ocurridoEn")),
        datos);
  }

  private JsonNode leer(String mensaje) {
    try {
      return mapper.readTree(mensaje);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The event is not valid JSON", exception);
    }
  }

  private static String requerido(JsonNode nodo, String... nombres) {
    String valor = texto(nodo, nombres);
    if (valor == null || valor.isBlank()) {
      throw new IllegalArgumentException("Missing event field " + String.join("/", nombres));
    }
    return valor;
  }

  /** Reads the first non-null text field among the given names, or null when none is present. */
  public static @Nullable String texto(JsonNode nodo, String... nombres) {
    for (String nombre : nombres) {
      JsonNode campo = nodo.get(nombre);
      if (campo != null && !campo.isNull()) {
        return campo.asString();
      }
    }
    return null;
  }

  /** Reads the first non-null field as text, numeric or boolean, or throws when missing. */
  public static String textoRequerido(JsonNode nodo, String... nombres) {
    String valor = texto(nodo, nombres);
    if (valor == null || valor.isBlank()) {
      throw new IllegalArgumentException("Missing payload field " + String.join("/", nombres));
    }
    return valor;
  }

  /** Resolves an instant field in the payload, falling back to the envelope occurrence time. */
  public static Instant instante(JsonNode datos, Instant porDefecto, String... nombres) {
    for (String nombre : nombres) {
      JsonNode campo = datos.get(nombre);
      if (campo != null && !campo.isNull()) {
        if (campo.isNumber()) {
          return Instant.ofEpochMilli(campo.asLong());
        }
        return Instant.parse(campo.asString());
      }
    }
    return porDefecto;
  }

  /** Reads an optional long field. */
  public static @Nullable Long largo(JsonNode datos, String... nombres) {
    for (String nombre : nombres) {
      JsonNode campo = datos.get(nombre);
      if (campo != null && !campo.isNull()) {
        if (campo.isNumber()) {
          return campo.asLong();
        }
        return Long.parseLong(campo.asString());
      }
    }
    return null;
  }

  /** Returns true when the envelope type is the simple name or a fully qualified form of it. */
  public static boolean esTipo(String tipo, String esperado) {
    return tipo.equals(esperado) || tipo.endsWith("." + esperado) || tipo.endsWith("/" + esperado);
  }

  /** Parsed envelope plus payload of a consumed event. */
  public record EventoEntrante(
      UUID id, String tipo, UUID tenantId, Instant ocurridoEn, JsonNode datos) {}
}
