package ec.edu.mentora.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(
    properties = {
      "DB_URL=jdbc:postgresql://localhost:5432/assignment_test",
      "DB_USER=test",
      "DB_PASSWORD=test",
      "DB_MIGRATION_USER=test",
      "DB_MIGRATION_PASSWORD=test",
      "spring.flyway.enabled=false",
      "spring.kafka.listener.auto-startup=false"
    })
class AssignmentApplicationTest {

  @Autowired private ApplicationContext applicationContext;

  @Test
  void applicationContextStarts() {
    assertThat(applicationContext).isNotNull();
  }
}
