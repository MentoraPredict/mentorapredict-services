package ec.edu.mentora.authz.domain.token;

import java.util.UUID;

/**
 * An accepted token: who it is for and what identifies it. {@code issuedAt} is in epoch seconds.
 */
public record AccessToken(
    UUID subject,
    UUID institutionId,
    String sessionId,
    String tokenId,
    String keyId,
    long issuedAt) {}
