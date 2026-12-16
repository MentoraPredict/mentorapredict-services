package ec.edu.mentora.platform.trace;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TraceParentTest {

  private static final String SAVED = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

  @Test
  void thereIsNoneWithoutATrace() {
    assertThat(TraceParent.current()).isEmpty();
  }

  @Test
  void anActionContinuesTheSavedTrace() {
    List<String> seen = new ArrayList<>();

    TraceParent.continuing(SAVED, () -> seen.add(TraceParent.current().orElse("none")));

    assertThat(seen).containsExactly(SAVED);
    assertThat(TraceParent.current()).isEmpty();
  }

  @Test
  void anActionStillRunsWhenNothingOrSomethingElseWasSaved() {
    List<String> seen = new ArrayList<>();

    TraceParent.continuing(null, () -> seen.add(TraceParent.current().orElse("none")));
    TraceParent.continuing("", () -> seen.add(TraceParent.current().orElse("none")));
    TraceParent.continuing("not a trace", () -> seen.add(TraceParent.current().orElse("none")));

    assertThat(seen).containsExactly("none", "none", "none");
  }
}
