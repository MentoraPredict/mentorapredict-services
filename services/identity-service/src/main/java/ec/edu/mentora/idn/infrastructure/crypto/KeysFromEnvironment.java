package ec.edu.mentora.idn.infrastructure.crypto;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Writes the keys the environment gives as text, such as the secrets a container receives, to files
 * only this process reads.
 */
public final class KeysFromEnvironment {
  private static final Map<String, String> FILE_SETTINGS =
      Map.of(
          "IDN_SIGNING_KEY", "IDN_SIGNING_KEY_FILE",
          "IDN_EMERGENCY_KEY", "IDN_EMERGENCY_KEY_FILE",
          "IDN_PROVIDER_SECRETS_KEY", "IDN_PROVIDER_SECRETS_KEY_FILE");

  private KeysFromEnvironment() {}

  /**
   * The file settings of the keys given as text. Used as default properties, so a file named in the
   * environment wins over the text.
   */
  public static Map<String, Object> asFiles(Map<String, String> environment) {
    Map<String, Object> settings = new HashMap<>();
    FILE_SETTINGS.forEach(
        (text, file) -> {
          String key = environment.getOrDefault(text, "");
          if (!key.isBlank()) {
            settings.put(file, written(key).toString());
          }
        });
    return settings;
  }

  // The file has a name nobody can guess and, on Linux, only its owner reads it.
  @SuppressWarnings("java:S5443")
  private static Path written(String key) {
    try {
      // On Linux a temporary file is created readable only by its owner.
      Path file = Files.createTempFile("idn-key-", null);
      file.toFile().deleteOnExit();
      return Files.writeString(file, key, StandardCharsets.US_ASCII);
    } catch (IOException failure) {
      throw new UncheckedIOException("Cannot write a key to a temporary file", failure);
    }
  }
}
