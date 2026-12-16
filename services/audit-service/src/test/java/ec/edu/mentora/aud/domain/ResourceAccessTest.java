package ec.edu.mentora.aud.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.Entries;
import ec.edu.mentora.aud.domain.record.RecordResult;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One line of the access report. */
class ResourceAccessTest {

  @Test
  void theRolesCannotChangeAfterTheAccessIsReported() {
    List<String> roles = new ArrayList<>(List.of("TEACHER"));

    ResourceAccess access =
        new ResourceAccess(Entries.AT, roles, "READ_PROFILE", RecordResult.ALLOWED);
    roles.add("ADMIN");

    List<String> reported = access.roles();
    assertThat(reported).containsExactly("TEACHER");
    assertThatThrownBy(() -> reported.add("ADMIN"))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
