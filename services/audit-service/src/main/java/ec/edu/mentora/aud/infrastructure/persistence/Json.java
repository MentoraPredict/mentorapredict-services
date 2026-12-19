package ec.edu.mentora.aud.infrastructure.persistence;

import java.util.List;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** The JSON of the jsonb columns. */
final class Json {
  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private Json() {}

  static String write(Object value) {
    return MAPPER.writeValueAsString(value);
  }

  static Map<String, Object> object(String json) {
    return MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {});
  }

  static List<Map<String, Object>> objects(String json) {
    return MAPPER.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
  }
}
