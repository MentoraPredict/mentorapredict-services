package ec.edu.mentora.tenant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the tenant service. */
@SpringBootApplication
public class TenantApplication {

  /** Starts the tenant service. */
  public static void main(String[] args) {
    SpringApplication.run(TenantApplication.class, args);
  }
}
