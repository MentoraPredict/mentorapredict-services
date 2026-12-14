package ec.edu.mentora.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(
    properties = {
      "DB_URL=jdbc:postgresql://localhost:5432/attendance_test",
      "DB_USER=test",
      "DB_PASSWORD=test",
      "DB_MIGRATION_USER=test",
      "DB_MIGRATION_PASSWORD=test",
      "spring.flyway.enabled=false",
      "att.grpc.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "mentora.events.enabled=false"
    })
class AttendanceApplicationTest {

  @Autowired private ApplicationContext applicationContext;

  @Test
  void applicationContextStarts() {
    assertThat(applicationContext).isNotNull();
  }
}
