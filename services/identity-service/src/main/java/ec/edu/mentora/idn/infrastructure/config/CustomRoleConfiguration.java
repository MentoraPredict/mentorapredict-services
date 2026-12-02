package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.ListCustomRolesUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.role.CreateCustomRole;
import ec.edu.mentora.idn.application.role.ListCustomRoles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the custom role use cases. */
@Configuration(proxyBeanMethods = false)
class CustomRoleConfiguration {

  @Bean
  CreateCustomRoleUseCase createCustomRoleUseCase(CustomRoleStorePort store) {
    return new CreateCustomRole(store);
  }

  @Bean
  ListCustomRolesUseCase listCustomRolesUseCase(CustomRoleStorePort store) {
    return new ListCustomRoles(store);
  }
}
