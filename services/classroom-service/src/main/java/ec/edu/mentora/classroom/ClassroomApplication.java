package ec.edu.mentora.classroom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ClassroomApplication {

  public static void main(String[] args) {
    SpringApplication.run(ClassroomApplication.class, args);
  }
}
