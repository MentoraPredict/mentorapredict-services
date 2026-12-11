package ec.edu.mentora.idn.interfaces.rest.signin;

import com.fasterxml.jackson.annotation.JsonInclude;
import ec.edu.mentora.idn.interfaces.rest.model.SessionResponse;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Leaves out of a session answer what it does not carry: the contract has no null renewal token,
 * and the web gets that token only in its cookie.
 */
@Configuration(proxyBeanMethods = false)
class SessionJson {

  @Bean
  JsonMapperBuilderCustomizer omitsTheAbsentFieldsOfASession() {
    return builder -> builder.addMixIn(SessionResponse.class, WithoutAbsentFields.class);
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  private interface WithoutAbsentFields {}
}
