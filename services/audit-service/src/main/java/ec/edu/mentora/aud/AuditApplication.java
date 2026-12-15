package ec.edu.mentora.aud;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the audit service. */
@SpringBootApplication
public class AuditApplication {

  /** Starts the audit service. */
  public static void main(String[] args) {
    SpringApplication.run(AuditApplication.class, args);
  }
}
