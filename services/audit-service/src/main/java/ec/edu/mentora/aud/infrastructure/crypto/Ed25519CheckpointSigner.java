package ec.edu.mentora.aud.infrastructure.crypto;

import ec.edu.mentora.aud.application.port.out.CheckpointSigner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Signs the checkpoints with Ed25519. The private key stays outside the database and the repository
 * (a file that Secrets Manager provides); the public keys are what anyone needs to check a
 * checkpoint, and each is named by the identifier the checkpoints carry. A key that was replaced
 * stays among the public ones, so old checkpoints still verify.
 */
public final class Ed25519CheckpointSigner implements CheckpointSigner {
  private static final String ALGORITHM = "Ed25519";

  private final @Nullable PrivateKey signingKey;
  private final @Nullable String signingKeyId;
  private final Map<String, PublicKey> verificationKeys;

  Ed25519CheckpointSigner(
      @Nullable PrivateKey signingKey,
      @Nullable String signingKeyId,
      Map<String, PublicKey> verificationKeys) {
    this.signingKey = signingKey;
    this.signingKeyId = signingKeyId;
    this.verificationKeys = Map.copyOf(verificationKeys);
  }

  /**
   * Reads the keys from files.
   *
   * @param privateKeyFile PKCS#8 PEM of the key that signs now; none means nothing can be signed
   * @param keyId the identifier of that key, which names its public file
   * @param publicKeysDirectory a directory with one {@code <keyId>.pub} X.509 PEM per key
   */
  public static Ed25519CheckpointSigner fromFiles(
      @Nullable Path privateKeyFile, String keyId, @Nullable Path publicKeysDirectory) {
    try {
      PrivateKey signing = privateKeyFile == null ? null : readPrivate(privateKeyFile);
      Map<String, PublicKey> publics = new HashMap<>();
      if (publicKeysDirectory != null) {
        try (Stream<Path> files = Files.list(publicKeysDirectory)) {
          for (Path file : files.filter(path -> path.toString().endsWith(".pub")).toList()) {
            Path fileName = Objects.requireNonNull(file.getFileName());
            String name = fileName.toString();
            publics.put(name.substring(0, name.length() - ".pub".length()), readPublic(file));
          }
        }
      }
      return new Ed25519CheckpointSigner(signing, signing == null ? null : keyId, publics);
    } catch (IOException | GeneralSecurityException failure) {
      throw new IllegalStateException("The signing keys could not be read", failure);
    }
  }

  /**
   * Reads the keys from their PEM text, as a secret store hands them to a container. Only the
   * current public key arrives this way: checkpoints of an older key need the directory of files.
   *
   * @param privateKey PKCS#8 PEM of the key that signs now
   * @param keyId the identifier of that key
   * @param publicKey X.509 PEM of its public key
   */
  public static Ed25519CheckpointSigner fromPem(String privateKey, String keyId, String publicKey) {
    try {
      PrivateKey signing =
          KeyFactory.getInstance(ALGORITHM)
              .generatePrivate(new PKCS8EncodedKeySpec(decode(privateKey)));
      PublicKey verifying =
          KeyFactory.getInstance(ALGORITHM)
              .generatePublic(new X509EncodedKeySpec(decode(publicKey)));
      return new Ed25519CheckpointSigner(signing, keyId, Map.of(keyId, verifying));
    } catch (GeneralSecurityException | IllegalArgumentException failure) {
      throw new IllegalStateException("The signing keys could not be read", failure);
    }
  }

  /** A key that lives only as long as the process. For local development: nothing outlives it. */
  public static Ed25519CheckpointSigner ephemeral() {
    try {
      KeyPair pair = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
      return new Ed25519CheckpointSigner(
          pair.getPrivate(), "dev-ephemeral", Map.of("dev-ephemeral", pair.getPublic()));
    } catch (GeneralSecurityException failure) {
      throw new IllegalStateException("Ed25519 is not available", failure);
    }
  }

  @Override
  public String keyId() {
    if (signingKeyId == null) {
      throw new IllegalStateException("No signing key is configured");
    }
    return signingKeyId;
  }

  @Override
  public String sign(String content) {
    PrivateKey key = signingKey;
    if (key == null) {
      throw new IllegalStateException("No signing key is configured");
    }
    try {
      Signature signature = Signature.getInstance(ALGORITHM);
      signature.initSign(key);
      signature.update(content.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(signature.sign());
    } catch (GeneralSecurityException failure) {
      throw new IllegalStateException("The checkpoint could not be signed", failure);
    }
  }

  @Override
  public boolean verify(String keyId, String content, String signature) {
    PublicKey key = verificationKeys.get(keyId);
    if (key == null) {
      return false;
    }
    try {
      Signature verifier = Signature.getInstance(ALGORITHM);
      verifier.initVerify(key);
      verifier.update(content.getBytes(StandardCharsets.UTF_8));
      return verifier.verify(Base64.getDecoder().decode(signature));
    } catch (GeneralSecurityException | IllegalArgumentException invalid) {
      return false;
    }
  }

  private static PrivateKey readPrivate(Path file) throws IOException, GeneralSecurityException {
    return KeyFactory.getInstance(ALGORITHM).generatePrivate(new PKCS8EncodedKeySpec(pem(file)));
  }

  private static PublicKey readPublic(Path file) throws IOException, GeneralSecurityException {
    return KeyFactory.getInstance(ALGORITHM).generatePublic(new X509EncodedKeySpec(pem(file)));
  }

  private static byte[] pem(Path file) throws IOException {
    return decode(Files.readString(file, StandardCharsets.US_ASCII));
  }

  private static byte[] decode(String text) {
    String body = text.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
    return Base64.getDecoder().decode(body);
  }
}
