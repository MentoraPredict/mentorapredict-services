package ec.edu.mentora.classroom.infrastructure.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the scheduled publication of the outbox only when events are turned on. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mentora.events.enabled", havingValue = "true")
@EnableScheduling
class EventosAulSchedulingConfiguration {}
