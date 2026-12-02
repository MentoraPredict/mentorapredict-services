package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.ReadUserRoles;
import ec.edu.mentora.idn.application.port.in.ReadUserRolesUseCase;
import ec.edu.mentora.idn.application.port.out.UserRoleStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use case that reads the roles of a user. */
@Configuration(proxyBeanMethods = false)
class UserRoleReadConfiguration {

  @Bean
  ReadUserRolesUseCase readUserRolesUseCase(UserRoleStore store) {
    return new ReadUserRoles(store);
  }
}
