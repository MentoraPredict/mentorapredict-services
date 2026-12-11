package ec.edu.mentora.attendance.infrastructure.kafka;

import ec.edu.mentora.attendance.application.evento.ConsumidorPersona;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the person topic. */
@Component
public class ConsumidorPersonaKafka {

  private final ConsumidorPersona consumidor;

  public ConsumidorPersonaKafka(ConsumidorPersona consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${att.eventos.topicos.persona}",
      groupId = "${att.eventos.grupos.persona}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
