package ec.edu.mentora.idn.interfaces.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.ContextConfiguration;

/** {@link ApiTest} with the service pointing to the test authority. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ApiTest
@ContextConfiguration(initializers = TestAuthorityInitializer.class)
@interface ConfiguredApiTest {}
