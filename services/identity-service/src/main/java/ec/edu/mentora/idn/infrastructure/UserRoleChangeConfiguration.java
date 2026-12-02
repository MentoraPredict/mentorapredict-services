package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.AssignUserRole;
import ec.edu.mentora.idn.application.RemoveUserRole;
import ec.edu.mentora.idn.application.port.in.AssignUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.RemoveUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.application.port.out.UserRoleStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that change the roles of a user. */
@Configuration(proxyBeanMethods = false)
class UserRoleChangeConfiguration {

  @Bean
  AssignUserRoleUseCase assignUserRoleUseCase(UserRoleStore store, CustomRoleStore customRoles) {
    return new AssignUserRole(store, customRoles);
  }

  @Bean
  RemoveUserRoleUseCase removeUserRoleUseCase(
      UserRoleStore store, CustomRoleStore customRoles, RevokeUserSessionsUseCase sessions) {
    return new RemoveUserRole(store, customRoles, sessions);
  }
}
