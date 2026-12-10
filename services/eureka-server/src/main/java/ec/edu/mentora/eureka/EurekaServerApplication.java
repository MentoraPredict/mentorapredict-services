package ec.edu.mentora.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/** Entry point of the service registry. It is platform infrastructure and has no domain. */
@SpringBootApplication
@EnableEurekaServer
public class EurekaServerApplication {

  /** Starts the registry. */
  public static void main(String[] args) {
    SpringApplication.run(EurekaServerApplication.class, args);
  }
}
