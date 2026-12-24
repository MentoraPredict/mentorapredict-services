/**
 * What a service checks of an access token beyond its signature: the claims of the token contract
 * and the revocations and state kept in Valkey (authorization state contract). A service turns it
 * on in its security filter chain with {@link
 * ec.edu.mentora.platform.authorization.TokenStateProtection}.
 */
@org.jspecify.annotations.NullMarked
package ec.edu.mentora.platform.authorization;
