package ec.edu.mentora.peo;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ContextConfiguration;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
    properties = {"spring.datasource.hikari.maximum-pool-size=1", "peo.events.relay-enabled=false"})
@AutoConfigureMockMvc
@ContextConfiguration(initializers = PostgresPorRoles.class)
@interface PruebaDeIntegracion {}
