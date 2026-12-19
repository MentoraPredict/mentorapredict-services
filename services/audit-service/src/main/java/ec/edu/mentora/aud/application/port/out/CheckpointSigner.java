package ec.edu.mentora.aud.application.port.out;

/** Signs the checkpoints and checks their signatures. */
public interface CheckpointSigner {

  /** The identifier of the key that signs now. */
  String keyId();

  /** The signature of the content in base64. Fails when no key is configured. */
  String sign(String content);

  /** Whether the signature is valid for the content under that key; false if the key is unknown. */
  boolean verify(String keyId, String content, String signature);
}
