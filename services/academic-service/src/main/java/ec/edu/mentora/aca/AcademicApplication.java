package ec.edu.mentora.aca;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** ACA composition root; infrastructure adapters are discovered from this package. */
@SpringBootApplication
public class AcademicApplication {
  public static void main(String[] args) {
    SpringApplication.run(AcademicApplication.class, args);
  }
}
