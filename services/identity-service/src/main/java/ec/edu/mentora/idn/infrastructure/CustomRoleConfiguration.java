package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.CreateCustomRole;
import ec.edu.mentora.idn.application.ListCustomRoles;
import ec.edu.mentora.idn.application.port.in.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.ListCustomRolesUseCase;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the custom role use cases. */
@Configuration(proxyBeanMethods = false)
class CustomRoleConfiguration {

  @Bean
  CreateCustomRoleUseCase createCustomRoleUseCase(CustomRoleStore store) {
    return new CreateCustomRole(store);
  }

  @Bean
  ListCustomRolesUseCase listCustomRolesUseCase(CustomRoleStore store) {
    return new ListCustomRoles(store);
  }
}
