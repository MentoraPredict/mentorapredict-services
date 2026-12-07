package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.session.SignInLimits;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;

/** Assembles every class of the application layer marked with {@link UseCase}. */
@Configuration(proxyBeanMethods = false)
@ComponentScan(
    basePackages = "ec.edu.mentora.idn.application",
    useDefaultFilters = false,
    includeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = UseCase.class))
class UseCaseConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  SignInLimits signInLimits(
      @Value("${mentora.sign-in.failures-per-address:100}") int failuresPerAddress) {
    return new SignInLimits(failuresPerAddress);
  }
}
