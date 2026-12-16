/**
 * Checks the permissions of the current user (MPC-724). identity-service decides them; this library
 * asks it with the token of the user and remembers the answer 60 seconds per issuer, institution
 * and user. The decision is in {@code libs/contracts/identity/permission-evaluation-decision.md}.
 *
 * <h2>Turning it on</h2>
 *
 * <p>The service must be an OAuth2 resource server that authenticates with JWT and has Jackson
 * (both starters it already uses for that), depend on {@code :libs:platform} and set the address of
 * identity-service. Without the property no bean is created.
 *
 * <pre>{@code
 * mentora:
 *   permissions:
 *     identity-url: ${IDENTITY_SERVICE_URL:http://localhost:8080}
 * }</pre>
 *
 * <h2>Using it</h2>
 *
 * <p>In a method, with {@code @EnableMethodSecurity} in the security configuration:
 *
 * <pre>{@code
 * @PreAuthorize("@permissions.has('aud.log.read')")
 * }</pre>
 *
 * <p>In code, inject {@link ec.edu.mentora.platform.permission.PermissionEvaluator}: {@code
 * allows(permission)} answers yes or no, and {@code scopesOf(permission)} gives the scope letters,
 * which the service turns into records itself ({@code i} institution, {@code c} classes taught,
 * {@code t} tutored group, {@code h} represented students, {@code p} own records, {@code b}
 * technical baccalaureate, {@code g} public). Having a permission never means having it over every
 * record. In the application layer use it through this interface, which needs no framework.
 *
 * <p>It denies when there is no authenticated user with {@code tid} and {@code sub}, when
 * identity-service does not answer and nothing fresh is remembered, and when the answer cannot be
 * read. It reads the security context of the current thread.
 *
 * <h2>When identity-service fails</h2>
 *
 * <ul>
 *   <li>Timeout: 1 second to connect and 2 seconds for the whole answer.
 *   <li>Retry: one more attempt, 100 ms later, after no connection, no answer in time or a 5xx. A
 *       question can therefore wait a little over 4 seconds.
 *   <li>Circuit breaker: when half of the last 10 queries (5 at least) failed, it denies without
 *       asking for 10 seconds; then 2 queries try the service again. A 401, 403 or 404 is an answer
 *       and does not count.
 * </ul>
 *
 * <h2>Seeing a change at once</h2>
 *
 * <p>A change is seen within 60 seconds without doing anything. To see it at once, the service
 * listens to {@code EVT-IDN-PermisosModificados} on the topic {@code mp.a.usuario.v1} ({@code
 * libs/contracts/identity/account-events-v1.md}) and calls {@code evict(tenantid, accountId)} with
 * the {@code tenantid} of the envelope and the {@code accountId} of its data, which is the {@code
 * sub} of the tokens identity-service issues (a token of a linked Keycloak account may carry
 * another one, and what is kept for it lasts until it expires). An event without {@code accountId}
 * calls {@code evictAll()}. Each instance has its own cache, so each one must receive the event (a
 * consumer group of its own). Without the listener a permission taken away can also last up to 60
 * seconds, even for a token issued after the change.
 *
 * <h2>Testing a service</h2>
 *
 * <p>Use {@code FakePermissionEvaluator}, with no identity-service and without the property:
 *
 * <pre>{@code
 * testImplementation(testFixtures(project(":libs:platform")))
 *
 * @Bean("permissions")
 * PermissionEvaluator permissions() {
 *   return new FakePermissionEvaluator().grant("aud.log.read", "i");
 * }
 * }</pre>
 */
@NullMarked
package ec.edu.mentora.platform.permission;

import org.jspecify.annotations.NullMarked;
