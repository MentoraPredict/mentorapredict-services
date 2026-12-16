package ec.edu.mentora.idn.interfaces.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** The application with the security filters and the routes that exist only in tests. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@SpringBootTest
@AutoConfigureMockMvc
@Import({
  ProbeController.class,
  TestApi.class,
  NoSessionRevocations.class,
  TestInstallation.class,
  NoDenials.class
})
@interface ApiTest {}
