package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.role.ReadUserRolesUseCase;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.application.role.ReadUserRoles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use case that reads the roles of a user. */
@Configuration(proxyBeanMethods = false)
class UserRoleReadConfiguration {

  @Bean
  ReadUserRolesUseCase readUserRolesUseCase(UserRoleStorePort store) {
    return new ReadUserRoles(store);
  }
}
