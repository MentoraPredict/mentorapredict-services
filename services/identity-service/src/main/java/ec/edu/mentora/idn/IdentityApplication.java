package ec.edu.mentora.idn;

import ec.edu.mentora.idn.infrastructure.crypto.KeysFromEnvironment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the identity service. */
@SpringBootApplication
public class IdentityApplication {

  /** Starts the identity service. */
  public static void main(String[] args) {
    SpringApplication application = new SpringApplication(IdentityApplication.class);
    application.setDefaultProperties(KeysFromEnvironment.asFiles(System.getenv()));
    application.run(args);
  }
}
