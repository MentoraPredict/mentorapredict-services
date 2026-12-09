package ec.edu.mentora.idn.domain.token;

/**
 * The public part of a key that signs access tokens. The modulus and the exponent are in the
 * base64url form of RFC 7518.
 */
public record VerificationKey(String keyId, String modulus, String exponent) {}
