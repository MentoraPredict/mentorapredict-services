package ec.edu.mentora.content.application;

/** Input of the signed upload link use case. */
public record EmitirEnlaceSubidaCommand(String tipoMime, long tamanoBytes, String hashSha256) {}
