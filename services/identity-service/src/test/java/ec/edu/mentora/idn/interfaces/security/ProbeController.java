package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.platform.tenant.TenantContext;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only routes: the service has no business API yet. */
@TestComponent
@RestController
class ProbeController {

  /** Answers with the institution that the security filters set for the request. */
  @PostMapping("/v1/accounts")
  String createAccountProbe() {
    return TenantContext.require().toString();
  }

  /** A business route that has no security rule. */
  @GetMapping("/v1/without-rule")
  String withoutRule() {
    return "reached";
  }
}
