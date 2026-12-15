/**
 * Ties every log line of a request to the request: a correlation id that travels in {@code
 * X-Correlation-Id}, and the institution and the user of the access token.
 *
 * <h2>Turning it on</h2>
 *
 * <p>Only a servlet service that sets the property gets the filters; every other service that
 * depends on this library gets nothing.
 *
 * <pre>{@code
 * mentora:
 *   logging:
 *     correlation:
 *       enabled: true
 * logging:
 *   pattern:
 *     level: "%5p [corr=%X{correlationId:-} tenant=%X{tenantId:-} actor=%X{actorId:-}]"
 * }</pre>
 *
 * <p>The pattern is for text logs. For JSON logs set {@code logging.structured.format.console: ecs}
 * in the profile of the deployment: the three values are written as fields without any pattern.
 *
 * <h2>What it does</h2>
 *
 * <p>A request keeps the {@code X-Correlation-Id} it arrives with when it is valid (see {@code
 * CorrelationContext#isValid}) and gets a new one otherwise. The response carries it, the code of
 * the request reads it from {@code CorrelationContext}, {@code PermissionEvaluator} sends it to
 * identity-service and it is in the logging context as {@code correlationId}. In an OAuth2 resource
 * server, what runs after Spring Security also has {@code tenantId} (claim {@code tid}) and {@code
 * actorId} (claim {@code sub}), only when they are UUIDs. Everything is removed when the request
 * ends.
 *
 * <p>Browsers that call the service from another origin need {@code X-Correlation-Id} among the
 * allowed and exposed headers of its CORS configuration to send or read it.
 */
@NullMarked
package ec.edu.mentora.platform.logging;

import org.jspecify.annotations.NullMarked;
