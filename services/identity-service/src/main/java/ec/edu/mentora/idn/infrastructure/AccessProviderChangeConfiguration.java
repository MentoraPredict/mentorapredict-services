package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.AddAccessProvider;
import ec.edu.mentora.idn.application.ConfigureAccessProviders;
import ec.edu.mentora.idn.application.port.in.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.AccessProviderStore;
import ec.edu.mentora.idn.application.port.out.ProviderAvailabilityPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that change the access providers. */
@Configuration(proxyBeanMethods = false)
class AccessProviderChangeConfiguration {

  @Bean
  AddAccessProviderUseCase addAccessProviderUseCase(
      AccessProviderStore store, ProviderAvailabilityPort availability) {
    return new AddAccessProvider(store, availability);
  }

  @Bean
  ConfigureAccessProvidersUseCase configureAccessProvidersUseCase(
      AccessProviderStore store, ProviderAvailabilityPort availability) {
    return new ConfigureAccessProviders(store, availability);
  }
}
