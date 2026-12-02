package ec.edu.mentora.idn.interfaces;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.idn.domain.AccessMethodType;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethod;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethodStatus;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethodsRequest;
import ec.edu.mentora.idn.interfaces.rest.model.AccessMethodsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethodsResponse;
import java.util.List;

/** Converts between the generated REST models and the application types. */
final class AccessMethodMapper {
  private AccessMethodMapper() {}

  static List<AccessMethodSetting> settings(AccessMethodsRequest request) {
    return request.getMethods().stream()
        .map(
            setting ->
                new AccessMethodSetting(
                    AccessMethodType.valueOf(setting.getMethod().name()),
                    Boolean.TRUE.equals(setting.getEnabled())))
        .toList();
  }

  static AccessMethodsResponse response(List<AccessMethodView> methods) {
    return new AccessMethodsResponse(
        methods.stream()
            .map(
                method ->
                    new AccessMethodStatus(
                        api(method.type()), method.enabled(), method.available()))
            .toList());
  }

  static LoginMethodsResponse loginMethods(List<AccessMethodType> types) {
    return new LoginMethodsResponse(types.stream().map(AccessMethodMapper::api).toList());
  }

  private static AccessMethod api(AccessMethodType type) {
    return AccessMethod.valueOf(type.name());
  }
}
