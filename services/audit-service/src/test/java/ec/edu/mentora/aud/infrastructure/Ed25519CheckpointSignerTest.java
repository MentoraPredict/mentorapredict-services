package ec.edu.mentora.aud.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.infrastructure.crypto.Ed25519CheckpointSigner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Signing and checking the checkpoints, with keys in the format files have outside the service. */
class Ed25519CheckpointSignerTest {

  @Test
  void aSignatureVerifiesOnlyForTheTextThatWasSigned() {
    Ed25519CheckpointSigner signer = Ed25519CheckpointSigner.ephemeral();
    String signature = signer.sign("content");

    assertThat(signer.verify(signer.keyId(), "content", signature)).isTrue();
    assertThat(signer.verify(signer.keyId(), "other content", signature)).isFalse();
  }

  @Test
  void anUnknownKeyOrAMalformedSignatureDoesNotVerify() {
    Ed25519CheckpointSigner signer = Ed25519CheckpointSigner.ephemeral();
    String signature = signer.sign("content");

    assertThat(signer.verify("another-key", "content", signature)).isFalse();
    assertThat(signer.verify(signer.keyId(), "content", "not base64 !")).isFalse();
    assertThat(signer.verify(signer.keyId(), "content", "")).isFalse();
  }

  @Test
  void keysReadFromPemFilesSignAndVerify(@TempDir Path directory)
      throws IOException, NoSuchAlgorithmException {
    KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    Path privateKey = directory.resolve("signing.pem");
    Files.writeString(privateKey, pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
    Path publicKeys = Files.createDirectory(directory.resolve("public"));
    Files.writeString(
        publicKeys.resolve("2026-12.pub"), pem("PUBLIC KEY", pair.getPublic().getEncoded()));

    Ed25519CheckpointSigner signer =
        Ed25519CheckpointSigner.fromFiles(privateKey, "2026-12", publicKeys);

    assertThat(signer.keyId()).isEqualTo("2026-12");
    assertThat(signer.verify("2026-12", "content", signer.sign("content"))).isTrue();
  }

  @Test
  void keysGivenAsPemTextSignAndVerify() throws NoSuchAlgorithmException {
    KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();

    Ed25519CheckpointSigner signer =
        Ed25519CheckpointSigner.fromPem(
            pem("PRIVATE KEY", pair.getPrivate().getEncoded()),
            "2026-12",
            pem("PUBLIC KEY", pair.getPublic().getEncoded()));

    assertThat(signer.keyId()).isEqualTo("2026-12");
    assertThat(signer.verify("2026-12", "content", signer.sign("content"))).isTrue();
    assertThatThrownBy(() -> Ed25519CheckpointSigner.fromPem("nothing", "2026-12", ""))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aKeyThatWasReplacedStillVerifiesWhatItSigned(@TempDir Path directory)
      throws IOException, NoSuchAlgorithmException {
    KeyPair old = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    KeyPair current = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    Path publicKeys = Files.createDirectory(directory.resolve("public"));
    Files.writeString(
        publicKeys.resolve("old.pub"), pem("PUBLIC KEY", old.getPublic().getEncoded()));
    Files.writeString(
        publicKeys.resolve("current.pub"), pem("PUBLIC KEY", current.getPublic().getEncoded()));
    Path oldPrivate = directory.resolve("old.pem");
    Files.writeString(oldPrivate, pem("PRIVATE KEY", old.getPrivate().getEncoded()));
    String signedByOld =
        Ed25519CheckpointSigner.fromFiles(oldPrivate, "old", publicKeys).sign("content");
    Path currentPrivate = directory.resolve("current.pem");
    Files.writeString(currentPrivate, pem("PRIVATE KEY", current.getPrivate().getEncoded()));

    Ed25519CheckpointSigner now =
        Ed25519CheckpointSigner.fromFiles(currentPrivate, "current", publicKeys);

    assertThat(now.verify("old", "content", signedByOld)).isTrue();
    assertThat(now.verify("current", "content", signedByOld)).isFalse();
  }

  @Test
  void withoutAPrivateKeyNothingIsSignedButCheckpointsStillVerify(@TempDir Path directory)
      throws IOException, NoSuchAlgorithmException {
    KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    Files.writeString(directory.resolve("k.pub"), pem("PUBLIC KEY", pair.getPublic().getEncoded()));

    Ed25519CheckpointSigner signer = Ed25519CheckpointSigner.fromFiles(null, "k", directory);

    assertThatThrownBy(() -> signer.sign("content")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(signer::keyId).isInstanceOf(IllegalStateException.class);
    assertThat(signer.verify("k", "content", "AAAA")).isFalse();
  }

  private static String pem(String type, byte[] der) {
    String body =
        Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
    return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
  }
}
