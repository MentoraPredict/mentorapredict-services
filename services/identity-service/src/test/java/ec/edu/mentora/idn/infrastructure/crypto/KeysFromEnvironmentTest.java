package ec.edu.mentora.idn.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KeysFromEnvironmentTest {

  @Test
  void writesEachKeyGivenAsTextToTheFileItsSettingNames() throws IOException {
    String signingKey = "first line of a fictitious key\nsecond line\n";

    Map<String, Object> settings =
        KeysFromEnvironment.asFiles(
            Map.of("IDN_SIGNING_KEY", signingKey, "IDN_PROVIDER_SECRETS_KEY", "ZmljdGl0aW91cw=="));

    assertThat(settings).containsOnlyKeys("IDN_SIGNING_KEY_FILE", "IDN_PROVIDER_SECRETS_KEY_FILE");
    assertThat(content(settings, "IDN_SIGNING_KEY_FILE")).isEqualTo(signingKey);
    assertThat(content(settings, "IDN_PROVIDER_SECRETS_KEY_FILE")).isEqualTo("ZmljdGl0aW91cw==");
  }

  @Test
  void onlyTheOwnerReadsAndWritesTheFileOfAKey() throws IOException {
    Map<String, Object> settings =
        KeysFromEnvironment.asFiles(Map.of("IDN_SIGNING_KEY", "a fictitious key"));
    Path file = Path.of(String.valueOf(settings.get("IDN_SIGNING_KEY_FILE")));

    if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      assertThat(Files.getPosixFilePermissions(file))
          .containsExactlyInAnyOrder(
              PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
    } else {
      assertThat(file).isReadable().isWritable();
    }
  }

  @Test
  void setsNothingWithoutKeys() {
    assertThat(KeysFromEnvironment.asFiles(Map.of("IDN_EMERGENCY_KEY", " "))).isEmpty();
  }

  private static String content(Map<String, Object> settings, String name) throws IOException {
    return Files.readString(Path.of(String.valueOf(settings.get(name))));
  }
}
