package ec.edu.mentora.peo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PeopleApplication {
  public static void main(String[] args) {
    SpringApplication.run(PeopleApplication.class, args);
  }
}
