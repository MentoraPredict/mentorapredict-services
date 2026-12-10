package ec.edu.mentora.idn;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

/**
 * The whole service on real PostgreSQL, signing its own tokens, with local accounts and a web
 * application on another origin.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "mentora.web.allowed-origins=https://app.example.test")
@AutoConfigureMockMvc
@Import({IdentityTestBeans.class, LocalPeople.class, SessionHttp.class})
@ContextConfiguration(
    initializers = {IdentityPostgresInitializer.class, SigningKeyInitializer.class})
@interface LocalSignInTest {}
