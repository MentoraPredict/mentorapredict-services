package ec.edu.mentora.classroom.infrastructure.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the hourly activity batch only when the operator turns it on. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.activity.batch-enabled", havingValue = "true")
@EnableScheduling
class ActividadSchedulingConfiguration {}
