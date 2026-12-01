package ec.edu.mentora.idn;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

/** The whole service on real PostgreSQL. All the tests that use it share one Spring context. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@Import(IdentityTestBeans.class)
@ContextConfiguration(initializers = IdentityPostgresInitializer.class)
@interface IdentityIntegrationTest {}
