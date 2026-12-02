package ec.edu.mentora.idn.infrastructure.emergency;

/** Base32 of RFC 4648 without padding, the form authenticator applications read. */
final class Base32 {
  private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  private static final int BITS = 5;

  private Base32() {}

  static String encode(byte[] data) {
    StringBuilder text = new StringBuilder();
    int buffer = 0;
    int held = 0;
    for (byte value : data) {
      buffer = (buffer << Byte.SIZE) | (value & 0xff);
      held += Byte.SIZE;
      while (held >= BITS) {
        held -= BITS;
        text.append(ALPHABET.charAt((buffer >> held) & 0x1f));
      }
    }
    if (held > 0) {
      text.append(ALPHABET.charAt((buffer << (BITS - held)) & 0x1f));
    }
    return text.toString();
  }
}
