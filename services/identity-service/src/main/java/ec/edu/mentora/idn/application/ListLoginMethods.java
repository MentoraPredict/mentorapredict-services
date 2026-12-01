package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.application.port.in.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import ec.edu.mentora.idn.domain.AccessMethodType;
import java.util.List;
import java.util.UUID;

/** Offers the enabled methods that work today, and the own accounts when none does. */
public final class ListLoginMethods implements ListLoginMethodsUseCase {
  private final ReadAccessMethodsUseCase methods;

  public ListLoginMethods(ReadAccessMethodsUseCase methods) {
    this.methods = methods;
  }

  @Override
  public List<AccessMethodType> execute(UUID institutionId) {
    List<AccessMethodType> offered =
        methods.execute(institutionId).stream()
            .filter(method -> method.enabled() && method.available())
            .map(AccessMethodView::type)
            .toList();
    return offered.isEmpty() ? List.of(AccessMethodType.OWN_ACCOUNTS) : offered;
  }
}
