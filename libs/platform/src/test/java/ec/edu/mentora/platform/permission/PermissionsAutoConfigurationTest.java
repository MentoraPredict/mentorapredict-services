package ec.edu.mentora.platform.permission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class PermissionsAutoConfigurationTest {

  private static final String ENABLED = "mentora.permissions.identity-url=http://localhost:1";

  private final ApplicationContextRunner service =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(PermissionsAutoConfiguration.class));

  @AfterEach
  void forgetTheUser() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createsNothingUnlessTheServiceSetsTheAddress() {
    service.run(context -> assertThat(context).doesNotHaveBean(PermissionEvaluator.class));
  }

  @Test
  void createsNothingInAServiceThatIsNotAResourceServer() {
    service
        .withPropertyValues(ENABLED)
        .withClassLoader(new FilteredClassLoader(JwtAuthenticationToken.class))
        .run(context -> assertThat(context).doesNotHaveBean(PermissionEvaluator.class));
  }

  @Test
  void createsThePermissionsBeanThatExpressionsName() {
    service
        .withPropertyValues(ENABLED)
        .run(
            context -> {
              assertThat(context).hasBean("permissions");
              StandardEvaluationContext expressions = new StandardEvaluationContext();
              expressions.setBeanResolver(new BeanFactoryResolver(context));
              // Nobody is signed in, so the answer is no and identity-service is not asked.
              assertThat(
                      new SpelExpressionParser()
                          .parseExpression("@permissions.has('aud.log.read')")
                          .getValue(expressions, Boolean.class))
                  .isFalse();
            });
  }

  @Test
  void doesNotStartWithAnAddressThatIsNotAUrl() {
    service
        .withPropertyValues("mentora.permissions.identity-url=")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void leavesTheEvaluatorThatTheServiceDeclares() {
    FakePermissionEvaluator fake = new FakePermissionEvaluator().grant("aud.log.read", "i");

    service
        .withPropertyValues(ENABLED)
        .withBean("permissions", PermissionEvaluator.class, () -> fake)
        .run(context -> assertThat(context.getBean(PermissionEvaluator.class)).isSameAs(fake));
  }

  @Test
  void readsTheUserOfTheAccessToken() {
    String tenantId = UUID.randomUUID().toString();
    signIn(token().claim("tid", tenantId).build());

    assertThat(PermissionsAutoConfiguration.currentCaller())
        .contains(new CachedPermissionEvaluator.Caller("null", tenantId, "user-1", "token-a"));
  }

  @Test
  void findsNoUserWithoutAuthenticationOrInstitution() {
    assertThat(PermissionsAutoConfiguration.currentCaller()).isEmpty();

    signIn(token().build());
    assertThat(PermissionsAutoConfiguration.currentCaller()).isEmpty();

    // A token that nobody validated.
    SecurityContextHolder.getContext()
        .setAuthentication(new JwtAuthenticationToken(token().claim("tid", "t").build()));
    assertThat(PermissionsAutoConfiguration.currentCaller()).isEmpty();
  }

  private static Jwt.Builder token() {
    return Jwt.withTokenValue("token-a").header("alg", "RS256").subject("user-1");
  }

  private static void signIn(Jwt token) {
    SecurityContextHolder.getContext()
        .setAuthentication(new JwtAuthenticationToken(token, List.of()));
  }
}
