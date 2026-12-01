package ec.edu.mentora.idn.interfaces.security;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only route without an authorization rule. */
@TestComponent
@RestController
class ProbeController {

  /** A business route that has no security rule. */
  @GetMapping("/v1/without-rule")
  String withoutRule() {
    return "reached";
  }
}
