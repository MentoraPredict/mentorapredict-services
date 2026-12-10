package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import ec.edu.mentora.idn.application.session.SignInGate.SignInLimits;
import ec.edu.mentora.idn.application.session.AdmittedRoles.SignInPolicy;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;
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
  RedirectSignInSettings redirectSignInSettings(
      @Value("${mentora.sign-in.callback-url:}") String callback,
      @Value("${mentora.sign-in.return-urls:}") List<String> returnAddresses) {
    return new RedirectSignInSettings(
        callback.isBlank() ? null : URI.create(callback),
        returnAddresses.stream()
            .filter(address -> !address.isBlank())
            .map(URI::create)
            .collect(Collectors.toSet()));
  }

  @Bean
  SignInPolicy signInPolicy(
      @Value("${mentora.sign-in.administrator-password:false}") boolean administratorPassword) {
    return new SignInPolicy(administratorPassword);
  }

  @Bean
  SignInLimits signInLimits(
      @Value("${mentora.sign-in.failures-per-address:100}") int failuresPerAddress) {
    return new SignInLimits(failuresPerAddress);
  }
}
