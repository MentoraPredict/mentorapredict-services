package ec.edu.mentora.peo.interfaces;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TransporteSeguroPersonasFilterTest {
  @Test
  void rechazaHttpAntesDelControlador() throws Exception {
    var request = new MockHttpServletRequest("POST", "/v2/personas");
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();
    new TransporteSeguroPersonasFilter().doFilter(request, response, chain);
    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(chain.getRequest()).isNull();
  }

  @Test
  void permiteTlsYNoAfectaV1() throws Exception {
    var secure = new MockHttpServletRequest("POST", "/v2/personas");
    secure.setSecure(true);
    var chain = new MockFilterChain();
    new TransporteSeguroPersonasFilter().doFilter(secure, new MockHttpServletResponse(), chain);
    assertThat(chain.getRequest()).isSameAs(secure);
    var legacy = new MockHttpServletRequest("POST", "/v1/personas");
    var legacyChain = new MockFilterChain();
    new TransporteSeguroPersonasFilter()
        .doFilter(legacy, new MockHttpServletResponse(), legacyChain);
    assertThat(legacyChain.getRequest()).isSameAs(legacy);
  }
}
