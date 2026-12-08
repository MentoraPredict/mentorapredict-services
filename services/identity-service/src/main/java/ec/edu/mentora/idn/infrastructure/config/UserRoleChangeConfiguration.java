package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.in.role.AssignUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.RemoveUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.application.role.AssignUserRole;
import ec.edu.mentora.idn.application.role.RemoveUserRole;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the use cases that change the roles of a user. */
@Configuration(proxyBeanMethods = false)
class UserRoleChangeConfiguration {

  @Bean
  AssignUserRoleUseCase assignUserRoleUseCase(
      UserRoleStorePort store, CustomRoleStorePort customRoles) {
    return new AssignUserRole(store, customRoles);
  }

  @Bean
  RemoveUserRoleUseCase removeUserRoleUseCase(
      UserRoleStorePort store,
      CustomRoleStorePort customRoles,
      RevokeUserSessionsUseCase sessions) {
    return new RemoveUserRole(store, customRoles, sessions);
  }
}
